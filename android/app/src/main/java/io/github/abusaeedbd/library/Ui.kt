package io.github.abusaeedbd.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

/* ---------- Type ---------- */
val Baloo = FontFamily(Font(R.font.baloo_medium, FontWeight.Medium), Font(R.font.baloo_semibold, FontWeight.SemiBold), Font(R.font.baloo_bold, FontWeight.Bold))

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val base = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 24.sp, color = Ink)
    val d = Typography()
    MaterialTheme(
        colorScheme = (if (Look.skin.dark) darkColorScheme() else lightColorScheme()).copy(primary = Red, onPrimary = if (Look.skin.dark) Tip else Color.White, secondary = Violet, background = Paper, surface = Paper, onSurface = Ink, onBackground = Ink, surfaceVariant = Sand, onSurfaceVariant = Soft,
            surfaceContainer = Paper, surfaceContainerHigh = Paper, surfaceContainerHighest = Sand, outline = Soft, outlineVariant = Deep, primaryContainer = Sand, onPrimaryContainer = Ink, secondaryContainer = Deep, onSecondaryContainer = Ink),
        typography = Typography(bodyLarge = base, bodyMedium = base.copy(fontSize = 15.sp, lineHeight = 21.sp), bodySmall = base.copy(fontSize = 14.sp, lineHeight = 19.sp),
            titleLarge = base.copy(fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 29.sp), titleMedium = base.copy(fontWeight = FontWeight.Bold, fontSize = 19.sp), headlineLarge = d.headlineLarge.copy(fontFamily = Baloo),
            headlineSmall = base.copy(fontWeight = FontWeight.Bold, fontSize = 21.sp), labelLarge = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp), labelMedium = base.copy(fontSize = 14.sp))
    ) { CompositionLocalProvider(LocalTextStyle provides base, content = content) }
}

@Composable fun Txt(s: String, modifier: Modifier = Modifier, size: TextUnit = 17.sp, weight: FontWeight = FontWeight.Medium, color: Color = Ink, max: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(s, modifier, color = color, fontSize = size, fontWeight = weight, lineHeight = size * 1.35f, maxLines = max, overflow = TextOverflow.Ellipsis, textAlign = align)
@Composable fun Title(s: String, modifier: Modifier = Modifier) = Txt(s, modifier, 27.sp, FontWeight.Bold)
@Composable fun Head(s: String, modifier: Modifier = Modifier) = Txt(s, modifier, 20.sp, FontWeight.Bold)
@Composable fun Small(s: String, modifier: Modifier = Modifier, color: Color = Soft, max: Int = Int.MAX_VALUE) = Txt(s, modifier, 15.sp, color = color, max = max)

/* ---------- Icons ---------- */
private val ICONS = mapOf(
    "books" to "M4 5h6a2 2 0 0 1 2 2v13a2 2 0 0 0-2-2H4zM20 5h-6a2 2 0 0 0-2 2v13a2 2 0 0 1 2-2h6z",
    "loans" to "M4 8h14l-4-4M20 16H6l4 4",
    "labels" to "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 18h2v2h-2zM18 14h2M14 18v2",
    "more" to "M5 7h14M5 12h14M5 17h14",
    "scan" to "M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3M7 12h10",
    "find" to "M4.500 11a6.500 6.500 0 1 0 13 0a6.500 6.500 0 1 0-13 0M16 16l5 5",
    "back" to "M15 5l-7 7 7 7", "go" to "M9 5l7 7-7 7", "add" to "M12 5v14M5 12h14", "close" to "M6 6l12 12M18 6L6 18", "check" to "M5 13l4 4L19 7",
    "shelf" to "M4 20h16M6 20V6h4v14M10 9h4v11M15 20l-1-12 4-1 2 13",
    "home" to "M4 11l8-7 8 7v9h-5v-6H9v6H4z", "authors" to "M4 20c1-9 6-15 16-16-1 8-6 12-12 12M4 20l7-8", "cats" to "M4 4h7l9 9-7 7-9-9zM8 8h.1",
    "reading" to "M3.500 12a8.500 8.500 0 1 0 17 0a8.500 8.500 0 1 0-17 0M12 7v5l3.500 2", "notes" to "M5 4h14v12l-4 4H5zM15 20v-4h4M8 9h8M8 13h5",
    "settings" to "M4 7h9M17 7h3M4 17h3M11 17h9M13 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0M7 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0", "look" to "M3.500 12a8.500 8.500 0 1 0 17 0a8.500 8.500 0 1 0-17 0M12 3.500v17M15 5v14M18 7.500v9", "sort" to "M8 5v14M4 15l4 4 4-4M14 7h7M14 12h5M14 17h3",
    "stats" to "M5 20v-7M12 20V5M19 20v-10",
    "family" to "M5.500 8a3.500 3.500 0 1 0 7 0a3.500 3.500 0 1 0-7 0M3 20c0-4 2.500-6 6-6s6 2 6 6M16 5a3.500 3.500 0 0 1 0 6.500M18 14.500c2 .8 3 2.700 3 5.500",
    "save" to "M12 4v11M7 11l5 5 5-5M5 20h14", "lang" to "M4 12a8 8 0 1 0 16 0a8 8 0 1 0-16 0M4 12h16M12 4c5 5 5 11 0 16M12 4c-5 5-5 11 0 16",
    "out" to "M10 4H5v16h5M14 8l4 4-4 4M18 12H9", "ask" to "M8.500 9a3.500 3.500 0 1 1 5 3.200c-1 .5-1.500 1.200-1.500 2.300M12 18.500v.1"
).mapValues { PathParser().parsePathString(it.value).toPath() }

@Composable
fun Ic(name: String, color: Color = Ink, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    scale(this.size.width / 24f, pivot = Offset.Zero) { drawPath(ICONS.getValue(name), color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

/* ---------- Controls ---------- */
@Composable
fun Btn(label: String, modifier: Modifier = Modifier, main: Boolean = false, danger: Boolean = false, enabled: Boolean = true, back: Color = Sand, onClick: () -> Unit) {
    Box(modifier.alpha(if (enabled) 1f else .5f).clip(CircleShape).background(if (main) RedFill else back).clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 10.dp), Alignment.Center) {
        Txt(label, size = 16.sp, weight = FontWeight.SemiBold, color = if (main) Color.White else if (danger) Warn else Ink, align = TextAlign.Center)
    }
}

@Composable
fun RoundBtn(icon: String, label: String, back: Color = Sand, color: Color = Ink, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Ic(icon, color) }

@Composable
fun Chip(label: String, on: Boolean, onClick: () -> Unit) =
    Box(Modifier.clip(CircleShape).background(if (on) VioletFill else Sand).clickable(role = Role.Button, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 8.dp), Alignment.Center) { Txt(label, size = 15.sp, weight = FontWeight.SemiBold, color = if (on) Color.White else Ink) }

@Composable
fun Chips(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), content = content)

@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = Sand, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(color).padding(18.dp), Arrangement.spacedBy(10.dp), content = content)

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, type: KeyboardType = KeyboardType.Text, lines: Int = 1, secret: Boolean = false, hint: String = "", action: ImeAction = if (lines > 1) ImeAction.Default else ImeAction.Next, onDone: () -> Unit = {}, onChange: (String) -> Unit) =
    Column(modifier) {
        if (label.isNotEmpty()) Txt(label, Modifier.padding(start = 4.dp, bottom = 2.dp), 15.sp, FontWeight.SemiBold)
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = label.ifEmpty { hint } }, singleLine = lines == 1, minLines = lines, shape = RoundedCornerShape(16.dp),
            textStyle = LocalTextStyle.current, placeholder = if (hint.isEmpty()) null else ({ Txt(hint, color = Soft, max = 1) }),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = action), keyboardActions = KeyboardActions(onDone = { onDone() }, onSearch = { onDone() }),
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = FieldBack, focusedContainerColor = FieldBack, unfocusedBorderColor = Deep, focusedBorderColor = Violet))
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String?, modifier: Modifier = Modifier, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Txt(label, Modifier.padding(start = 4.dp, bottom = 2.dp), 15.sp, FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(FieldBack).clickable(role = Role.Button) { open = true }.heightIn(min = 54.dp).padding(horizontal = 16.dp), Alignment.CenterStart) {
            Txt(if (value == null) t("Pick a date") else day(value), color = if (value == null) Soft else Ink)
        }
    }
    if (open) {
        val start = try { java.time.LocalDate.parse(value ?: today()) } catch (e: Exception) { java.time.LocalDate.now() }
        val state = rememberDatePickerState(start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog({ open = false }, { TextButton({ onPick(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }); open = false }) { Text(t("OK")) } },
            dismissButton = { TextButton({ onPick(null); open = false }) { Text(t("Clear")) } }) { DatePicker(state) }
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) =
    AlertDialog(onNo, { TextButton({ onYes(); onNo() }) { Text(yes, color = Warn) } }, dismissButton = { TextButton(onNo) { Text(t("Cancel")) } }, title = { Head(title) }, text = { Txt(text) })

/* ---------- A book: cover board, page edge and ribbon ---------- */
private val TONES = listOf(0xFFD5484D to 0xFFA93238, 0xFF7B68AB to 0xFF594A85, 0xFF38608A to 0xFF254463, 0xFF428459 to 0xFF2D6241, 0xFF2B7D85 to 0xFF1C5B62, 0xFF96496F to 0xFF6E3151, 0xFFB96C1F to 0xFF8B4D12).map { (c, d) -> Color(c) to Color(d) }
private fun hashOf(s: String): Long { var h = 7L; for (c in s.codePoints().toArray()) h = (h * 31 + c) and 0xFFFFFFFFL; return h }
private val PATHS = HashMap<String, Path>()

@Composable
fun Art(kind: String, size: Dp) = Canvas(Modifier.size(size)) {
    scale(this.size.width / 100f, pivot = Offset.Zero) {
        for (o in ART.getValue(kind)) {
            val p = PATHS.getOrPut(o.path) { PathParser().parsePathString(o.path).toPath() }
            if (o.stroke > 0) drawPath(p, Color(o.color), style = Stroke(o.stroke, cap = StrokeCap.Round)) else drawPath(p, Color(o.color))
        }
    }
}

@Composable
private fun Board(w: Dp, tone: Pair<Color, Color>, modifier: Modifier = Modifier, face: @Composable BoxScope.() -> Unit) =
    Box(modifier.size(w, w * 1.38f)) {
        Box(Modifier.size(w, w * 1.33f).shadow(w * .03f, RoundedCornerShape(w * .13f, w * .05f, w * .05f, w * .13f)).background(tone.second))
        Box(Modifier.offset(x = w * .09f).size(w * .91f, w * 1.19f).clip(RoundedCornerShape(topEnd = w * .05f)).background(tone.first), content = face)
        Column(Modifier.offset(w * .06f, w * 1.205f).size(w * .94f, w * .085f).clip(RoundedCornerShape(topStart = w, bottomStart = w)).background(Color(0xFFFDF5E9)), Arrangement.SpaceEvenly) { repeat(2) { Box(Modifier.fillMaxWidth().height(w * .012f).background(Color(0xFFE6D6C2))) } }
        Canvas(Modifier.offset(w * .74f, w * 1.205f).size(w * .13f, w * .175f)) {
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width / 2, size.height * .76f); lineTo(0f, size.height); close() }, Color(0xFFF0A83F))
        }
    }

@Composable
fun KindBook(category: String?, i: Int, w: Dp) = Board(w, TONES[i % TONES.size]) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        if (category != null) Art(kindOf(category), w * .62f)
        else Canvas(Modifier.size(w * .5f)) { val s = size.width * .43f; val g = size.width - s; val a = Color(0xFFFFF6E9); val b = Color(0xFFF4B65A)
            drawRect(a, Offset.Zero, Size(s, s)); drawRect(b, Offset(g, 0f), Size(s, s)); drawRect(b, Offset(0f, g), Size(s, s)); drawRect(a, Offset(g, g), Size(s, s)) }
    }
}

/** The photo or real cover if there is one; otherwise a cover drawn from the title, author and category. */
@Composable
fun Cover(title: String, author: String?, category: String?, serial: Long?, image: String?, w: Dp, modifier: Modifier = Modifier) {
    val h = hashOf(title + "|" + author.orEmpty()); val tone = TONES[((serial ?: h) * 3 % TONES.size).toInt()]
    val d = LocalDensity.current
    fun sp(f: Float) = with(d) { (w * f).toSp() }
    Board(w, tone, modifier) {
        if (image != null) AsyncImage(if (image.startsWith("/")) File(image) else image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (w < 70.dp) Box(Modifier.fillMaxSize(), Alignment.Center) { Art(kindOf(category), w * .64f) }
        else {
            val size = if (title.length > 34) .092f else if (title.length > 18) .115f else .14f
            val words: @Composable (Color) -> Unit = { c -> Txt(title, Modifier.fillMaxWidth(), sp(size), FontWeight.Bold, c, if (title.length > 34) 4 else 3, TextAlign.Center) }
            val by: @Composable (Color) -> Unit = { c -> if (author != null) Txt(author, Modifier.fillMaxWidth(), sp(.077f), FontWeight.SemiBold, c, 2, TextAlign.Center) }
            val pic: @Composable () -> Unit = { Art(kindOf(category), w * .46f) }
            Column(Modifier.fillMaxSize().padding(w * .06f), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                when ((h shr 8) % 3) {
                    0L -> { words(Color.White); pic(); by(Color.White) }
                    1L -> { pic(); words(Color.White); by(Color.White) }
                    else -> { Column(Modifier.clip(RoundedCornerShape(w * .03f)).background(Color(0xFFFFF6E9)).padding(w * .03f)) { words(tone.second); by(tone.second) }; pic() }
                }
            }
        }
    }
}
@Composable fun Cover(b: Book, w: Dp, modifier: Modifier = Modifier) = Cover(b.title, b.author, b.category, b.serial, b.cover, w, modifier)

@Composable
fun QrImage(text: String, size: Dp) {
    val m = remember(text) { qrMatrix(text) }
    Canvas(Modifier.size(size).background(Color.White)) {
        val s = this.size.width / m.width
        for (x in 0 until m.width) for (y in 0 until m.height) if (m[x, y]) drawRect(Color.Black, Offset(x * s, y * s), Size(s + .6f, s + .6f))
    }
}

/** The stack of books on the login page and the empty library. */
@Composable
fun Stack(w: Dp) = Canvas(Modifier.size(w, w * .8f)) {
    scale(size.width / 230f, pivot = Offset.Zero) {
        drawOval(Color(0x14000000), Offset(7f, 171f), Size(216f, 18f))
        fun book(y: Float, x: Float, bw: Float, tone: Pair<Color, Color>, open: Boolean = false) {
            val round = androidx.compose.ui.geometry.CornerRadius(8f)
            if (open) {
                drawPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(x, y, x + bw, y + 34, topLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(17f), bottomLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(17f))) }, tone.first)
                drawPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(x + 10, y + 7, x + bw - 6, y + 27, topLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(10f), bottomLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(10f))) }, Color(0xFFFDF3E4))
                for (l in listOf(14f, 20f)) drawLine(Color(0xFFE6D6C2), Offset(x + 22, y + l), Offset(x + bw - 8, y + l), 2f)
                val r = x + bw - 46; drawPath(Path().apply { moveTo(r, y + 7); lineTo(r + 18, y + 7); lineTo(r + 18, y + 43); lineTo(r + 9, y + 36); lineTo(r, y + 43); close() }, Color(0xFFF4B65A))
            } else {
                drawRoundRect(tone.first, Offset(x, y), Size(bw, 34f), round)
                drawRect(tone.second, Offset(x + 22, y), Size(9f, 34f)); drawRect(tone.second, Offset(x + bw - 31, y), Size(9f, 34f))
                drawRoundRect(tone.second, Offset(x + bw / 2 - 26, y + 11), Size(52f, 12f), androidx.compose.ui.geometry.CornerRadius(6f))
            }
        }
        book(146f, 18f, 196f, TONES[2]); book(112f, 30f, 180f, TONES[0], true); book(78f, 12f, 186f, TONES[3]); book(44f, 34f, 168f, TONES[1], true); book(10f, 24f, 160f, TONES[6])
    }
}
