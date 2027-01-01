package io.github.abusaeedbd.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

const val SITE = "https://abusaeed-bd.github.io/library/"

/* ---------- Language ---------- */
object Lang { var code by mutableStateOf("bn") }

private val bn get() = Lang.code == "bn"
private val locale get() = if (bn) Locale("bn", "BD") else Locale.UK

// "|2" at the end of a text only tells apart two uses of the same word
fun t(s: String, n: Int? = null): String =
    if (bn) BN[s] ?: s else (if (n == 1) ONE[s] else null) ?: s.substringBefore("|")

fun digits(s: String) = if (!bn) s else s.map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")
fun num(n: Number): String = digits(NumberFormat.getInstance(locale).format(n))
fun today(): String = LocalDate.now().toString()
fun day(iso: String?): String = try {
    if (iso == null) "" else digits(LocalDate.parse(iso.take(10)).format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)))
} catch (e: Exception) { iso.orEmpty() }
fun since(iso: String?) = if (bn) day(iso) + " থেকে" else "since " + day(iso)
fun year(y: Int): String = digits(y.toString())
fun month(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("MMM", locale))
fun moment(iso: String?): String = try { digits(java.time.OffsetDateTime.parse(iso!!.replace(" ", "T")).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM, h:mm a", locale))) } catch (e: Exception) { day(iso) }
fun plain(s: String?): String = Normalizer.normalize(s.orEmpty(), Normalizer.Form.NFC).lowercase().replace(Regex("\\s+"), " ").trim()

/* ---------- Books ---------- */
fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }

/** One book as the database holds it. [waiting] books were added offline and are not uploaded yet. */
class Book(val j: JSONObject, val waiting: Boolean = false, val photo: String? = null) {
    val id = j.str("id").orEmpty()
    val code = j.str("book_code")
    val title = j.str("title").orEmpty()
    val author = j.str("author")
    val category = j.str("category")
    val shelf = j.str("shelf_location")
    val publisher = j.str("publisher")
    val year = j.str("publication_year")
    val language = j.str("language")
    val isbn = j.str("isbn")
    val status = j.str("reading_status") ?: "Unread"
    val cover = photo ?: j.str("cover_url")
    val out = j.optBoolean("is_borrowed")
    val borrower = j.str("borrowed_by")
    val lentOn = j.str("borrowed_on")
    val due = j.str("due_on")
    val price = j.str("purchase_price")?.toDoubleOrNull()
    val bought = j.str("purchase_date")
    val notes = j.str("notes")
    val about = j.str("description")
    val pages = j.str("total_pages")?.toIntOrNull()
    val condition = j.str("condition")
    val current = j.str("current_page")?.toIntOrNull()
    val rating = j.str("rating")?.toIntOrNull() ?: 0
    val started = j.str("started_on")
    val finished = j.str("finished_on")
    val isPublic = j.optBoolean("is_public")
    val featured = j.optBoolean("is_featured")
    val created = j.str("created_at").orEmpty()
    val late get() = out && due != null && due < today()
    val key = plain(title) + "|" + plain(author)
    val serial = code?.let { Regex("\\d+").find(it)?.value?.toLongOrNull() }
    val link = SITE + if (code != null) "?b=$code" else "?id=$id"
    val search = listOf(title, author, isbn, publisher, category, code, shelf).joinToString("\n") { plain(it) }
}

/** Everything beyond the books themselves. Families get only their own reading. */
class Extras(val sessions: List<JSONObject>, val goals: List<JSONObject>, val authors: List<JSONObject>, val notes: List<JSONObject>, val loans: List<JSONObject>, val mine: List<JSONObject>, val settings: JSONObject) {
    fun with(sessions: List<JSONObject> = this.sessions, goals: List<JSONObject> = this.goals, authors: List<JSONObject> = this.authors, notes: List<JSONObject> = this.notes, loans: List<JSONObject> = this.loans, mine: List<JSONObject> = this.mine, settings: JSONObject = this.settings) =
        Extras(sessions, goals, authors, notes, loans, mine, settings)
    fun json(): JSONObject = JSONObject().put("sessions", JSONArray(sessions)).put("goals", JSONArray(goals)).put("authors", JSONArray(authors)).put("notes", JSONArray(notes)).put("loans", JSONArray(loans)).put("mine", JSONArray(mine)).put("settings", settings)
    companion object {
        fun of(j: JSONObject): Extras {
            fun l(k: String) = j.optJSONArray(k)?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
            return Extras(l("sessions"), l("goals"), l("authors"), l("notes"), l("loans"), l("mine"), j.optJSONObject("settings") ?: JSONObject())
        }
    }
}
fun JSONObject.int(k: String): Int? = str(k)?.toIntOrNull()
/** Pages read in one sitting. */
fun JSONObject.pagesRead(): Int { val a = int("from_page"); val b = int("to_page"); return if (a != null && b != null) b - a + 1 else 0 }
val MINE = listOf("reading_status", "current_page", "rating", "started_on", "finished_on")

val STATUSES = listOf("Unread", "Want to read", "Reading", "On hold", "Read", "Abandoned")
val CONDITIONS = listOf("Good", "Worn", "Damaged", "Lost")
val STARTER_CATEGORIES = listOf("Novel", "Short stories", "Poetry", "History", "Biography", "Religion", "Science", "Self-help", "Children")

/** Reads the book a scanned label or link points to. */
fun findByLink(text: String, books: List<Book>): Book? {
    if (!text.startsWith("https://abusaeed-bd.github.io/library/") && !text.startsWith("https://abusaeed.pro.bd/library/")) return null
    val query = text.substringAfter('?', "").split('&').associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
    return books.firstOrNull { it.code != null && it.code.equals(query["b"], true) } ?: books.firstOrNull { it.id == query["id"] }
}

/** Orders "Shelf 2" before "Shelf 10", with books that have no shelf last. */
val shelfOrder = Comparator<String?> { a, b ->
    if (a == null || b == null) (if (a == null) 1 else 0) - (if (b == null) 1 else 0)
    else {
        fun parts(s: String) = plain(s).map { if (it in '০'..'৯') '0' + (it - '০') else it }.joinToString("").replace(Regex("\\d+")) { it.value.padStart(8, '0') }
        parts(a).compareTo(parts(b))
    }
}
