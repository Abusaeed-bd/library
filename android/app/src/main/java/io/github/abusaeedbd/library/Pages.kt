package io.github.abusaeedbd.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.json.JSONObject
import java.time.LocalDate

/* ---------- Small parts ---------- */
@Composable
fun White(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Panel(modifier, Card, content)

@Composable
private fun Sheet(title: String, onClose: () -> Unit, body: @Composable ColumnScope.() -> Unit) = Dialog(onClose) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Paper).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Head(title, Modifier.weight(1f)); RoundBtn("close", t("Close"), onClick = onClose) }; body()
    }
}

@Composable
private fun Bar(part: Float, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(if (Look.skin.dark) Track else Sand)) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Green)) }

@Composable
private fun Progress(b: Book) { val at = b.current ?: 0
    if (b.pages != null) { Bar(at / b.pages.coerceAtLeast(1).toFloat(), Modifier.padding(top = 6.dp)); Small(t("Page {a} of {b}").replace("{a}", num(at)).replace("{b}", num(b.pages))) } else if (b.current != null) Small(t("Page {a}").replace("{a}", num(at)))
}

private fun stars(n: Int) = "★".repeat(n) + "☆".repeat(5 - n)

@Composable
private fun Mini(vm: LibraryVm, b: Book, more: @Composable ColumnScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { vm.open(b.id) }.padding(vertical = 5.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Cover(b, 44.dp); Column(Modifier.weight(1f)) { Txt(b.title, size = 16.sp, weight = FontWeight.Bold, max = 2); if (b.author != null) Small(b.author, max = 1); more() }
}

@Composable
private fun Bars(title: String, rows: List<Pair<String, Int>>) { if (rows.isNotEmpty()) White {
    Head(t(title)); val top = rows.maxOf { it.second }
    for ((k, n) in rows) Column { Row { Txt(k, Modifier.weight(1f), 16.sp, max = 1); Txt(num(n), size = 16.sp, weight = FontWeight.Bold) }; Box(Modifier.fillMaxWidth(n / top.toFloat()).height(8.dp).clip(CircleShape).background(VioletFill)) }
} }

@Composable
private fun Columns(title: String, rows: List<Pair<String, Int>>) = White {
    Head(t(title)); val top = rows.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(170.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
        for ((k, n) in rows) Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(if (n > 0) num(n) else "", size = 12.sp, max = 1); Box(Modifier.fillMaxWidth(.8f).height((3 + 118 * n / top).dp).clip(RoundedCornerShape(5.dp, 5.dp)).background(VioletFill)); Txt(k, size = 11.sp, color = Soft, max = 1)
        }
    }
}

@Composable
private fun Kpi(n: Int, label: String, modifier: Modifier, onClick: () -> Unit = {}) = Column(modifier.clip(RoundedCornerShape(18.dp)).background(Sand).clickable(role = Role.Button, onClick = onClick).padding(13.dp, 11.dp)) { Txt(num(n), size = 27.sp, weight = FontWeight.Bold, color = Violet); Txt(t(label), size = 14.sp, max = 1) }

@Composable
private fun Toggle(label: String, on: Boolean, text: String? = null, enabled: Boolean = true, name: String = label, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Txt(label, size = 16.sp, weight = FontWeight.SemiBold); if (text != null) Small(text) }
    Switch(on, onChange, Modifier.semantics { contentDescription = name }, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = VioletFill, checkedThumbColor = Color.White, uncheckedTrackColor = Deep, uncheckedThumbColor = Soft, uncheckedBorderColor = Soft))
}

private fun finished(vm: LibraryVm) = vm.books.filter { it.status == "Read" && it.finished?.startsWith(LocalDate.now().year.toString()) == true }

/* ---------- Overview ---------- */
@Composable
fun HomePage(vm: LibraryVm) {
    val all = vm.books; val now = all.filter { it.status == "Reading" }; var logging by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(EDGE, 16.dp), Arrangement.spacedBy(14.dp)) {
        Title(t("Overview"))
        if (all.isEmpty()) { Empty(t("The shelves are empty"), t("Type the title and author as on the cover."), t("Add book")) { vm.add() }; return@Column }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val m = Modifier.weight(1f)
            Kpi(all.map { it.key }.distinct().size, "Titles", m) { vm.search("") }; Kpi(all.size, "Copies", m) { vm.sub("shelves") }; Kpi(all.mapNotNull { it.author }.distinct().size, "Authors", m) { vm.sub("authors") } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val m = Modifier.weight(1f)
            Kpi(now.size, "Reading", m) { vm.go("reading") }; Kpi(all.count { it.status == "Read" }, "Read", m) { vm.sub("stats") }; Kpi(all.count { it.out }, "On loan", m) { vm.go("loans") } }
        val late = all.filter { it.late }
        if (late.isNotEmpty()) White(Modifier.border(2.dp, Warn.copy(alpha = .5f), RoundedCornerShape(22.dp))) { Head(t("Overdue")); for (b in late) Mini(vm, b) { Small((b.borrower ?: t("Someone")) + ", " + day(b.due), color = Warn) } }
        White {
            Head(t("Reading now")); if (now.isEmpty()) Small(t("No book is open right now.")) else for (b in now.take(5)) Mini(vm, b) { Progress(b) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (vm.x != null) Btn(t("Log reading"), Modifier.weight(1f), main = true) { logging = true }
                Btn(t("Pick a book for me"), Modifier.weight(1f), back = Deep) { val u = all.filter { it.status != "Read" && !it.out }; if (u.isEmpty()) vm.say(t("You have read every book. Time for a new one!")) else vm.open(u.random().id) }
            }
        }
        if (vm.x != null) Goal(vm)
        White { Head(t("Added last")); LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(all.sortedWith(compareByDescending<Book> { it.waiting }.thenByDescending { it.serial ?: 0 }).take(10), { it.id }) { b -> Volume(b, 96.dp) { vm.open(b.id) } } } }
    }
    if (logging) LogSheet(vm, null) { logging = false }
}

/* ---------- Reading ---------- */
@Composable
private fun Goal(vm: LibraryVm) {
    val y = LocalDate.now().year; val goal = vm.x?.goals?.firstOrNull { it.int("year") == y }?.int("target"); val done = finished(vm).size; var text by remember(goal) { mutableStateOf(goal?.toString().orEmpty()) }
    White {
        Head(t("Goal for {y}").replace("{y}", year(y)))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (goal != null) { val back = if (Look.skin.dark) Track else Sand; val fill = Green
                Box(Modifier.size(112.dp).drawBehind { val w = 13.dp.toPx(); val at = Offset(w / 2, w / 2); val s = Size(size.width - w, size.height - w); drawArc(back, 0f, 360f, false, at, s, style = Stroke(w)); drawArc(fill, -90f, 360f * (done / goal.toFloat()).coerceAtMost(1f), false, at, s, style = Stroke(w)) }, Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Txt(num(done), size = 28.sp, weight = FontWeight.Bold); Small(t("of {n}").replace("{n}", num(goal))) } } }
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                if (goal == null) Small(t("How many books do you want to finish this year?"))
                Field(t("Books this year"), text, type = KeyboardType.Number) { text = it.filter { c -> c.isDigit() }.take(3) }
                Btn(t("Set"), enabled = !vm.busy && (text.toIntOrNull() ?: 0) > 0 && text.toIntOrNull() != goal, back = Deep) { vm.goal(text.toInt()) }
            }
        }
    }
}

@Composable
private fun LogSheet(vm: LibraryVm, first: Book?, onClose: () -> Unit) {
    val list = remember { vm.books.filter { !it.waiting }.sortedByDescending { it.status == "Reading" } }
    var b by remember { mutableStateOf(first ?: list.firstOrNull()) }; val book = b ?: run { onClose(); return }
    var from by remember(book.id) { mutableStateOf(book.current?.let { (it + 1).toString() }.orEmpty()) }; var to by remember(book.id) { mutableStateOf("") }; var min by remember { mutableStateOf("") }; var on by remember { mutableStateOf(today()) }; var error by remember { mutableStateOf("") }; var q by remember { mutableStateOf("") }
    fun n(s: String) = s.filter { it.isDigit() }.take(5)
    Sheet(t("Log reading"), onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Cover(book, 48.dp); Column(Modifier.weight(1f)) { Txt(book.title, weight = FontWeight.Bold, max = 2); Progress(book) } }
        if (first == null && list.size > 1) { Field("", q, hint = t("Another book")) { q = it }; val some = list.filter { it.id != book.id && if (q.isBlank()) it.status == "Reading" else plain(q) in it.search }.take(6); if (some.isNotEmpty()) Chips { for (o in some) Chip(o.title, false) { b = o; q = "" } } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(t("From page"), from, Modifier.weight(1f), KeyboardType.Number) { from = n(it) }; Field(t("To page"), to, Modifier.weight(1f), KeyboardType.Number) { to = n(it) } }
        Field(t("Minutes"), min, type = KeyboardType.Number) { min = n(it).take(4) }; DateField(t("Date"), on) { on = (it ?: today()).let { d -> if (d > today()) today() else d } }
        if (error.isNotEmpty()) Txt(error, color = Warn)
        Btn(t("Save"), Modifier.fillMaxWidth(), main = true, enabled = !vm.busy) { error = vm.log(book, on, from.toIntOrNull(), to.toIntOrNull(), min.toIntOrNull(), onClose).orEmpty() }
    }
}

@Composable
fun ReadingPage(vm: LibraryVm) {
    val x = vm.x; var logging by remember { mutableStateOf(false) }; var gone by remember { mutableStateOf<JSONObject?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(EDGE, 16.dp), Arrangement.spacedBy(14.dp)) {
        Title(t("Reading|2")); if (x == null) { Small(t("You need internet for this.")); return@Column }
        Small(t("Only you see your reading diary.")); if (vm.books.isNotEmpty()) Btn(t("Log reading"), Modifier.fillMaxWidth(), main = true) { logging = true }
        val ss = x.sessions.sortedWith(compareByDescending<JSONObject> { it.str("read_on") }.thenByDescending { it.str("created_at") }); val month = ss.filter { it.str("read_on")?.startsWith(today().take(7)) == true }
        val days = ss.mapNotNull { it.str("read_on") }.toSet(); var run = 0; var d = LocalDate.now(); if (d.toString() !in days) d = d.minusDays(1); while (d.toString() in days) { run++; d = d.minusDays(1) }
        White { Head(t("This month")); Row { for ((n, l) in listOf(month.sumOf { it.pagesRead() } to "pages", month.sumOf { it.int("minutes") ?: 0 } to "minutes", run to "days in a row")) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Txt(num(n), size = 27.sp, weight = FontWeight.Bold, color = Violet); Small(t(l)) } } }
        Goal(vm)
        fun of(s: String) = vm.books.filter { it.status == s }
        White { Head(t("Reading now")); val now = of("Reading"); if (now.isEmpty()) Small(t("Open a book and set it to Reading.")) else for (b in now) Mini(vm, b) { Progress(b) } }
        if (ss.isNotEmpty()) Columns("Pages in the last 14 days", List(14) { LocalDate.now().minusDays(13L - it) }.map { k -> num(k.dayOfMonth) to ss.filter { it.str("read_on") == k.toString() }.sumOf { it.pagesRead() } })
        for (s in listOf("Want to read", "On hold")) of(s).let { l -> if (l.isNotEmpty()) White { Head(t(s)); for (b in l) Mini(vm, b) { Progress(b) } } }
        finished(vm).let { l -> if (l.isNotEmpty()) White { Head(t("Finished this year")); for (b in l) Mini(vm, b) { if (b.rating > 0) Txt(stars(b.rating), size = 15.sp, color = Look.skin.star); Small(day(b.finished)) } } }
        if (ss.isNotEmpty()) White { Head(t("Diary"))
            for (s in ss.take(20)) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt(vm.books.firstOrNull { it.id == s.str("book_id") }?.title.orEmpty(), size = 16.sp, weight = FontWeight.SemiBold, max = 1)
                    val to = s.int("to_page"); Small(listOfNotNull(day(s.str("read_on")), to?.let { t("Page {a}").replace("{a}", (s.int("from_page")?.let { f -> num(f) + "–" } ?: "") + num(it)) }, s.int("minutes")?.let { num(it) + " " + t("minutes") }).joinToString(" · ")) }
                RoundBtn("close", t("Delete"), Color.Transparent, Soft) { gone = s }
            } }
    }
    if (logging) LogSheet(vm, null) { logging = false }
    gone?.let { s -> Ask(t("Delete?"), day(s.str("read_on")), t("Delete"), { gone = null }) { vm.unlog(s) } }
}

/* ---------- Inside a book ---------- */
private val KINDS3 = listOf("note" to "Note", "quote" to "Quote", "review" to "Review")

@Composable
private fun NoteCard(vm: LibraryVm, n: JSONObject, book: Book?) { var gone by remember { mutableStateOf(false) }
    White {
        if (book != null) Txt(book.title, Modifier.clickable { vm.open(book.id) }, 15.sp, FontWeight.Bold, Red, 1)
        Txt(n.str("body").orEmpty(), size = if (n.str("kind") == "quote") 19.sp else 17.sp, weight = if (n.str("kind") == "quote") FontWeight.SemiBold else FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Small(listOfNotNull(t(KINDS3.firstOrNull { it.first == n.str("kind") }?.second ?: "Note"), n.int("page")?.let { t("Page {a}").replace("{a}", num(it)) }).joinToString(" · "), Modifier.weight(1f))
            val on = n.optBoolean("is_public"); Chip(t(if (on) "Public" else "Private"), on) { vm.share(n, !on) }; RoundBtn("close", t("Delete"), Color.Transparent, Soft) { gone = true }
        }
    }
    if (gone) Ask(t("Delete?"), n.str("body").orEmpty().take(120), t("Delete"), { gone = false }) { vm.dropNote(n) }
}

@Composable
fun LoanLine(l: JSONObject, title: String?) = Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { if (title != null) Txt(title, size = 16.sp, weight = FontWeight.SemiBold, max = 1); val back = l.str("returned_on"); val due = l.str("due_on")
    Small((l.str("borrower") ?: t("Someone")) + " · " + listOfNotNull(l.str("lent_on"), back).joinToString(" – ") { day(it) }); if (due != null && back != null && back > due) Small(t("Returned late"), color = Warn) }

@Composable
fun BookExtras(vm: LibraryVm, b: Book) {
    val x = vm.x ?: return; var logging by remember { mutableStateOf(false) }; var writing by remember { mutableStateOf(false) }
    Panel {
        Head(t("My reading")); Chips { for (s in STATUSES) Chip(t(s), b.status == s) { if (b.status != s) vm.setStatus(b, s) } }; Progress(b)
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (n in 1..5) Box(Modifier.size(42.dp, 48.dp).clip(CircleShape).clickable(role = Role.Button) { vm.rate(b, n) }.semantics { contentDescription = t("Rating") + " " + num(n) }, Alignment.Center) { Txt(if (n <= b.rating) "★" else "☆", size = 27.sp, color = if (n <= b.rating) Look.skin.star else Soft) }
        }
        listOfNotNull(b.started?.let { t("Started ") + day(it) }, b.finished?.let { t("Finished ") + day(it) }).let { if (it.isNotEmpty()) Small(it.joinToString(", ")) }
        Btn(t("Log reading"), back = Paper) { logging = true }
    }
    if (logging) LogSheet(vm, b) { logging = false }
    if (!vm.owner) return
    Head(t("Notes and reviews")); for (n in x.notes.filter { it.str("book_id") == b.id }) NoteCard(vm, n, null)
    if (!writing) Btn(t("Write a note"), Modifier.fillMaxWidth()) { writing = true }
    else Panel { var body by remember { mutableStateOf("") }; var kind by remember { mutableStateOf("note") }; var page by remember { mutableStateOf("") }
        Chips { for ((k, l) in KINDS3) Chip(t(l), kind == k) { kind = k } }; Field(t("Write a note, a favourite line or a review"), body, lines = 3) { body = it }; Field(t("Page"), page, type = KeyboardType.Number) { page = it.filter { c -> c.isDigit() }.take(5) }
        Btn(t("Save"), Modifier.fillMaxWidth(), main = true, enabled = body.isNotBlank() && !vm.busy) { vm.addNote(b, kind, body, page.toIntOrNull()) { writing = false } } }
    Panel { Toggle(t("Show on the public site"), b.isPublic, enabled = !vm.busy) { vm.publish(b, it) }; Toggle(t("Featured"), b.featured, enabled = !vm.busy) { vm.feature(b, it) } }
    val old = x.loans.filter { it.str("book_id") == b.id && it.str("returned_on") != null }; if (old.isNotEmpty()) Panel { Head(t("Loan history")); for (l in old) LoanLine(l, null) }
}

@Composable
fun NotesPage(vm: LibraryVm) {
    var q by remember { mutableStateOf("") }; val all = vm.x?.notes.orEmpty(); fun book(n: JSONObject) = vm.books.firstOrNull { it.id == n.str("book_id") }
    Small(t("Private unless you tick Public.")); Field("", q, hint = t("Search your notes")) { q = it }
    val l = all.filter { q.isBlank() || plain(q) in plain(it.str("body") + " " + book(it)?.title) }
    if (l.isEmpty()) Txt(t(if (all.isEmpty()) "Open a book to write your first note." else "Nothing found."), color = Soft); for (n in l) key(n.str("id")) { NoteCard(vm, n, book(n)) }
}

/* ---------- Authors, categories, shelves ---------- */
private fun tally(vm: LibraryVm, f: (Book) -> String?) = vm.books.groupingBy(f).eachCount().toList().sortedWith(compareByDescending<Pair<String?, Int>> { it.second }.thenBy { plain(it.first) })

@Composable
private fun RenameSheet(vm: LibraryVm, field: String, old: String, onClose: () -> Unit) { val info = vm.x?.authors?.firstOrNull { it.str("name") == old }
    var name by remember { mutableStateOf(old) }; var country by remember { mutableStateOf(info?.str("country").orEmpty()) }; var bio by remember { mutableStateOf(info?.str("bio").orEmpty()) }; val author = field == "author"
    Sheet(t(if (author) "Edit author" else "Rename"), onClose) { Field(t(if (author) "Name" else "New name"), name) { name = it }; if (author) { Field(t("Country"), country) { country = it }; Field(t("About the author"), bio, lines = 4) { bio = it } }
        Btn(t("Save"), Modifier.fillMaxWidth(), main = true, enabled = name.isNotBlank() && !vm.busy) { vm.rename(field, old, name, country, bio, onClose) } }
}

@Composable
fun AuthorsPage(vm: LibraryVm) { var edit by remember { mutableStateOf<String?>(null) }
    Small(t("Rename an author here and every book follows. Give two the same name to join them."))
    for ((name, n) in tally(vm) { it.author }) if (name != null) White { val a = vm.x?.authors?.firstOrNull { it.str("name") == name }
        Txt(name, size = 18.sp, weight = FontWeight.Bold); Small(listOfNotNull(num(n) + t(" books", n), a?.str("country")).joinToString(", ")); a?.str("bio")?.let { Small(it, max = 3) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn(t("See books")) { vm.search(name) }; if (vm.owner) Btn(t("Edit"), Modifier.semantics { contentDescription = t("Edit") + " " + name }) { edit = name } } }
    edit?.let { RenameSheet(vm, "author", it) { edit = null } }
}

@Composable
private fun Names(vm: LibraryVm, title: String, field: String, none: String, f: (Book) -> String?) { var edit by remember { mutableStateOf<String?>(null) }
    White { Head(t(title)); for ((v, n) in tally(vm, f)) Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt(v ?: t(none), size = 16.sp, weight = FontWeight.SemiBold); Small(num(n) + t(" books", n)) }; if (v != null) Btn(t("Rename"), Modifier.semantics { contentDescription = t("Rename") + " " + v }, back = if (Look.skin.dark) Deep else Sand) { edit = v } } }
    edit?.let { RenameSheet(vm, field, it) { edit = null } }
}
@Composable fun CatsPage(vm: LibraryVm) { Small(t("Rename one here and every book follows. Give two the same name to join them.")); Names(vm, "Categories", "category", "No category") { it.category }; Names(vm, "Publishers", "publisher", "No publisher") { it.publisher } }
@Composable
fun ShelvesPage(vm: LibraryVm) {
    Small(t("Every serial number is one physical copy.")); Names(vm, "Shelves", "shelf_location", "No shelf set") { it.shelf }
    val twins = vm.books.groupBy { it.key }.values.filter { it.size > 1 }
    White { Head(t("Titles with more than one copy")); if (twins.isEmpty()) Small(t("Every title has one copy.")); for (l in twins) { Txt(l[0].title, size = 16.sp, weight = FontWeight.SemiBold); Chips { for (b in l) Chip(b.code ?: "…", false) { vm.open(b.id) } } } }
    val bad = vm.books.filter { it.condition != null && it.condition != "Good" }
    White { Head(t("Needs care")); if (bad.isEmpty()) Small(t("No copy is marked worn, damaged or lost.")); for (b in bad) Mini(vm, b) { Small(t(b.condition!!), color = Warn) } }
}

/* ---------- Reports ---------- */
@Composable
fun ReportsPage(vm: LibraryVm) {
    val all = vm.books; fun count(none: String? = null, f: (Book) -> String?) = tally(vm, f).mapNotNull { (k, n) -> (k ?: none?.let { t(it) })?.let { it to n } }
    for (row in STATUSES.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (s in row) Kpi(all.count { it.status == s }, s, Modifier.weight(1f)) { vm.search(""); vm.status = s } }
    val months = List(12) { LocalDate.now().withDayOfMonth(1).minusMonths(11L - it) }
    Columns("Books added by month", months.map { m -> month(m).take(4) to all.count { it.created.startsWith(m.toString().take(7)) } })
    vm.x?.sessions?.let { ss -> if (ss.isNotEmpty()) Columns("Pages read by month", months.map { m -> month(m).take(4) to ss.filter { it.str("read_on")?.startsWith(m.toString().take(7)) == true }.sumOf { it.pagesRead() } }) }
    Bars("By category", count("No category") { it.category }.take(10)); Bars("Most books by", count { it.author }.take(10)); Bars("By shelf", count("No shelf set") { it.shelf })
    Bars("Borrowed most often", vm.x?.loans.orEmpty().mapNotNull { it.str("borrower") }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(8))
    val spent = all.sumOf { it.price ?: 0.0 }; if (spent > 0) White { Head(t("Spent on books")); Txt(num(spent) + t(" BDT"), size = 28.sp, weight = FontWeight.Bold, color = Violet); Small(t("From {n} books with a price.").replace("{n}", num(all.count { it.price != null }))) }
}

/* ---------- Settings ---------- */
@Composable
fun SettingsPage(vm: LibraryVm) {
    val s = vm.x?.settings ?: run { Small(t("You need internet for this.")); return }; var sure by remember { mutableStateOf(false) }; var back by remember { mutableStateOf<JSONObject?>(null) }
    @Composable fun Flag(k: String, label: String, text: String) = Toggle(t(label), s.optBoolean(k), t(text), !vm.busy) { vm.settings(k to it) }
    White { Head(t("Public site")); Flag("is_open", "Open the public site", "Anyone with the address can see the books you make public. Prices, shelves, private notes and borrowers are never shown.")
        Txt(t("On the Reading Journey page"), weight = FontWeight.Bold); Flag("show_reading", "Reading now", "Public books you are reading."); Flag("show_finished", "Finished books and ratings", "Public books you have read."); Flag("show_goal", "Goal for the year", "Your target and how many you have finished."); Flag("show_notes", "Shared notes and reviews", "Only notes you ticked Public, on public books.") }
    White { Head(t("About")); val f = remember { mutableStateMapOf<String, String>().apply { for (k in listOf("site_title", "tagline", "about", "contact")) put(k, s.str(k).orEmpty()) } }
        for ((k, l) in listOf("site_title" to "Library name", "tagline" to "Short line under the name", "about" to "About my library", "contact" to "Contact (optional)")) Field(t(l), f[k].orEmpty(), lines = if (k == "about") 4 else 1) { f[k] = it }
        Btn(t("Save"), Modifier.fillMaxWidth(), main = true, enabled = !vm.busy) { vm.settings(*f.map { (k, v) -> k to v.trim().ifEmpty { null } }.toTypedArray()) } }
    White { val books = vm.books.filter { !it.waiting }.sortedBy { it.serial ?: Long.MAX_VALUE }; val n = books.count { it.isPublic }; var open by remember { mutableStateOf(false) }
        Head(t("Which books are public?")); Small(t("{a} of {b} are public").replace("{a}", num(n)).replace("{b}", num(books.size)))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn(t("Make all public"), Modifier.weight(1f), enabled = !vm.busy, back = Deep) { sure = true }; Btn(t("Make all private"), Modifier.weight(1f), enabled = !vm.busy, back = Deep) { vm.publishAll(false) } }
        if (!open) Btn(t("Choose one by one"), Modifier.fillMaxWidth(), back = Deep) { open = true } else for (b in books) Toggle(b.title, b.isPublic, listOfNotNull(b.author, b.code).joinToString(" · "), !vm.busy, t("Public") + ": " + b.title) { vm.publish(b, it) } }
    White { Head(t("Backup")); Small(t("A copy is saved by itself every day, and the last 14 are kept. Bring back restores deleted books; books that still exist stay as they are."))
        val l = vm.backups; if (l == null) Small(t("Loading…")) else if (l.isEmpty()) Small(t("No backup yet.")) else for (b in l) Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt(moment(b.str("taken_at")), size = 16.sp, weight = FontWeight.SemiBold); Small(num(b.optInt("books")) + t(" books", b.optInt("books"))) }; Btn(t("Bring back"), back = if (Look.skin.dark) Deep else Sand, enabled = !vm.busy) { back = b } }
        Btn(t("Back up now"), Modifier.fillMaxWidth(), main = true, enabled = !vm.busy) { vm.backupNow() } }
    if (sure) Ask(t("Make all public"), t("Show every book to anyone?"), t("Make all public"), { sure = false }) { vm.publishAll(true) }
    back?.let { b -> Ask(t("Bring back deleted books?"), moment(b.str("taken_at")), t("Bring back"), { back = null }) { vm.restore(b.getLong("id")) } }
}

/* ---------- Appearance ---------- */
@Composable
fun LookPage(vm: LibraryVm) {
    Head(t("Light or dark")); Chips { for ((k, l) in listOf("auto" to "Same as device", "light" to "Light", "dark" to "Dark")) Chip(t(l), vm.mode == k) { vm.show("mode", k) } }
    Head(t("Colour")); val dark = Look.skin.dark
    for (row in COLOURS.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (k in row) { val c = remember(k, dark) { skin(k, dark) }; val on = vm.colour == k
        Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Sand).border(3.dp, if (on) Violet else Color.Transparent, RoundedCornerShape(20.dp)).clickable(role = Role.Button) { vm.show("colour", k) }.padding(9.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(12.dp)).background(c.paper).padding(8.dp), Arrangement.spacedBy(5.dp), Alignment.Bottom) { for ((x, h) in listOf(c.deep to .6f, c.redFill to 1f, c.violetFill to .8f)) Box(Modifier.weight(1f).fillMaxHeight(h).clip(RoundedCornerShape(5.dp)).background(x)) }
            Txt(t(k.replaceFirstChar { it.uppercase() }), size = 15.sp, weight = FontWeight.SemiBold) } } }
    Small(t("Saved on this device only. Everyone can choose their own."))
}
