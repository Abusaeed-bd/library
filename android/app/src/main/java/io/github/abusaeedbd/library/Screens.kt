package io.github.abusaeedbd.library

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay

internal val EDGE = 18.dp

@Composable
fun App(vm: LibraryVm) {
    val dark = vm.mode == "dark" || vm.mode == "auto" && androidx.compose.foundation.isSystemInDarkTheme()
    val skin = remember(vm.colour, dark) { skin(vm.colour, dark) }; if (Look.skin !== skin) Look.skin = skin
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect { (view.context as? android.app.Activity)?.window?.let { w -> androidx.core.view.WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } } }
    AppTheme { Root(vm) }
}

@Composable
private fun Root(vm: LibraryVm) {
    Surface(Modifier.fillMaxSize(), color = Paper) {
        Box {
            when (vm.phase) {
                "loading" -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Red) }
                "login" -> Login(vm)
                "nomember" -> Stop(t("You are not a member yet"), vm.me?.email.orEmpty() + t(" is logged in. Ask the library owner to add you."), t("Check again"), vm)
                "error" -> Stop(t("The library could not be opened"), t("You need internet for this."), t("Try again"), vm)
                else -> Main(vm)
            }
            vm.note?.let { n ->
                LaunchedEffect(n) { delay(3800); if (vm.note == n) vm.note = null }
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 92.dp).clip(RoundedCornerShape(26.dp)).background(Tip).testTag("note").clickable { vm.note = null }.padding(horizontal = 22.dp, vertical = 12.dp)) { Txt(n, size = 16.sp, weight = FontWeight.SemiBold, color = OnTip) }
            }
        }
    }
}

@Composable
private fun Stop(title: String, text: String, button: String, vm: LibraryVm) = Column(Modifier.fillMaxSize().padding(30.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Stack(200.dp); Head(title); Txt(text, color = Soft, align = TextAlign.Center)
    Btn(button, main = true, enabled = !vm.busy) { vm.refresh(true) }; Btn(t("Log out")) { vm.logout() }; Btn(if (Lang.code == "bn") "English" else "বাংলা") { vm.language() }
}

@Composable
private fun Login(vm: LibraryVm) {
    var email by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }
    val keys = LocalSoftwareKeyboardController.current
    fun go() { if (email.isBlank() || pass.isEmpty()) return; error = ""; keys?.hide(); vm.login(email, pass) { error = it } }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(14.dp)) {
        Btn(if (Lang.code == "bn") "English" else "বাংলা", Modifier.align(Alignment.End)) { vm.language() }
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Stack(230.dp) }
        Title(t("My Library")); Txt(t("For family only. Log in once and this device will remember you."), color = Soft)
        Field(t("Email"), email, type = KeyboardType.Email) { email = it }
        Field(t("Password"), pass, type = KeyboardType.Password, secret = true, action = ImeAction.Done, onDone = { go() }) { pass = it }
        if (error.isNotEmpty()) Txt(error, color = Warn)
        Btn(t("Log in"), Modifier.fillMaxWidth(), main = true, enabled = !vm.busy) { go() }
    }
}

/* ---------- Frame ---------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Main(vm: LibraryVm) {
    BackHandler(vm.form || vm.openId != null || vm.page != null || vm.tab != vm.first) { vm.back() }
    val scan = rememberScanner(vm, false) { vm.follow(it) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (vm.offline || vm.waiting.isNotEmpty()) vm.refresh(true) }
    val open = vm.books.firstOrNull { it.id == vm.openId }
    if (vm.form) { FormScreen(vm); return }
    if (open != null) { BookScreen(vm, open); return }
    val page = vm.page
    if (page != null) {
        val title = when (page) { "check" -> "Check a shelf"; "own" -> "Do I own this?"; "stats" -> "Reports"; "labels" -> "QR labels"; "authors" -> "Authors"; "cats" -> "Categories and publishers"; "shelves" -> "Copies and shelves"; "notes" -> "Notes and reviews"; "settings" -> "Settings and backup"; "look" -> "Appearance"; else -> "Users" }
        if (page == "labels") { Column(Modifier.fillMaxSize().background(Paper)) { PageBar(t(title), vm); Labels(vm) }; return }
        key(page) { Page(t(title), vm) { when (page) { "check" -> CheckPage(vm); "own" -> OwnPage(vm); "stats" -> ReportsPage(vm); "authors" -> AuthorsPage(vm); "cats" -> CatsPage(vm); "shelves" -> ShelvesPage(vm); "notes" -> NotesPage(vm); "settings" -> SettingsPage(vm); "look" -> LookPage(vm); else -> FamilyPage(vm) } } }
        return
    }
    Scaffold(containerColor = Paper, topBar = {
        Row(Modifier.fillMaxWidth().background(Sand).statusBarsPadding().padding(EDGE, 8.dp, 12.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Txt(t("My Library"), Modifier.weight(1f), 22.sp, FontWeight.Bold)
            if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), Red, 2.dp)
            RoundBtn("scan", t("Scan QR"), Paper) { scan() }
            if (vm.owner) RoundBtn("add", t("Add book"), RedFill, Color.White) { vm.add() }
        }
    }, bottomBar = {
        Row(Modifier.fillMaxWidth().background(Sand).navigationBarsPadding().padding(6.dp, 7.dp)) {
            for ((k, label) in if (vm.owner) listOf("home" to "Overview", "books" to "Books", "reading" to "Reading|2", "loans" to "Loans", "more" to "More") else listOf("books" to "Books", "reading" to "Reading|2", "more" to "More")) {
                val on = vm.tab == k
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Tab) { vm.go(k) }.testTag("tab_$k").padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(CircleShape).background(if (on) VioletFill else Color.Transparent).padding(16.dp, 5.dp)) { Ic(k, if (on) Color.White else Soft) }
                    Txt(t(label), size = 14.sp, weight = FontWeight.SemiBold, color = if (on) Ink else Soft, max = 1)
                }
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad)) {
            if (vm.offline) Txt(t("No internet. Showing the list saved on this phone."), Modifier.fillMaxWidth().background(Deep).padding(EDGE, 8.dp), 15.sp)
            PullToRefreshBox(false, { vm.refresh() }, Modifier.weight(1f)) {
                when (vm.tab) { "home" -> HomePage(vm); "reading" -> ReadingPage(vm); "loans" -> Loans(vm); "more" -> More(vm); else -> Books(vm) }
            }
        }
    }
}

@Composable
private fun PageBar(title: String, vm: LibraryVm) = Row(Modifier.fillMaxWidth().background(Sand).statusBarsPadding().padding(8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    RoundBtn("back", t("Back")) { vm.back() }; Txt(title, Modifier.weight(1f), 20.sp, FontWeight.Bold, max = 1)
    if (vm.busy) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(22.dp), Red, 2.dp)
}

@Composable
private fun Page(title: String, vm: LibraryVm, body: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().background(Paper)) {
    PageBar(title, vm)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(EDGE), Arrangement.spacedBy(16.dp), content = body)
}

/** Opens the full-screen scanner, asking for the camera first. */
@Composable
private fun rememberScanner(vm: LibraryVm, isbn: Boolean, onText: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let(onText) }
    val prompt = t(if (isbn) "ISBN or barcode" else "Scan the label on a book")
    return { launcher.launch(ScanOptions().setDesiredBarcodeFormats(if (isbn) ScanOptions.EAN_13 else ScanOptions.QR_CODE).setPrompt(prompt).setBeepEnabled(false).setOrientationLocked(false)) }
}

/* ---------- Books ---------- */
@Composable
private fun Pick(label: String, now: String, all: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(t(label) + ": " + t(all.first { it.first == now }.second), false) { open = true }
        DropdownMenu(open, { open = false }, containerColor = Card) { for ((k, name) in all) DropdownMenuItem({ Txt(t(name), weight = if (k == now) FontWeight.Bold else FontWeight.Medium) }, { onPick(k); open = false }) }
    }
}

@Composable
private fun Books(vm: LibraryVm) {
    val all = vm.books; val q = plain(vm.query)
    val cats = remember(all) { all.mapNotNull { it.category }.distinct().sorted() }
    val list = remember(all, q, vm.category, vm.status, vm.sort) {
        val serial = compareBy<Book>({ it.waiting }, { it.serial ?: Long.MAX_VALUE })
        all.filter { b -> (vm.category == null || b.category == vm.category) && (vm.status == null || (if (vm.status == "out") b.out else b.status == vm.status)) && (q.isEmpty() || q in b.search) }
            .sortedWith(when (vm.sort) { "title" -> compareBy<Book> { plain(it.title) }; "author" -> compareBy<Book>({ it.author == null }, { plain(it.author) }).then(serial); "new" -> serial.reversed(); else -> serial })
    }
    val groups = remember(list, vm.group) { list.groupBy { when (vm.group) { "author" -> it.author; "category" -> it.category; else -> it.shelf } }.toSortedMap(shelfOrder).toList() }
    val none = t(when (vm.group) { "author" -> "No author"; "category" -> "No category"; else -> "No shelf set" })
    val cols = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / 125).coerceAtLeast(3)
    LazyColumn(Modifier.fillMaxSize().testTag("books"), contentPadding = PaddingValues(top = 14.dp, bottom = 30.dp)) {
        item {
            Column(Modifier.padding(horizontal = EDGE), Arrangement.spacedBy(12.dp)) {
                Field("", vm.query, hint = t("Search by title, author, shelf or number"), action = ImeAction.Search) { vm.query = it }
            }
        }
        if (cats.isNotEmpty()) item {
            LazyRow(contentPadding = PaddingValues(EDGE - 6.dp, 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(listOf<String?>(null) + cats) { i, c ->
                    Column(Modifier.width(88.dp).clip(RoundedCornerShape(18.dp)).background(if (vm.category == c) Sand else Color.Transparent).clickable(role = Role.Button) { vm.category = c }.padding(4.dp, 10.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                        KindBook(c, i, 40.dp); Txt(c ?: t("All"), size = 14.sp, weight = if (vm.category == c) FontWeight.Bold else FontWeight.Medium, color = if (vm.category == c) Ink else Soft, max = 2, align = TextAlign.Center)
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(EDGE, 6.dp), Arrangement.spacedBy(10.dp)) {
                Title(num(list.size) + t(" books", list.size), Modifier.testTag("count"))
                Row(Modifier.fillMaxWidth().clip(CircleShape).background(Sand).padding(4.dp)) { for ((k, name) in listOf("shelf" to "Shelf", "grid" to "Covers", "list" to "List")) Box(Modifier.weight(1f).clip(CircleShape).background(if (vm.view == k) Look.skin.let { if (it.dark) it.track else it.card } else Color.Transparent).clickable(role = Role.Tab) { vm.show("view", k) }.heightIn(min = 42.dp), Alignment.Center) { Txt(t(name), size = 16.sp, weight = FontWeight.SemiBold) } }
                Chips {
                    Pick("Sort", vm.sort, listOf("code" to "Number", "title" to "Title", "author" to "Author", "new" to "Newest")) { vm.show("sort", it) }
                    if (vm.view != "grid") Pick("Group", vm.group, listOf("shelf" to "Shelf", "author" to "Author", "category" to "Category")) { vm.show("group", it) }
                }
                Chips { for (s in listOf(null) + STATUSES.filter { k -> k in listOf("Unread", "Reading", "Read") || all.any { it.status == k } } + "out") Chip(if (s == null) t("Any status") else if (s == "out") t("On loan") else t(s), vm.status == s) { vm.status = s } }
            }
        }
        if (all.isEmpty()) item { Empty(t("The shelves are empty"), t("Type the title and author as on the cover."), if (vm.owner) t("Add book") else null) { vm.add() } }
        else if (list.isEmpty()) item { Empty(t("No matching books"), t("Try another spelling, or clear the filters."), t("Show all books")) { vm.query = ""; vm.category = null; vm.status = null } }
        else if (vm.view == "grid") items(list.chunked(cols)) { row ->
            Row(Modifier.padding(EDGE, 9.dp), Arrangement.spacedBy(14.dp)) { for (b in row) BoxWithConstraints(Modifier.weight(1f)) { Volume(b, maxWidth) { vm.open(b.id) } }; repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } }
        }
        else for ((name, books) in groups) {
            item { Row(Modifier.padding(EDGE, 10.dp, EDGE, 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Head(name ?: none, Modifier.weight(1f, false)); Small(num(books.size)) } }
            if (vm.view == "list") items(books, { it.id }) { b -> Line(b) { vm.open(b.id) } }
            else item { Bookcase { LazyRow(contentPadding = PaddingValues(EDGE, 0.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { items(books, { it.id }) { b -> Standing(b) { vm.open(b.id) } } } } }
        }
        if (all.isNotEmpty() && !vm.owner) item { Banner(vm) }
    }
}

/** A shelf: a soft wall, books standing on it, and a wooden board below. */
@Composable
internal fun Bookcase(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).background(Look.skin.wall)) {
    Box(Modifier.padding(top = 14.dp)) { content() }
    Box(Modifier.fillMaxWidth().height(5.dp).background(Look.skin.edge)); Box(Modifier.fillMaxWidth().height(9.dp).background(Look.skin.wood))
}

@Composable
private fun Standing(b: Book, onClick: () -> Unit) = Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = listOfNotNull(b.title, b.author).joinToString(", ") }) {
    Cover(b, 104.dp, Modifier.alpha(if (b.out || b.waiting) .5f else 1f)); if (b.out || b.waiting) Away(b)
}

@Composable
private fun Away(b: Book) = Txt(t(if (b.waiting) "Waiting to upload" else "On loan"), Modifier.padding(7.dp).clip(CircleShape).background(if (b.late) Color(0xFFB3261E) else Color(0xFF4D3B36)).padding(10.dp, 2.dp), 13.sp, FontWeight.SemiBold, Color.White, 1)

@Composable
internal fun Volume(b: Book, w: androidx.compose.ui.unit.Dp, onClick: () -> Unit) = Column(Modifier.width(w).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)) {
    Box { Cover(b, w, Modifier.alpha(if (b.out || b.waiting) .5f else 1f)); if (b.out || b.waiting) Away(b) }
    Spacer(Modifier.height(6.dp)); Txt(b.title, size = 15.sp, weight = FontWeight.Bold, max = 2); if (b.author != null) Txt(b.author, size = 14.sp, color = Red, max = 2)
}

@Composable
internal fun Line(b: Book, end: @Composable () -> Unit = { Column(horizontalAlignment = Alignment.End) { Small(if (b.waiting) t("Waiting to upload") else if (b.out) t("On loan") else b.shelf.orEmpty(), color = if (b.out) Warn else Ink); Small(b.code.orEmpty()) } }, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(EDGE, 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Cover(b, 44.dp); Column(Modifier.weight(1f)) { Txt(b.title, weight = FontWeight.SemiBold, max = 2); Small(listOfNotNull(b.author, b.category).joinToString(" · "), max = 1) }; end()
    }

@Composable
private fun Banner(vm: LibraryVm) {
    val all = vm.books; val read = all.count { it.status == "Read" }
    Panel(Modifier.padding(EDGE, 10.dp)) {
        Row(Modifier, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Stack(96.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(9.dp)) {
                Head(t("{a} of {b} read").replace("{a}", num(read)).replace("{b}", num(all.size)))
                Box(Modifier.fillMaxWidth().height(11.dp).clip(CircleShape).background(Track)) { Box(Modifier.fillMaxWidth(if (all.isEmpty()) 0f else read / all.size.toFloat()).fillMaxHeight().clip(CircleShape).background(Green)) }
            }
        }
        Btn(t("Pick a book for me"), Modifier.fillMaxWidth(), main = true) { val u = all.filter { it.status != "Read" && !it.out }; if (u.isEmpty()) vm.say(t("You have read every book. Time for a new one!")) else vm.open(u.random().id) }
    }
}

@Composable
internal fun Empty(title: String, text: String, button: String?, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().padding(26.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    Stack(190.dp); Head(title); Txt(text, color = Soft, align = TextAlign.Center); if (button != null) Btn(button, main = true, onClick = onClick)
}

/* ---------- One book ---------- */
@Composable
private fun BookScreen(vm: LibraryVm, b: Book) {
    var lending by remember(b.id, b.out) { mutableStateOf(false) }; var asking by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Page(b.title, vm) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Cover(b, 124.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                Head(b.title); if (b.author != null) Txt(b.author, color = Red)
                Spacer(Modifier.height(6.dp))
                Small(t("Location")); Txt(if (b.out) t("On loan|2") else b.shelf ?: t("No shelf set"), weight = FontWeight.SemiBold)
                Small(t("Number")); Txt(b.code ?: t("Waiting to upload"), weight = FontWeight.SemiBold)
            }
        }
        if (vm.owner && !b.waiting) {
            if (b.out) Panel {
                Txt((b.borrower ?: t("Someone")) + t(" has this book"), weight = FontWeight.Bold)
                val when_ = listOfNotNull(b.lentOn?.let { since(it) }, b.due?.let { t("due ") + day(it) }).joinToString(", ")
                if (when_.isNotEmpty()) Small(when_, color = if (b.late) Warn else Soft)
                Btn(t("Returned"), main = true, enabled = !vm.busy) { vm.returned(b) }
            } else if (!lending) Btn(t("Lend"), Modifier.fillMaxWidth()) { lending = true }
            else Panel {
                var who by remember { mutableStateOf("") }; var on by remember { mutableStateOf(today()) }; var due by remember { mutableStateOf<String?>(null) }
                Head(t("Lend")); Field(t("Lent to"), who) { who = it }
                DateField(t("Lent on"), on) { on = it ?: today() }; DateField(t("Due back (optional)"), due) { due = it }
                Small(t("You get a reminder on this phone the day before a book is due."))
                Btn(t("Save loan"), Modifier.fillMaxWidth(), main = true, enabled = who.isNotBlank() && !vm.busy) {
                    val d = due
                    if (d != null && d < on) vm.say(t("The due date can’t be before the loan date."))
                    else { if (d != null && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notify.launch(Manifest.permission.POST_NOTIFICATIONS); vm.lend(b, who, on, d) }
                }
            }
        }
        if (b.about != null) Txt(b.about)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((k, v) in listOf("Category" to b.category, "Publisher" to b.publisher, "Year" to b.year?.let(::digits), "Language" to b.language?.let { t(it) }, "Pages" to b.pages?.let { num(it) }, "Condition" to b.condition?.let { t(it) }, "ISBN" to b.isbn,
                "Bought" to b.bought?.let { day(it) }, "Price" to b.price?.let { num(it) + t(" BDT") }, "Notes" to b.notes)) if (v != null) Row { Txt(t(k), Modifier.width(120.dp), color = Soft); Txt(v, Modifier.weight(1f), weight = FontWeight.SemiBold) }
        }
        if (!b.waiting && vm.x != null) BookExtras(vm, b)
        if (!b.waiting) Panel { Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.clip(RoundedCornerShape(12.dp))) { QrImage(b.link, 118.dp) }; Small(t("Scan with a phone camera to open this book. You need to be logged in."), Modifier.weight(1f), Ink) } }
        if (vm.owner) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!b.waiting) Btn(t("Edit"), Modifier.weight(1f), main = true) { vm.edit(b) }
            Btn(t(if (b.waiting) "Remove from the waiting list" else "Delete"), Modifier.weight(1f), danger = true) { asking = true }
        }
    }
    if (asking) Ask(t("Delete this book?"), "\"${b.title}\"\n" + t("This can’t be undone."), t("Delete"), { asking = false }) { vm.remove(b) }
}

/* ---------- Add and edit ---------- */
@Composable
private fun FormScreen(vm: LibraryVm) {
    val d = vm.draft; val new = d["_id"] == null; val ctx = LocalContext.current
    var finding by remember { mutableStateOf(false) }; var more by remember { mutableStateOf(!new) }; var words by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { vm.clearFinder() } }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) vm.photo(null) }
    fun shoot() = take.launch(FileProvider.getUriForFile(ctx, "io.github.abusaeedbd.library.files", vm.cameraFile))
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) shoot() else vm.say(t("Camera permission is needed for this.")) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::photo) }
    val scan = rememberScanner(vm, true) { vm.lookup(it) }
    @Composable fun Line(k: String, label: String, type: KeyboardType = KeyboardType.Text, lines: Int = 1) = Field(t(label), d[k].orEmpty(), Modifier.fillMaxWidth(), type, lines) { vm.put(k, it) }
    @Composable fun Pick(k: String, label: String, extra: List<String> = emptyList()) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Line(k, label)
        val column = remember(vm.books) { vm.books.mapNotNull { it.j.str(k) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
        val typed = plain(d[k]); val some = (column + extra).distinct().filter { typed.isEmpty() || (typed in plain(it) && plain(it) != typed) }.take(12)
        if (some.isNotEmpty()) Chips { for (s in some) Chip(s, false) { vm.put(k, s) } }
    }
    Page(t(if (new) "Add book" else "Edit"), vm) {
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(d["title"].orEmpty().ifBlank { t("Title") }, d["author"]?.ifBlank { null }, d["category"], d["_code"]?.filter { it.isDigit() }?.toLongOrNull(), d["_photo"] ?: d["_cover"], 104.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                    Btn(t("Take photo"), Modifier.fillMaxWidth(), main = true) { if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) shoot() else allow.launch(Manifest.permission.CAMERA) }
                    Btn(t("From gallery"), Modifier.fillMaxWidth(), back = Paper) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    Btn(t("Find real cover"), Modifier.fillMaxWidth(), back = Paper) { finding = !finding; vm.clearFinder(); if (finding && words.isBlank()) words = listOfNotNull(d["title"], d["author"]).joinToString(" ").trim() }
                    if (d["_photo"] != null || d["_cover"] != null) Btn(t("Remove photo"), Modifier.fillMaxWidth(), danger = true, back = Paper) { vm.clearCover() }
                }
            }
            if (finding) {
                Small(t("Write a Bangla name in English letters, such as Aranyak."))
                Field("", words, hint = "Aranyak Bibhutibhushan", action = ImeAction.Search, onDone = { vm.searchCovers(words) }) { words = it }
                Btn(t("Find"), back = Paper, enabled = !vm.busy) { vm.searchCovers(words) }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(vm.covers) { (id, name) -> Column(Modifier.width(92.dp).clip(RoundedCornerShape(12.dp)).background(Paper).clickable(role = Role.Button) { vm.pickCover(id); finding = false }.padding(6.dp)) {
                        AsyncImage("https://covers.openlibrary.org/b/id/$id-M.jpg", name, Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(7.dp)).background(Deep), contentScale = ContentScale.Crop); Txt(name, size = 13.sp, max = 2) } }
                }
            }
            if (vm.lookupNote.isNotEmpty()) Small(vm.lookupNote, color = Ink)
        }
        if (new) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Field(t("ISBN or barcode"), d["isbn"].orEmpty(), Modifier.weight(1f), KeyboardType.Number, action = ImeAction.Search, onDone = { vm.lookup(d["isbn"].orEmpty()) }) { vm.put("isbn", it) }
            RoundBtn("scan", t("Scan barcode")) { scan() }; RoundBtn("find", t("Find")) { vm.lookup(d["isbn"].orEmpty()) }
        }
        Line("title", "Title"); Pick("author", "Author"); Pick("category", "Category", STARTER_CATEGORIES); Pick("shelf_location", "Shelf")
        Txt(t("Reading status"), size = 15.sp, weight = FontWeight.SemiBold)
        Chips { for (s in STATUSES) Chip(t(s), (d["reading_status"] ?: "Unread") == s) { vm.put("reading_status", s) } }
        if (!more) Btn(t("More details"), Modifier.fillMaxWidth()) { more = true }
        else {
            if (!new) Line("isbn", "ISBN", KeyboardType.Number)
            Pick("publisher", "Publisher"); Line("publication_year", "Year", KeyboardType.Number); Pick("language", "Language", listOf("Bangla", "English"))
            DateField(t("Date bought"), d["purchase_date"]) { vm.put("purchase_date", it) }
            Line("purchase_price", "Price (BDT)", KeyboardType.Decimal); Line("total_pages", "Pages", KeyboardType.Number)
            Txt(t("Condition"), size = 15.sp, weight = FontWeight.SemiBold); Chips { for (c in CONDITIONS) Chip(t(c), d["condition"] == c) { vm.put("condition", if (d["condition"] == c) null else c) } }
            Line("description", "About this book", lines = 3); Line("notes", "Notes", lines = 3)
        }
        if (vm.formError.isNotEmpty()) Txt(vm.formError, color = Warn)
        Btn(t("Save"), Modifier.fillMaxWidth(), main = true, enabled = !vm.busy) { vm.save(false) }
        if (new) Btn(t("Save and add next"), Modifier.fillMaxWidth(), enabled = !vm.busy) { vm.save(true) }
    }
}

/* ---------- Loans and labels ---------- */
@Composable
private fun Loans(vm: LibraryVm) {
    val out = vm.books.filter { it.out }.sortedBy { it.due ?: "9999" }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(EDGE, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Title(t("On loan: ") + num(out.size) + t(" books", out.size)); Small(t("To lend a book, open it and press \"Lend\".")) }
        if (out.isEmpty()) item { Empty(t("Every book is home"), "", null) {} }
        items(out, { it.id }) { b ->
            Panel(Modifier.clickable { vm.open(b.id) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Cover(b, 58.dp)
                    Column(Modifier.weight(1f)) {
                        Txt(b.title, weight = FontWeight.Bold); Txt(b.borrower ?: t("No name recorded"), size = 16.sp); if (b.lentOn != null) Small(since(b.lentOn))
                        if (b.due != null) Small(t(if (b.late) "Overdue since " else "Due: ") + day(b.due), color = if (b.late) Warn else Soft)
                    }
                }
                Btn(t("Returned"), back = Paper, enabled = !vm.busy) { vm.returned(b) }
            }
        }
        val old = vm.x?.loans.orEmpty().filter { it.str("returned_on") != null }.sortedByDescending { it.str("returned_on") }
        if (old.isNotEmpty()) { item { Head(t("Loan history"), Modifier.padding(top = 14.dp)) }; items(old.take(100)) { l -> LoanLine(l, vm.books.firstOrNull { it.id == l.str("book_id") }?.title) } }
    }
}

@Composable
private fun Labels(vm: LibraryVm) {
    val list = vm.books.filter { !it.waiting }.sortedBy { it.serial ?: Long.MAX_VALUE }; val off = remember { mutableStateListOf<String>() }; val ctx = LocalContext.current
    val chosen = list.filter { it.id !in off }
    LazyVerticalGrid(GridCells.Adaptive(140.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(EDGE, 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Small(t("Five to a row on A4. Cut them out and stick one inside each cover."))
                Btn(num(chosen.size) + t(" labels to print", chosen.size), Modifier.fillMaxWidth(), main = true, enabled = chosen.isNotEmpty()) { printLabels(ctx, chosen) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn(t("Select all")) { off.clear() }; Btn(t("Select none")) { off.clear(); off.addAll(list.map { it.id }) } }
            }
        }
        items(list, { it.id }) { b ->
            val on = b.id !in off
            Column(Modifier.alpha(if (on) 1f else .4f).clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(role = Role.Checkbox) { if (on) off += b.id else off -= b.id }.semantics { contentDescription = b.title }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                QrImage(b.link, 104.dp); Txt(b.title, size = 15.sp, weight = FontWeight.Bold, color = Color(0xFF3A2D29), max = 1); Txt(listOfNotNull(b.code, b.shelf).joinToString(" · "), size = 14.sp, color = Color(0xFF705D55), max = 1)
            }
        }
    }
}

/* ---------- More ---------- */
@Composable
private fun More(vm: LibraryVm) {
    var leaving by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::backup) }
    @Composable fun Item(icon: String, title: String, text: String? = null, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Sand).clickable(role = Role.Button, onClick = onClick).padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Paper), Alignment.Center) { Ic(icon, Violet) }
        Column(Modifier.weight(1f)) { Txt(title, weight = FontWeight.Bold); if (text != null) Small(text) }; Ic("go", Soft, 20.dp)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(EDGE, 16.dp), Arrangement.spacedBy(10.dp)) {
        Title(t("More"))
        val ctx = LocalContext.current
        if (vm.owner) { Item("authors", t("Authors")) { vm.sub("authors") }; Item("cats", t("Categories and publishers")) { vm.sub("cats") }; Item("shelf", t("Copies and shelves")) { vm.sub("shelves") }; Item("notes", t("Notes and reviews")) { vm.sub("notes") }
            Item("labels", t("QR labels")) { vm.sub("labels") }; Item("check", t("Check a shelf"), t("Scan the books on a shelf one by one. See what is missing and what is on the wrong shelf.")) { vm.sub("check") } }
        Item("ask", t("Do I own this?"), t("Scan the barcode of a book in a shop to see whether it is already at home.")) { vm.answer = null; vm.sub("own") }
        Item("stats", t("Reports")) { vm.sub("stats") }
        if (vm.owner) { Item("family", t("Users")) { vm.sub("family") }; Item("settings", t("Settings and backup")) { vm.sub("settings") }
            if (vm.x?.settings?.optBoolean("is_open") == true) Item("lang", t("View public site")) { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(SITE)).addCategory(android.content.Intent.CATEGORY_BROWSABLE), null)) }
            Item("save", t("Download list"), t("Download the full list as a CSV file that opens in Excel.")) { save.launch("library-${today()}.csv") } }
        Item("look", t("Appearance"), t("Light, dark and colours")) { vm.sub("look") }
        Item("lang", if (Lang.code == "bn") "English" else "বাংলা") { vm.language() }
        Item("out", t("Log out"), vm.me?.email) { leaving = true }
    }
    if (leaving) Ask(t("Log out"), if (vm.waiting.isEmpty()) vm.me?.email.orEmpty() else t("Waiting to upload") + ": " + num(vm.waiting.size) + t(" books", vm.waiting.size) + "\n" + t("This can’t be undone."), t("Log out"), { leaving = false }) { vm.logout() }
}

@Composable
private fun FamilyPage(vm: LibraryVm) {
    var name by remember { mutableStateOf("") }; var email by remember { mutableStateOf("") }; var gone by remember { mutableStateOf<Member?>(null) }
    Txt(t("Family members can search and view books. Only you see prices, your notes and who has borrowed a book."), color = Soft)
    for (m in vm.members) Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt(m.name ?: m.email, weight = FontWeight.Bold); Small(m.email) }; if (m.role == "owner") Small(t("Owner")) else Btn(t("Remove"), danger = true) { gone = m } }
    Panel {
        Head(t("New member")); Field(t("Name"), name) { name = it }; Field(t("Email"), email, type = KeyboardType.Email, action = ImeAction.Done) { email = it }
        Small(t("First create their email and password in Supabase under Authentication > Users > Add user."))
        Btn(t("Add"), main = true, enabled = name.isNotBlank() && '@' in email && !vm.busy) { vm.addMember(email, name) { name = ""; email = "" } }
    }
    gone?.let { m -> Ask(t("Remove this member?"), m.name ?: m.email, t("Remove"), { gone = null }) { vm.removeMember(m) } }
}

@Composable
private fun OwnPage(vm: LibraryVm) {
    var text by remember { mutableStateOf("") }
    val scan = rememberScanner(vm, true) { text = it; vm.own(it) }; val keys = LocalSoftwareKeyboardController.current
    Txt(t("Scan the barcode of a book in a shop to see whether it is already at home."), color = Soft)
    Btn(t("Scan barcode"), Modifier.fillMaxWidth(), main = true) { scan() }
    Field(t("Or type a title or ISBN"), text, action = ImeAction.Search, onDone = { keys?.hide(); vm.own(text) }) { text = it }
    Btn(t("Search"), enabled = text.isNotBlank()) { keys?.hide(); vm.own(text) }
    vm.answer?.let { a ->
        Panel(color = if (a.hits.isEmpty()) Sand else Good) {
            Head(t(if (a.hits.isEmpty()) "You do not have this one." else "You already own this."))
            if (a.found?.title != null) Txt(listOfNotNull(a.found.title, a.found.author).joinToString(", "))
            if (a.hits.isEmpty()) { Small(t("It may be here without its ISBN, so check the title too.")); if (vm.owner) Btn(t("Add it to the library"), main = true) {
                val isbn = a.text.takeIf { x -> x.isNotEmpty() && x.all { it.isDigit() || it == 'X' || it == 'x' } }
                vm.add(buildMap { if (isbn != null) put("isbn", isbn) else put("title", a.text); a.found?.let { f -> f.title?.let { put("title", it) }; f.author?.let { put("author", it) }; f.publisher?.let { put("publisher", it) }; f.year?.let { put("publication_year", it) }; f.cover?.let { put("_cover", it) } } })
            } }
        }
        for (b in a.hits.take(20)) Line(b) { vm.open(b.id) }
    }
}

@Composable
private fun CheckPage(vm: LibraryVm) {
    val ctx = LocalContext.current; val shelf = vm.checkShelf
    var camera by remember { mutableStateOf(false) }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camera = it; if (!it) vm.say(t("Camera permission is needed for this.")) }
    if (shelf == null) {
        Txt(t("Scan the books on a shelf one by one. See what is missing and what is on the wrong shelf."), color = Soft); Head(t("Which shelf?"))
        for (s in vm.books.mapNotNull { it.shelf }.distinct().sortedWith(shelfOrder)) Btn(s + "  ·  " + num(vm.books.count { it.shelf == s }) + t(" books", vm.books.count { it.shelf == s }), Modifier.fillMaxWidth()) { vm.scanned.clear(); vm.checkShelf = s }
        return
    }
    val here = vm.books.filter { it.shelf == shelf && !it.waiting }; val expected = here.filter { !it.out || it.id in vm.scanned }
    val missing = expected.filter { it.id !in vm.scanned }; val wrong = vm.scanned.mapNotNull { id -> vm.books.firstOrNull { it.id == id } }.filter { it.shelf != shelf }
    Head(shelf); Title(t("{a} of {b} found").replace("{a}", num(expected.size - missing.size)).replace("{b}", num(expected.size)))
    if (camera) LiveScanner { vm.checkScan(it) }
    else Btn(t("Start scanning"), Modifier.fillMaxWidth(), main = true) { if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera = true else allow.launch(Manifest.permission.CAMERA) }
    if (missing.isEmpty() && wrong.isEmpty() && expected.isNotEmpty()) Panel(color = Good) { Head(t("Everything is in place.")) }
    if (wrong.isNotEmpty()) { Head(t("On the wrong shelf")); for (b in wrong) Panel { Txt(b.title, weight = FontWeight.Bold); Small(t("Belongs on ") + (b.shelf ?: t("No shelf set"))); Btn(t("Set to this shelf"), back = Paper, enabled = !vm.busy) { vm.moveTo(b, shelf) } } }
    if (missing.isNotEmpty()) { Head(t("Not found yet")); for (b in missing) Line(b) { vm.open(b.id) } }
    Btn(t("Start over")) { vm.resetCheck() }
}

/** Keeps reading labels one after another. */
@Composable
private fun LiveScanner(onText: (String) -> Boolean) {
    val ctx = LocalContext.current; val latest by rememberUpdatedState(onText)
    val view = remember { DecoratedBarcodeView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        barcodeView.decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE)); setStatusText("")
        var last = ""; var at = 0L
        decodeContinuous(BarcodeCallback { r -> val now = System.currentTimeMillis(); val s = r.text ?: return@BarcodeCallback
            if (s != last || now - at > 3000) { last = s; at = now; if (latest(s)) performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) } })
    } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { view.resume() }; LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { view.pause() }
    DisposableEffect(Unit) { view.resume(); onDispose { view.pause() } }
    AndroidView({ view }, Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(22.dp)))
}
