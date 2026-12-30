package io.github.abusaeedbd.library

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

/** Files on this phone: the saved list, books waiting to upload, and photos. */
class Store(ctx: Context) {
    private val list = File(ctx.filesDir, "books.json")
    private val queue = File(ctx.filesDir, "waiting.json")
    val shots = File(ctx.filesDir, "shots").apply { mkdirs() }

    private fun read(f: File) = try { JSONObject(f.readText()) } catch (e: Exception) { null }
    private fun write(f: File, text: String) { val tmp = File(f.path + ".tmp"); tmp.writeText(text); tmp.renameTo(f) }

    fun saveList(me: Me, books: List<Book>) = write(list, JSONObject().put("role", me.role).put("email", me.email).put("name", me.name).put("books", JSONArray(books.map { it.j })).toString())
    fun loadList(): Pair<Me, List<Book>>? = read(list)?.let { j ->
        val a = j.getJSONArray("books")
        Me(j.str("role"), j.str("email").orEmpty(), j.str("name")) to List(a.length()) { Book(a.getJSONObject(it)) }
    }
    fun saveWaiting(books: List<Book>) = write(queue, JSONObject().put("rows", JSONArray(books.map { JSONObject().put("row", it.j).put("photo", it.photo) })).toString())
    fun loadWaiting(): List<Book> = read(queue)?.getJSONArray("rows")?.let { a -> List(a.length()) { a.getJSONObject(it) }.map { Book(it.getJSONObject("row"), true, it.str("photo")) } }.orEmpty()
    fun forget() { list.delete(); queue.delete(); shots.listFiles()?.forEach { it.delete() } }
}

class LibraryVm(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val api = Deps.api(app)
    private val store = Store(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var phase by mutableStateOf("loading"); private set   // loading, login, nomember, error, ready
    var me by mutableStateOf<Me?>(null); private set
    private var uploaded by mutableStateOf<List<Book>>(emptyList())
    var waiting by mutableStateOf<List<Book>>(emptyList()); private set
    var offline by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var note by mutableStateOf<String?>(null)
    var members by mutableStateOf<List<Member>>(emptyList()); private set
    val owner get() = me?.owner == true
    val books: List<Book> get() = uploaded + waiting

    // What is on screen. Kept if Android closes the app while the camera is open.
    var tab by mutableStateOf(saved["tab"] ?: "books"); private set
    var page by mutableStateOf<String?>(saved["page"]); private set
    var openId by mutableStateOf<String?>(saved["open"]); private set
    var form by mutableStateOf(saved["form"] ?: false); private set
    val draft = mutableStateMapOf<String, String>().apply { saved.get<HashMap<String, String>>("draft")?.let { putAll(it) } }
    var formError by mutableStateOf(""); private set

    var query by mutableStateOf("")
    var category by mutableStateOf<String?>(null)
    var status by mutableStateOf<String?>(null)
    var listView by mutableStateOf(prefs.getBoolean("list", false)); private set
    private var link: String? = null

    init {
        Lang.code = prefs.getString("lang", "bn")!!
        waiting = store.loadWaiting()
        start()
    }

    /* ---------- Moving around ---------- */
    fun go(t: String) { tab = t; saved["tab"] = t; sub(null) }
    fun sub(p: String?) { page = p; saved["page"] = p; open(null); if (p == "family") loadMembers(); if (p == "check") resetCheck() }
    fun open(id: String?) { openId = id; saved["open"] = id }
    private fun showForm(on: Boolean) { form = on; saved["form"] = on; formError = "" }
    fun back(): Boolean = when {
        form -> { closeForm(); true }
        openId != null -> { open(null); true }
        page != null -> { sub(null); true }
        tab != "books" -> { go("books"); true }
        else -> false
    }
    fun language() { Lang.code = if (Lang.code == "bn") "en" else "bn"; prefs.edit().putString("lang", Lang.code).apply() }
    fun view(list: Boolean) { listView = list; prefs.edit().putBoolean("list", list).apply() }
    fun say(s: String) { note = s }

    /* ---------- Loading ---------- */
    private fun problem(e: Exception): String = when {
        e is IOException -> t("You need internet for this.")
        "Invalid login" in e.message.orEmpty() || "invalid_credentials" in e.message.orEmpty() -> t("Wrong email or password.")
        "NO_SUCH_USER" in e.message.orEmpty() -> t("No account has this email. Create the user in Supabase first.")
        else -> t("That didn’t work: ") + e.message
    }

    private fun act(onError: (String) -> Unit = { note = it }, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: NeedLogin) { phase = "login"; onError(t("Your session has ended. Log in again.")) }
            catch (e: Exception) { onError(problem(e)) }
            finally { busy = false }
        }
    }

    fun start() {
        if (!api.hasSession()) { phase = "login"; return }
        store.loadList()?.let { (m, b) -> if (m.role != null) { me = m; uploaded = b; phase = "ready" } }
        refresh(quiet = true)
    }

    private val syncing = Mutex() // one sync at a time, so a waiting book is never sent twice
    fun refresh(quiet: Boolean = false) {
        viewModelScope.launch {
            if (!syncing.tryLock()) return@launch
            busy = true
            try {
                val m = api.me()
                if (m.role == null) { store.forget(); waiting = emptyList(); uploaded = emptyList(); me = m; phase = "nomember"; return@launch }
                me = m
                if (m.owner) flush()
                uploaded = api.books(m.owner).map { Book(it) }
                offline = false; phase = "ready"; keep(); followLink(true)
                if (!quiet) note = t("Refreshed.")
            } catch (e: CancellationException) { throw e }
            catch (e: NeedLogin) { phase = "login" }
            catch (e: Exception) {
                offline = e is IOException
                if (phase != "ready") phase = "error"
                if (!offline || !quiet) note = problem(e)
            } finally { busy = false; syncing.unlock() }
        }
    }

    private suspend fun keep() { val m = me ?: return; val b = uploaded; withContext(Dispatchers.IO) { store.saveList(m, b) } }

    /** Uploads books that were added without internet, oldest first so serials follow the order they were added. */
    private suspend fun flush() {
        for (b in waiting) {
            try { api.insert(b.j) } catch (e: ApiError) { note = t("That didn’t work: ") + e.message; continue }
            b.photo?.let { p -> try { api.update(b.id, JSONObject().put("cover_url", api.upload(b.id, File(p).readBytes()))); File(p).delete() } catch (e: ApiError) { note = t("Saved, but the photo did not upload.") } }
            waiting = waiting.filter { it.id != b.id }; store.saveWaiting(waiting)
        }
    }

    fun login(email: String, password: String, onError: (String) -> Unit) = act(onError) {
        api.login(email.trim(), password); phase = "loading"; refresh(quiet = true)
    }
    fun logout() = act { api.logout(); store.forget(); uploaded = emptyList(); waiting = emptyList(); me = null; draft.clear(); showForm(false); go("books"); query = ""; category = null; status = null; phase = "login" }

    /** A book link from the phone camera, or from the scanner in the app. */
    fun follow(text: String) { link = text; if (phase == "ready") followLink(!busy) }
    private fun followLink(sure: Boolean) {
        val l = link ?: return; val b = findByLink(l, books)
        if (b != null) { link = null; showForm(false); open(b.id) }
        else if (sure) { link = null; note = t("This is not a label from this library.") }
    }

    /* ---------- Changing books ---------- */
    private suspend fun change(id: String, vararg f: Pair<String, Any?>) {
        val row = JSONObject(); f.forEach { (k, v) -> row.put(k, v ?: JSONObject.NULL) }
        val b = Book(api.update(id, row)); uploaded = uploaded.map { if (it.id == id) b else it }; keep()
    }
    fun lend(b: Book, who: String, on: String, due: String?) = act { change(b.id, "is_borrowed" to true, "borrowed_by" to who.trim(), "borrowed_on" to on, "due_on" to due); note = t("Loan saved.") }
    fun returned(b: Book) = act { change(b.id, "is_borrowed" to false, "borrowed_by" to null, "borrowed_on" to null, "due_on" to null); note = t("Marked as returned.") }
    fun setStatus(b: Book, s: String) = act { change(b.id, "reading_status" to s) }
    fun moveTo(b: Book, shelf: String?) = act { change(b.id, "shelf_location" to shelf) }
    fun remove(b: Book) = act {
        if (b.waiting) { waiting = waiting.filter { it.id != b.id }; store.saveWaiting(waiting); b.photo?.let { File(it).delete() } }
        else { api.delete(b.id); uploaded = uploaded.filter { it.id != b.id }; keep() }
        open(null); note = t("Book deleted.")
    }

    /* ---------- The form ---------- */
    private val columns = listOf("title", "author", "category", "shelf_location", "reading_status", "isbn", "publisher", "publication_year", "language", "purchase_date", "purchase_price", "notes")
    fun put(k: String, v: String?) { if (v == null) draft.remove(k) else draft[k] = v; saved["draft"] = HashMap(draft) }
    private fun fill(m: Map<String, String>) { draft.clear(); draft.putAll(m); saved["draft"] = HashMap(draft) }
    fun add(start: Map<String, String> = emptyMap()) { fill(mapOf("language" to "Bangla", "reading_status" to "Unread") + start); showForm(true) }
    fun edit(b: Book) {
        fill(buildMap { put("_id", b.id); columns.forEach { c -> b.j.str(c)?.let { put(c, it) } }; b.cover?.let { put("_cover", it) }; b.code?.let { put("_code", it) } }); showForm(true)
    }
    fun closeForm() { draft["_photo"]?.let { File(it).delete() }; fill(emptyMap()); showForm(false) }

    val cameraFile get() = File(store.shots, "camera.jpg")
    fun photo(uri: Uri?) {
        viewModelScope.launch {
            val out = File(store.shots, "${UUID.randomUUID()}.jpg")
            val ok = withContext(Dispatchers.IO) { try { shrink(uri, out); true } catch (e: Exception) { false } finally { cameraFile.delete() } }
            if (ok) { draft["_photo"]?.let { File(it).delete() }; put("_photo", out.path) } else note = t("The photo could not be read")
        }
    }
    private fun shrink(uri: Uri?, out: File) {
        val bytes = if (uri == null) cameraFile.readBytes() else getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        var step = 1; while (minOf(size.outWidth, size.outHeight) / (step * 2) >= 640) step *= 2
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = step })!!
        val turn = ExifInterface(bytes.inputStream()).rotationDegrees.toFloat()
        val k = minOf(1f, 640f / minOf(raw.width, raw.height))
        val img = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postScale(k, k); postRotate(turn) }, true)
        out.outputStream().use { img.compress(Bitmap.CompressFormat.JPEG, 82, it) }
    }

    private var twice = ""
    fun save(next: Boolean) {
        val v = columns.associateWith { draft[it]?.trim()?.ifBlank { null } }
        val title = v["title"] ?: run { formError = t("Enter a title."); return }
        val id = draft["_id"]; val key = plain(title) + "|" + plain(v["author"])
        if (id == null && twice != key && books.any { it.key == key }) { twice = key; formError = t("You already have this book. If it is another copy, press Save again."); return }
        val row = JSONObject()
        for ((k, x) in v) row.put(k, when {
            x == null -> JSONObject.NULL
            k == "isbn" -> x.replace(Regex("[\\s-]"), "")
            k == "publication_year" -> x.toIntOrNull() ?: JSONObject.NULL
            k == "purchase_price" -> x.toDoubleOrNull() ?: JSONObject.NULL
            else -> x
        })
        val photo = draft["_photo"]; if (photo == null) row.put("cover_url", draft["_cover"] ?: JSONObject.NULL)
        formError = ""
        act({ formError = it }) {
            var message = "\"$title\"" + t(" saved.")
            if (id != null) {
                if (photo != null) row.put("cover_url", api.upload(id, File(photo).readBytes()))
                val b = Book(api.update(id, row)); uploaded = uploaded.map { if (it.id == id) b else it }; keep()
            } else {
                row.put("id", UUID.randomUUID().toString())
                try {
                    if (waiting.isNotEmpty()) syncing.withLock { flush() }
                    var b = Book(api.insert(row)); uploaded = listOf(b) + uploaded
                    if (photo != null) try { b = Book(api.update(b.id, JSONObject().put("cover_url", api.upload(b.id, File(photo).readBytes())))); uploaded = uploaded.map { if (it.id == b.id) b else it } }
                    catch (e: Exception) { if (e is CancellationException) throw e; message = t("Saved, but the photo did not upload.") }
                    keep(); offline = false
                } catch (e: IOException) {
                    // No internet: keep the book and its photo on the phone
                    val kept = photo?.let { p -> File(store.shots, "${row.getString("id")}.jpg").also { File(p).copyTo(it, true) }.path }
                    waiting = waiting + Book(row, true, kept); store.saveWaiting(waiting); offline = true
                    message = t("Saved on this phone. It will upload when you are online.")
                }
            }
            twice = ""; note = message
            val again = mapOf("category" to v["category"], "shelf_location" to v["shelf_location"], "language" to v["language"]).mapNotNull { (k, x) -> x?.let { k to it } }.toMap()
            closeForm(); if (next) add(again)
        }
    }

    /* ---------- Finding details and covers ---------- */
    var lookupNote by mutableStateOf("")
    var covers by mutableStateOf<List<Pair<Int, String>>>(emptyList()); private set
    fun lookup(isbn: String) {
        val n = isbn.replace(Regex("[\\s-]"), "")
        if (!Regex("\\d{13}|\\d{9}[\\dXx]").matches(n)) { lookupNote = t("An ISBN has 10 or 13 digits."); return }
        put("isbn", n); lookupNote = t("Searching…")
        act({ lookupNote = it }) {
            val f = api.byIsbn(n)
            if (f?.title == null) { lookupNote = t("Nothing found for this ISBN. Enter the title below."); return@act }
            for ((k, x) in listOf("title" to f.title, "author" to f.author, "publisher" to f.publisher, "publication_year" to f.year)) if (x != null && draft[k].isNullOrBlank()) put(k, x)
            if (f.cover != null && draft["_photo"] == null) put("_cover", f.cover)
            lookupNote = t(if (f.cover != null) "Found, with its real cover. Check the details, then save." else "Found. Check the details, then save.")
        }
    }
    fun searchCovers(words: String) {
        if (words.isBlank()) return
        covers = emptyList(); lookupNote = t("Searching…")
        act({ lookupNote = it }) {
            covers = api.covers(words.trim())
            lookupNote = t(if (covers.isEmpty()) "No cover found. Try fewer words, or write a Bangla name in English letters, such as Aranyak." else "Tap the cover that matches your book.")
        }
    }
    fun pickCover(id: Int) { draft["_photo"]?.let { File(it).delete() }; put("_photo", null); put("_cover", "https://covers.openlibrary.org/b/id/$id-L.jpg"); covers = emptyList(); lookupNote = "" }
    fun clearCover() { draft["_photo"]?.let { File(it).delete() }; put("_photo", null); put("_cover", null) }
    fun clearFinder() { covers = emptyList(); lookupNote = "" }

    /* ---------- Do I own this? ---------- */
    class Answer(val text: String, val hits: List<Book>, val found: Found?)
    var answer by mutableStateOf<Answer?>(null)
    fun own(text: String) {
        val n = text.replace(Regex("[\\s-]"), ""); val isIsbn = Regex("\\d{13}|\\d{9}[\\dXx]").matches(n)
        val hits = if (isIsbn) books.filter { it.isbn?.let(::isbnCore) == isbnCore(n) } else plain(text).let { q -> if (q.isEmpty()) emptyList() else books.filter { q in it.search } }
        answer = Answer(if (isIsbn) n else text.trim(), hits, null)
        if (isIsbn && hits.isEmpty()) act {
            val f = api.byIsbn(n)
            // The book may be listed without its ISBN, so compare the title too
            if (f?.title != null && answer?.text == n) answer = Answer(n, books.filter { plain(it.title) == plain(f.title) }, f)
        }
    }
    private fun isbnCore(s: String) = s.filter { it.isDigit() || it == 'x' || it == 'X' }.let { if (it.length == 13) it.drop(3) else it }.take(9)

    /* ---------- Checking a shelf ---------- */
    var checkShelf by mutableStateOf<String?>(null)
    val scanned = mutableStateListOf<String>()
    fun resetCheck() { scanned.clear(); checkShelf = null }
    /** Returns true when the label is a new one. */
    fun checkScan(text: String): Boolean {
        val b = findByLink(text, books) ?: run { note = t("This is not a label from this library."); return false }
        if (b.id in scanned) return false
        scanned += b.id; return true
    }

    /* ---------- Family ---------- */
    private fun loadMembers() = act { members = api.members() }
    fun addMember(email: String, name: String, done: () -> Unit) = act { api.addMember(email.trim(), name.trim()); members = api.members(); note = t("Member added."); done() }
    fun removeMember(m: Member) = act { api.removeMember(m.id); members = api.members() }

    /* ---------- Backup ---------- */
    fun backup(uri: Uri) = act {
        val f = listOf("book_code", "title", "author", "category", "shelf_location", "publisher", "publication_year", "language", "isbn", "reading_status", "purchase_date", "purchase_price", "is_borrowed", "borrowed_by", "borrowed_on", "due_on", "notes", "cover_url")
        fun cell(s: String?) = "\"" + s.orEmpty().replace("\"", "\"\"") + "\""
        val text = "\uFEFF" + (listOf(f.joinToString(",") { cell(it) }) + books.map { b -> f.joinToString(",") { cell(b.j.str(it)) } }).joinToString("\r\n")
        withContext(Dispatchers.IO) { getApplication<Application>().contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
        note = t("List saved.")
    }
}
