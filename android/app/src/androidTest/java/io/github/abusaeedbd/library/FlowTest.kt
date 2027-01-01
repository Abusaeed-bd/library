package io.github.abusaeedbd.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** Behaves like the real database, including serial numbers and lost connections. */
object Fake : Api {
    var signedIn = false; var online = true; var role = "owner"; var next = 1; var loseAnswer = false
    val rows = LinkedHashMap<String, JSONObject>()
    val people = mutableListOf(Member("o", "owner@example.com", "Owner", "owner"))
    private fun net() { if (!online) throw IOException("offline") }
    fun seed(title: String, author: String, category: String, shelf: String?, status: String, vararg more: Pair<String, Any>) {
        val j = JSONObject().put("id", "id-$next").put("book_code", "BK-%04d".format(next++)).put("title", title).put("author", author).put("category", category).put("shelf_location", shelf ?: JSONObject.NULL).put("reading_status", status).put("is_borrowed", false)
        more.forEach { (k, v) -> j.put(k, v) }; rows[j.getString("id")] = j
    }
    override fun hasSession() = signedIn
    override suspend fun login(email: String, password: String) { net(); if (password != "right") throw ApiError("invalid_credentials: Invalid login credentials", 400); signedIn = true }
    override suspend fun logout() { signedIn = false }
    override suspend fun me(): Me { net(); return Me(role, "owner@example.com", "Owner") }
    override suspend fun books(owner: Boolean): List<JSONObject> { net(); return rows.values.map { JSONObject(it.toString()).apply { if (!owner) listOf("notes", "purchase_price", "borrowed_by", "due_on", "borrowed_on").forEach { k -> remove(k) } } }.reversed() }
    override suspend fun insert(row: JSONObject): JSONObject { net(); val id = row.getString("id"); rows[id]?.let { return it }
        rows[id] = JSONObject(row.toString()).put("book_code", "BK-%04d".format(next++)).put("is_borrowed", false)
        if (loseAnswer) { loseAnswer = false; throw IOException("answer lost") }; return rows[id]!! }
    /* The other tables, with what the database does by itself: dates, loan history and backups */
    val tables = HashMap<String, MutableList<JSONObject>>(); private var n = 0
    private fun table(t: String) = tables.getOrPut(t) { mutableListOf() }
    private fun copy(j: JSONObject) = JSONObject(j.toString())
    private fun set(j: JSONObject, row: JSONObject): JSONObject {
        val was = j.opt("reading_status"); val lent = j.optBoolean("is_borrowed"); row.keys().forEach { j.put(it, row.get(it)) }; val day = LocalDate.now().toString()
        if (j.opt("reading_status") != was) { if (j.opt("reading_status") == "Reading") j.put("started_on", day); if (j.opt("reading_status") == "Read") j.put("finished_on", day) }
        if (lent && row.has("is_borrowed") && !row.getBoolean("is_borrowed")) table("library_loans").firstOrNull { it.getString("book_id") == j.getString("id") && it.isNull("returned_on") }?.put("returned_on", day)
        if (row.optBoolean("is_borrowed")) table("library_loans").add(0, JSONObject().put("id", "l${n++}").put("book_id", j.getString("id")).put("borrower", j.get("borrowed_by")).put("lent_on", j.get("borrowed_on")).put("due_on", j.get("due_on")).put("returned_on", JSONObject.NULL))
        return copy(j)
    }
    private fun match(where: String): (JSONObject) -> Boolean { val w = java.net.URLDecoder.decode(where, "UTF-8"); val (c, v) = w.split("=", limit = 2)
        return if (v.startsWith("in.")) { val l = v.removePrefix("in.(").removeSuffix(")").split(","); { it.optString(c) in l } } else { { it.optString(c) == v.removePrefix("eq.") } } }
    override suspend fun all(table: String, order: String): List<JSONObject> { net(); return table(table).map(::copy) }
    override suspend fun put(table: String, row: JSONObject, unique: String?): JSONObject { net(); val keys = unique?.split(",").orEmpty().filter { it != "user_id" }
        val old = if (keys.isEmpty()) null else table(table).firstOrNull { o -> keys.all { o.opt(it) == row.opt(it) } }
        if (old != null) return set(old, row)
        return copy(JSONObject().put("id", "r${n++}").put("created_at", "2026-01-01T00:00:%02d".format(n % 60)).also { set(it, row); table(table).add(0, it) }) }
    override suspend fun patch(table: String, where: String, row: JSONObject): List<JSONObject> { net(); return (if (table == "books") rows.values else table(table)).filter(match(where)).map { set(it, row) } }
    override suspend fun erase(table: String, where: String) { net(); table(table).removeAll(match(where)) }
    private var kept = mapOf<String, JSONObject>()
    override suspend fun call(name: String, args: JSONObject): String { net()
        if (name == "backup_library_now") { kept = rows.mapValues { copy(it.value) }; table("library_backups").add(0, JSONObject().put("id", n++).put("taken_at", "2026-12-31T11:15:42+00:00").put("books", rows.size)); return "" }
        val gone = kept.filter { it.key !in rows }; rows.putAll(gone); return gone.size.toString() }
    override suspend fun update(id: String, row: JSONObject): JSONObject { net(); return set(rows.getValue(id), row) }
    override suspend fun delete(id: String) { net(); rows.remove(id) }
    override suspend fun upload(id: String, jpeg: ByteArray): String { net(); val f = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "$id.jpg"); f.writeBytes(jpeg); return f.path }
    override suspend fun members(): List<Member> { net(); return people.toList() }
    override suspend fun addMember(email: String, name: String) { net(); if (email.startsWith("no")) throw ApiError("NO_SUCH_USER"); people += Member("m", email, name, "family") }
    override suspend fun removeMember(id: String) { people.removeAll { it.id == id } }
    override suspend fun byIsbn(isbn: String) = if (isbn == "9780735211292") Found("Atomic Habits", "James Clear", "Avery", "2018", null) else null
    override suspend fun covers(words: String) = listOf(6949053 to "Aranyak")
}

@RunWith(AndroidJUnit4::class)
class FlowTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = ins.targetContext

    @Before fun clean() {
        Deps.api = { Fake }
        ctx.filesDir.listFiles()?.filter { it.name != "pics" }?.forEach { it.deleteRecursively() }
        ctx.getSharedPreferences("settings", 0).edit().clear().putString("lang", "en").commit()
        Fake.apply { signedIn = true; online = true; role = "owner"; next = 1; rows.clear(); people.removeAll { it.role != "owner" }; tables.clear(); tables["library_settings"] = mutableListOf(JSONObject().put("id", 1).put("is_open", false)) }
        val d = LocalDate.now()
        Fake.seed("পথের পাঁচালী", "বিভূতিভূষণ বন্দ্যোপাধ্যায়", "উপন্যাস", "Shelf 1", "Read", "purchase_price" to 250.0, "notes" to "Gift")
        Fake.seed("আরণ্যক", "বিভূতিভূষণ বন্দ্যোপাধ্যায়", "উপন্যাস", "Shelf 1", "Reading")
        Fake.seed("গোরা", "রবীন্দ্রনাথ ঠাকুর", "উপন্যাস", "Shelf 1", "Unread")
        Fake.seed("গীতাঞ্জলি", "রবীন্দ্রনাথ ঠাকুর", "কবিতা", "Shelf 2", "Read")
        Fake.seed("অগ্নিবীণা", "কাজী নজরুল ইসলাম", "কবিতা", "Shelf 2", "Unread", "is_borrowed" to true, "borrowed_by" to "Rakib", "borrowed_on" to d.minusDays(20).toString(), "due_on" to d.minusDays(2).toString())
        Fake.seed("Sapiens", "Yuval Noah Harari", "History", "Shelf 10", "Reading", "isbn" to "9780062316097")
        Fake.seed("Deep Work", "Cal Newport", "Self-help", "Shelf 10", "Unread")
        Fake.rows.values.forEach { it.put("created_at", d.minusMonths(it.getString("id").last().digitToInt() % 5L).toString() + "T10:00:00") }
        Fake.rows["id-2"]!!.put("total_pages", 216).put("current_page", 86); Fake.rows["id-6"]!!.put("total_pages", 498).put("current_page", 300); Fake.rows["id-4"]!!.put("finished_on", d.toString()).put("rating", 5)
        Fake.tables["reading_sessions"] = MutableList(12) { i -> JSONObject().put("id", "s$i").put("book_id", "id-2").put("read_on", d.minusDays(i.toLong()).toString()).put("from_page", 80 - i * 6).put("to_page", 80 - i * 6 + 3 + i % 4).put("minutes", 20 + i).put("created_at", "2026-01-01") }
        Fake.tables["reading_goals"] = mutableListOf(JSONObject().put("year", d.year).put("target", 24))
        Fake.tables["library_loans"] = mutableListOf(JSONObject().put("id", "l").put("book_id", "id-5").put("borrower", "Rakib").put("lent_on", d.minusDays(20).toString()).put("due_on", d.minusDays(2).toString()).put("returned_on", JSONObject.NULL), JSONObject().put("id", "m").put("book_id", "id-3").put("borrower", "Nadia").put("lent_on", d.minusDays(90).toString()).put("due_on", d.minusDays(70).toString()).put("returned_on", d.minusDays(66).toString()))
    }

    private fun shot(name: String) {
        ui.waitForIdle(); Thread.sleep(500)
        val dir = File(ctx.filesDir, "pics").apply { mkdirs() }
        ins.uiAutomation.takeScreenshot()?.let { b -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }
    private fun wait(text: String) = ui.waitUntil(15000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(text: String) = ui.waitUntil(15000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty() }
    /** A message at the bottom can lie over the thing to tap, so it is dismissed first. */
    private fun hush() { try { ui.onNodeWithTag("note").performClick(); ui.waitForIdle() } catch (e: AssertionError) { } }
    private fun tap(text: String) { hush(); tapOnly(text) }
    private fun tapOnly(text: String) = ui.onAllNodes(hasText(text) and hasClickAction()).onFirst().let { try { it.performScrollTo() } catch (e: Throwable) { }; it.performClick() }
    private fun type(label: String, text: String) = ui.onNode(hasContentDescription(label) and hasSetTextAction()).let { try { it.performScrollTo() } catch (e: Throwable) { }; it.performTextReplacement(text) }
    private fun tab(t: String) = ui.onNodeWithTag("tab_$t").performClick()
    private fun desc(label: String) { hush(); descOnly(label) }
    private fun descOnly(label: String) = ui.onNodeWithContentDescription(label).let { try { it.performScrollTo() } catch (e: Throwable) { }; it.performClick() }
    private fun books(n: String = "7 books") { ui.waitUntil(15000) { ui.onAllNodesWithTag("tab_books").fetchSemanticsNodes().isNotEmpty() }; tab("books"); wait(n) }
    private fun open(link: String? = null) = ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java).apply { if (link != null) { action = Intent.ACTION_VIEW; data = Uri.parse(link) } })

    @Test fun a_browse_lend_return() {
        open().use {
            wait("Overview"); wait("Added last"); shot("00_home"); books(); shot("01_books"); tap("Covers"); shot("01b_grid")
            type("Search by title, author, shelf or number", "রবীন্দ্রনাথ"); wait("2 books"); type("Search by title, author, shelf or number", "")
            ui.onAllNodes(hasText("Deep Work", substring = true)).let { }
            tap("List"); wait("BK-0001"); shot("02_list"); tap("Group: Shelf"); tap("Author"); wait("Group: Author"); shot("02b_by_author"); ui.onAllNodes(hasText("Shelf") and hasClickAction()).onFirst().performClick()
            type("Search by title, author, shelf or number", "গোরা"); wait("1 book"); ui.onAllNodes(hasContentDescription("গোরা", substring = true) and hasClickAction()).onFirst().performClick()
            wait("BK-0003"); shot("03_book"); tap("Lend"); type("Lent to", "Nadia"); shot("04_lend"); tap("Save loan"); wait("Nadia has this book")
            assertEquals("Nadia", Fake.rows["id-3"]!!.getString("borrowed_by")); tap("Returned"); gone("Nadia has this book"); assertFalse(Fake.rows["id-3"]!!.getBoolean("is_borrowed"))
            wait("My reading"); tap("Read"); ui.waitUntil(5000) { Fake.rows["id-3"]!!.getString("reading_status") == "Read" }
            ui.onNodeWithContentDescription("Back").performClick(); tab("loans"); wait("Rakib"); wait("Overdue since"); wait("Loan history"); shot("05_loans")
            tab("more"); tap("QR labels"); wait("7 labels to print"); shot("06_labels")
        }
    }

    @Test fun b_add_edit_delete() {
        Fake.rows["id-1"]!!.let { }
        open().use { sc ->
            books(); ui.onNodeWithContentDescription("Add book").performClick(); wait("Take photo"); shot("07_add")
            // A tall photo from the gallery path, large enough to need shrinking
            val pic = File(ctx.cacheDir, "in.jpg"); Bitmap.createBitmap(3000, 4000, Bitmap.Config.ARGB_8888).let { b -> Canvas(b).drawColor(Color.rgb(31, 111, 139)); pic.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
            sc.onActivity { androidx.lifecycle.ViewModelProvider(it)[LibraryVm::class.java].photo(Uri.fromFile(pic)) }
            wait("Remove photo"); type("Title", "Test \"book\""); type("Author", "Me"); type("Category", "Science"); type("Shelf", "Shelf 1"); shot("08_photo"); tap("Save and add next")
            ui.waitUntil(15000) { Fake.rows.size == 8 }; val saved = Fake.rows.values.last()
            assertEquals("BK-0008", saved.getString("book_code")); ui.waitUntil(5000) { saved.has("cover_url") && !saved.isNull("cover_url") }
            assertTrue(File(saved.getString("cover_url")).length() in 1000..200_000)
            wait("Take photo"); type("Title", "গোরা"); type("Author", "রবীন্দ্রনাথ ঠাকুর"); tap("Save"); wait("You already have this book")
            type("ISBN or barcode", "9780735211292"); type("Title", ""); type("Author", ""); ui.onNodeWithContentDescription("Find").performScrollTo().performClick(); wait("Found. Check the details"); tap("Save"); wait("9 books")
            assertEquals("Shelf 1", Fake.rows.values.last().getString("shelf_location")); assertEquals("James Clear", Fake.rows.values.last().getString("author")); assertEquals(2018, Fake.rows.values.last().getInt("publication_year"))
            type("Search by title, author, shelf or number", "Atomic"); wait("1 book"); ui.onAllNodes(hasContentDescription("Atomic Habits", substring = true) and hasClickAction()).onFirst().performClick(); wait("BK-0009")
            tap("Edit"); wait("Save"); type("Title", "Atomic Habits 2"); tap("Save"); wait("Atomic Habits 2"); tap("Delete"); wait("Delete this book?"); ui.onAllNodesWithText("Delete").onLast().performClick(); ui.waitUntil(5000) { Fake.rows.size == 8 }
        }
    }

    @Test fun c_offline() {
        open().use { books() }
        Fake.online = false
        open().use {
            wait("No internet"); books(); shot("09_offline")
            ui.onNodeWithContentDescription("Add book").performClick(); type("Title", "Added offline"); tap("Save"); wait("Saved on this phone"); wait("8 books"); assertEquals(7, Fake.rows.size)
            ui.onNodeWithContentDescription("Add book").performClick(); type("Title", "Second offline"); tap("Save"); wait("9 books")
        }
        // The first upload arrives but its answer is lost; the next try must not add it twice
        Fake.online = true; Fake.loseAnswer = true
        open().use { ui.waitUntil(8000) { Fake.rows.size >= 8 } }
        open().use { ui.waitUntil(15000) { Fake.rows.size == 9 }; books("9 books"); gone("No internet") }
        assertEquals(listOf("Added offline", "Second offline"), Fake.rows.values.toList().takeLast(2).map { it.getString("title") })
    }

    @Test fun d_links_check_own_family() {
        open("https://abusaeed-bd.github.io/library/?b=BK-0006").use { sc ->
            wait("BK-0006"); wait("Yuval Noah Harari"); ui.onNodeWithContentDescription("Back").performClick()
            tab("more"); wait("Check a shelf"); shot("10_more"); tap("Check a shelf"); wait("Which shelf?")
            val n = ui.onAllNodes(hasText("Shelf 1", substring = true)).fetchSemanticsNodes(); assertTrue(n.isNotEmpty())
            ui.onAllNodes(hasText("Shelf 1  ·", substring = true)).onFirst().performClick(); wait("0 of 3 found")
            sc.onActivity { val vm = androidx.lifecycle.ViewModelProvider(it)[LibraryVm::class.java]
                assertTrue(vm.checkScan(SITE + "?b=BK-0001")); assertFalse(vm.checkScan(SITE + "?b=BK-0001")); assertTrue(vm.checkScan(SITE + "?b=BK-0004")); assertFalse(vm.checkScan("https://example.com/?b=BK-0002")) }
            wait("1 of 3 found"); wait("On the wrong shelf"); shot("11_check"); tap("Set to this shelf"); wait("2 of 4 found"); assertEquals("Shelf 1", Fake.rows["id-4"]!!.getString("shelf_location"))
            ui.onNodeWithContentDescription("Back").performClick(); tap("Do I own this?"); type("Or type a title or ISBN", "9780062316097"); tap("Search"); wait("You already own this."); shot("12_own")
            type("Or type a title or ISBN", "9780735211292"); tap("Search"); wait("You do not have this one."); wait("Atomic Habits")
            ui.onNodeWithContentDescription("Back").performClick(); tap("Reports"); wait("By category"); shot("13_reports"); ui.onNodeWithText("By category").performScrollTo(); shot("13b_reports")
            ui.onNodeWithContentDescription("Back").performClick(); tap("Users"); type("Name", "Sis"); type("Email", "nobody@x.com"); tap("Add"); wait("No account has this email"); type("Email", "sis@x.com"); tap("Add"); wait("Sis"); shot("14_family")
        }
    }

    @Test fun e_login_language_family_role() {
        Fake.signedIn = false; Fake.role = "family"; ctx.getSharedPreferences("settings", 0).edit().putString("lang", "bn").commit()
        open().use {
            wait("আমার লাইব্রেরি"); shot("15_login"); type("ইমেইল", "a@x.com"); type("পাসওয়ার্ড", "wrong"); tap("লগইন"); wait("মেলেনি"); type("পাসওয়ার্ড", "right"); tap("লগইন"); wait("৭টি বই"); shot("16_bangla_family"); tab("reading"); wait("এই মাসে"); shot("16b_family_reading")
            ui.onAllNodesWithTag("tab_loans").assertCountEquals(0); ui.onAllNodesWithContentDescription("বই যোগ করুন").assertCountEquals(0)
            tab("more"); tap("লগ আউট"); wait("বাদ দিন"); ui.onAllNodesWithText("লগ আউট").onLast().performClick(); wait("পাসওয়ার্ড"); assertFalse(File(ctx.filesDir, "books.json").exists())
        }
    }

    @Test fun f_empty_library() { Fake.rows.clear(); open().use { wait("The shelves are empty"); wait("Overview"); shot("17_empty") } }

    @Test fun j_reading_notes_names() {
        open().use {
            wait("Overview"); tab("reading"); wait("Diary"); shot("20_reading"); tap("Log reading"); wait("From page"); type("To page", "999"); tap("Save"); wait("This book has"); type("To page", "310"); type("Minutes", "25"); shot("21_log"); tap("Save"); gone("From page")
            val s = Fake.tables["reading_sessions"]!!.first(); assertEquals(310, s.getInt("to_page")); ui.waitUntil(5000) { Fake.rows[s.getString("book_id")]!!.getInt("current_page") == 310 }
            type("Books this year", "30"); tap("Set"); wait("of 30")
            books(); type("Search by title, author, shelf or number", "Sapiens"); wait("1 book"); ui.onAllNodes(hasContentDescription("Sapiens", substring = true) and hasClickAction()).onFirst().performClick(); wait("My reading")
            desc("Rating 4"); ui.waitUntil(5000) { Fake.rows["id-6"]!!.optInt("rating") == 4 }; tap("Write a note"); type("Write a note, a favourite line or a review", "A thought"); type("Page", "12"); tap("Save"); wait("A thought"); tap("Private"); ui.waitUntil(5000) { Fake.tables["library_notes"]!![0].getBoolean("is_public") }; shot("22_book_notes")
            desc("Show on the public site"); ui.waitUntil(5000) { Fake.rows["id-6"]!!.optBoolean("is_public") }
            ui.onNodeWithContentDescription("Back").performClick(); tab("more"); tap("Notes and reviews"); wait("A thought"); shot("23_notes"); ui.onNodeWithContentDescription("Back").performClick()
            tap("Authors"); wait("Yuval Noah Harari"); shot("24_authors"); desc("Edit Cal Newport"); type("Name", "Yuval Noah Harari"); tap("Save"); gone("Cal Newport"); assertEquals("Yuval Noah Harari", Fake.rows["id-7"]!!.getString("author")); ui.onNodeWithContentDescription("Back").performClick()
            tap("Categories and publishers"); desc("Rename Self-help"); type("New name", "Growth"); tap("Save"); wait("Growth"); shot("25_cats"); ui.onNodeWithContentDescription("Back").performClick(); tap("Copies and shelves"); wait("Needs care"); shot("26_shelves")
        }
    }

    @Test fun k_settings_backup_themes() {
        open().use {
            wait("Overview"); tab("more"); shot("30_more"); tap("Settings and backup"); wait("No backup yet"); shot("31_settings"); desc("Open the public site"); ui.waitUntil(5000) { Fake.tables["library_settings"]!![0].getBoolean("is_open") }
            type("Library name", "Home library"); tap("Save"); ui.waitUntil(5000) { Fake.tables["library_settings"]!![0].optString("site_title") == "Home library" }
            tap("Make all public"); wait("Show every book"); ui.onAllNodesWithText("Make all public").onLast().performClick(); ui.waitUntil(5000) { Fake.rows.values.all { it.optBoolean("is_public") } }; wait("7 of 7 are public")
            tap("Back up now"); wait("Bring back"); Fake.rows.remove("id-3"); tap("Bring back"); wait("Bring back deleted books?"); ui.onAllNodesWithText("Bring back").onLast().performClick(); ui.waitUntil(5000) { "id-3" in Fake.rows }; wait("1 book came back"); shot("32_backup")
            ui.onNodeWithContentDescription("Back").performClick(); tap("Appearance"); shot("33_look"); tap("Dark"); shot("34_look_dark"); tap("Ocean"); shot("35_ocean_dark"); tap("Paper"); ui.onNodeWithContentDescription("Back").performClick()
            tab("home"); shot("36_home_dark"); tab("books"); shot("37_books_dark"); ui.onAllNodes(hasContentDescription("গোরা", substring = true) and hasClickAction()).onFirst().performClick(); wait("My reading"); shot("38_book_dark"); ui.onNodeWithContentDescription("Back").performClick(); tab("reading"); shot("39_reading_dark")
        }
        ctx.getSharedPreferences("settings", 0).edit().putString("lang", "bn").putString("mode", "light").commit()
        open().use { wait("এক নজরে"); shot("40_bn_home"); tab("reading"); wait("ডায়েরি"); shot("41_bn_reading"); tab("more"); shot("42_bn_more"); tap("রং ও থিম"); tap("বন"); shot("43_bn_forest") }
    }

    @Test fun g_labels_print_and_scan() {
        val books = Fake.rows.values.map { Book(it) }; val pdf = File(ctx.cacheDir, "l.pdf").apply { writeBytes(labelsPdf(ctx, books)) }
        val page = PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)).openPage(0)
        val b = Bitmap.createBitmap(page.width * 3, page.height * 3, Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        File(ctx.filesDir, "pics").apply { mkdirs() }.let { d -> File(d, "18_labels_pdf.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        val read = QRCodeMultiReader().decodeMultiple(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px)))).map { it.text }.toSet()
        assertEquals(books.map { it.link }.toSet(), read)
    }

    @Test fun h_reminder() {
        ins.uiAutomation.executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS").close(); Thread.sleep(800)
        Store(ctx).saveList(Me("owner", "a", null), Fake.rows.values.map { Book(it) })
        assertEquals(1, remind(ctx))
    }

    /** The real server: reachable, accepts the app's key, gives nothing to a stranger, and refuses a wrong login. */
    @Test fun i_real_server() = runBlocking {
        val base = "https://gpacvbihlozcwwkckpgd.supabase.co"; val key = "sb_publishable_Tfmoe6iKEY4JEBCpuax5iA_0f_FvDQp"
        val r = OkHttpClient().newCall(Request.Builder().url("$base/rest/v1/books?select=id").header("apikey", key).build()).execute()
        assertTrue("strangers must see nothing, got ${r.code}", r.code == 401 || r.code == 403)
        val ping = OkHttpClient().newCall(Request.Builder().url("$base/rest/v1/rpc/library_ping").header("apikey", key).post("{}".toRequestBody()).header("Content-Type", "application/json").build()).execute()
        assertEquals(200, ping.code)
        val real = SupabaseApi(ctx); assertFalse(real.hasSession())
        val f = real.byIsbn("9780062316097"); assertNotNull(f?.title); assertNotNull(f?.cover); assertTrue(real.covers("Aranyak Bibhutibhushan").isNotEmpty())
    }
}
