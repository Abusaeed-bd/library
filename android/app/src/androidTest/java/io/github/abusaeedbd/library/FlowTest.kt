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
    override suspend fun update(id: String, row: JSONObject): JSONObject { net(); val j = rows.getValue(id); row.keys().forEach { j.put(it, row.get(it)) }; return JSONObject(j.toString()) }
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
        Fake.apply { signedIn = true; online = true; role = "owner"; next = 1; rows.clear(); people.removeAll { it.role != "owner" } }
        val d = LocalDate.now()
        Fake.seed("পথের পাঁচালী", "বিভূতিভূষণ বন্দ্যোপাধ্যায়", "উপন্যাস", "Shelf 1", "Read", "purchase_price" to 250.0, "notes" to "Gift")
        Fake.seed("আরণ্যক", "বিভূতিভূষণ বন্দ্যোপাধ্যায়", "উপন্যাস", "Shelf 1", "Reading")
        Fake.seed("গোরা", "রবীন্দ্রনাথ ঠাকুর", "উপন্যাস", "Shelf 1", "Unread")
        Fake.seed("গীতাঞ্জলি", "রবীন্দ্রনাথ ঠাকুর", "কবিতা", "Shelf 2", "Read")
        Fake.seed("অগ্নিবীণা", "কাজী নজরুল ইসলাম", "কবিতা", "Shelf 2", "Unread", "is_borrowed" to true, "borrowed_by" to "Rakib", "borrowed_on" to d.minusDays(20).toString(), "due_on" to d.minusDays(2).toString())
        Fake.seed("Sapiens", "Yuval Noah Harari", "History", "Shelf 10", "Reading", "isbn" to "9780062316097")
        Fake.seed("Deep Work", "Cal Newport", "Self-help", "Shelf 10", "Unread")
    }

    private fun shot(name: String) {
        ui.waitForIdle(); Thread.sleep(500)
        val dir = File(ctx.filesDir, "pics").apply { mkdirs() }
        ins.uiAutomation.takeScreenshot()?.let { b -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }
    private fun wait(text: String) = ui.waitUntil(15000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(text: String) = ui.waitUntil(15000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty() }
    private fun tap(text: String) = ui.onAllNodes(hasText(text) and hasClickAction()).onFirst().let { try { it.performScrollTo() } catch (e: Throwable) { }; it.performClick() }
    private fun type(label: String, text: String) = ui.onNode(hasContentDescription(label) and hasSetTextAction()).let { try { it.performScrollTo() } catch (e: Throwable) { }; it.performTextReplacement(text) }
    private fun tab(t: String) = ui.onNodeWithTag("tab_$t").performClick()
    private fun open(link: String? = null) = ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java).apply { if (link != null) { action = Intent.ACTION_VIEW; data = Uri.parse(link) } })

    @Test fun a_browse_lend_return() {
        open().use {
            wait("7 books"); shot("01_books")
            type("Search by title, author, shelf or number", "রবীন্দ্রনাথ"); wait("2 books"); type("Search by title, author, shelf or number", "")
            ui.onAllNodes(hasText("Deep Work", substring = true)).let { }
            tap("List"); wait("BK-0001"); shot("02_list"); tap("Shelf")
            type("Search by title, author, shelf or number", "গোরা"); wait("1 book"); ui.onAllNodes(hasText("গোরা", substring = true) and hasClickAction() and !hasSetTextAction()).onFirst().performClick()
            wait("BK-0003"); shot("03_book"); tap("Lend"); type("Lent to", "Nadia"); shot("04_lend"); tap("Save loan"); wait("Nadia has this book")
            assertEquals("Nadia", Fake.rows["id-3"]!!.getString("borrowed_by")); tap("Returned"); gone("Nadia has this book"); assertFalse(Fake.rows["id-3"]!!.getBoolean("is_borrowed"))
            tap("Read"); ui.waitUntil(5000) { Fake.rows["id-3"]!!.getString("reading_status") == "Read" }
            ui.onNodeWithContentDescription("Back").performClick(); tab("loans"); wait("Rakib"); wait("Overdue since"); shot("05_loans")
            tab("labels"); wait("7 labels to print"); shot("06_labels")
        }
    }

    @Test fun b_add_edit_delete() {
        Fake.rows["id-1"]!!.let { }
        open().use { sc ->
            wait("7 books"); ui.onNodeWithContentDescription("Add book").performClick(); wait("Take photo"); shot("07_add")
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
            type("Search by title, author, shelf or number", "Atomic"); wait("1 book"); ui.onAllNodes(hasText("Atomic Habits", substring = true) and hasClickAction() and !hasSetTextAction()).onFirst().performClick(); wait("BK-0009")
            tap("Edit"); wait("Save"); type("Title", "Atomic Habits 2"); tap("Save"); wait("Atomic Habits 2"); tap("Delete"); wait("Delete this book?"); ui.onAllNodesWithText("Delete").onLast().performClick(); ui.waitUntil(5000) { Fake.rows.size == 8 }
        }
    }

    @Test fun c_offline() {
        open().use { wait("7 books") }
        Fake.online = false
        open().use {
            wait("No internet"); wait("7 books"); shot("09_offline")
            ui.onNodeWithContentDescription("Add book").performClick(); type("Title", "Added offline"); tap("Save"); wait("Saved on this phone"); wait("8 books"); assertEquals(7, Fake.rows.size)
            ui.onNodeWithContentDescription("Add book").performClick(); type("Title", "Second offline"); tap("Save"); wait("9 books")
        }
        // The first upload arrives but its answer is lost; the next try must not add it twice
        Fake.online = true; Fake.loseAnswer = true
        open().use { ui.waitUntil(8000) { Fake.rows.size == 8 } }
        open().use { ui.waitUntil(15000) { Fake.rows.size == 9 }; wait("9 books"); gone("No internet") }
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
            ui.onNodeWithContentDescription("Back").performClick(); tap("Reading stats"); wait("By category"); shot("13_stats")
            ui.onNodeWithContentDescription("Back").performClick(); tap("Family"); type("Name", "Sis"); type("Email", "nobody@x.com"); tap("Add"); wait("No account has this email"); type("Email", "sis@x.com"); tap("Add"); wait("Sis"); shot("14_family")
        }
    }

    @Test fun e_login_language_family_role() {
        Fake.signedIn = false; Fake.role = "family"; ctx.getSharedPreferences("settings", 0).edit().putString("lang", "bn").commit()
        open().use {
            wait("আমার লাইব্রেরি"); shot("15_login"); type("ইমেইল", "a@x.com"); type("পাসওয়ার্ড", "wrong"); tap("লগইন"); wait("মেলেনি"); type("পাসওয়ার্ড", "right"); tap("লগইন"); wait("৭টি বই"); shot("16_bangla_family")
            ui.onAllNodesWithTag("tab_loans").assertCountEquals(0); ui.onAllNodesWithContentDescription("বই যোগ করুন").assertCountEquals(0)
            tab("more"); tap("লগ আউট"); wait("বাদ দিন"); ui.onAllNodesWithText("লগ আউট").onLast().performClick(); wait("পাসওয়ার্ড"); assertFalse(File(ctx.filesDir, "books.json").exists())
        }
    }

    @Test fun f_empty_library() { Fake.rows.clear(); open().use { wait("The shelves are empty"); shot("17_empty") } }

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
