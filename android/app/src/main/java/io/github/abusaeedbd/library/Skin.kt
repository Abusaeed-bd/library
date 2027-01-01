package io.github.abusaeedbd.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import kotlin.math.cos
import kotlin.math.sin

/* ---------- Colours, the same sets as the website ---------- */
class Skin(val dark: Boolean, val paper: Color, val sand: Color, val deep: Color, val ink: Color, val soft: Color, val card: Color, val field: Color, val track: Color,
    val redFill: Color, val violetFill: Color, val red: Color, val violet: Color, val warn: Color, val green: Color, val star: Color, val noStar: Color, val good: Color, val tip: Color, val onTip: Color,
    val wall: Color, val edge: Color, val wood: Color)

/** Name, hue, colour strength, and the two fill colours that sit behind white text. */
private class Tint(val h: Double, val k: Double, val main: Color, val fill: Color)
private val TINTS = mapOf(
    "paper" to Tint(55.0, 1.0, Color(0xFFCF4147), Color(0xFF6F5C9F)), "forest" to Tint(140.0, 1.0, Color(0xFF2C7549), Color(0xFF8A5A1C)), "ocean" to Tint(235.0, 1.0, Color(0xFF1D6A9E), Color(0xFF1F7077)),
    "rose" to Tint(5.0, 1.0, Color(0xFFB83767), Color(0xFF7A4D94)), "violet" to Tint(300.0, 1.0, Color(0xFF6B4CAB), Color(0xFFA83F72)), "slate" to Tint(250.0, .35, Color(0xFF3B5877), Color(0xFFA14E20)))
val COLOURS = TINTS.keys.toList()
val MODES = listOf("auto", "light", "dark")

fun skin(name: String, dark: Boolean): Skin {
    val t = TINTS[name] ?: TINTS.getValue("paper"); val a = Math.toRadians(t.h)
    fun c(l: Double, chroma: Double) = Color(l.toFloat(), (chroma * t.k * cos(a)).toFloat(), (chroma * t.k * sin(a)).toFloat(), 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
    if (dark) return Skin(true, c(.215, .015), c(.275, .020), c(.34, .024), c(.93, .013), c(.76, .022), c(.262, .018), c(.185, .012), c(.38, .022), t.main, t.fill, lerp(t.main, Color.White, .5f), lerp(t.fill, Color.White, .5f),
        Color(0xFFFFA198), Color(0xFF5FB07D), Color(0xFFF0B24A), c(.5, .02), Color(0xFF27503A), c(.9, .015), Color(0xFF241C19), c(.31, .022), Color(0xFF8D6547), Color(0xFF6F4B33))
    val plain = name == "paper" || name !in TINTS
    return Skin(false, if (plain) Color(0xFFFCF8F3) else c(.985, .007), if (plain) Color(0xFFEFE5DA) else c(.93, .021), if (plain) Color(0xFFE4D6C8) else c(.885, .03), if (plain) Color(0xFF4D3B36) else c(.34, .035), if (plain) Color(0xFF705D55) else c(.5, .035),
        Color.White, Color.White, Color.White, t.main, t.fill, lerp(t.main, Color.Black, .08f), t.fill, Color(0xFFB3261E), Color(0xFF428459), Color(0xFFA86700), if (plain) Color(0xFFC5AE9B) else c(.77, .03), Color(0xFFDDEBDD), if (plain) Color(0xFF4D3B36) else c(.34, .035), Color.White,
        if (plain) Color(0xFFE9DCCD) else c(.91, .02), Color(0xFFC1936B), Color(0xFFA87A55))
}

object Look { var skin by mutableStateOf(skin("paper", false)) }
val Paper get() = Look.skin.paper; val Sand get() = Look.skin.sand; val Deep get() = Look.skin.deep; val Ink get() = Look.skin.ink; val Soft get() = Look.skin.soft
val Card get() = Look.skin.card; val FieldBack get() = Look.skin.field; val Track get() = Look.skin.track; val RedFill get() = Look.skin.redFill; val VioletFill get() = Look.skin.violetFill
val Red get() = Look.skin.red; val Violet get() = Look.skin.violet; val Warn get() = Look.skin.warn; val Green get() = Look.skin.green; val Good get() = Look.skin.good; val Tip get() = Look.skin.tip; val OnTip get() = Look.skin.onTip
