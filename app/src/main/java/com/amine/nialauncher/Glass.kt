package com.amine.nialauncher

import android.content.SharedPreferences
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ======================= iOS palette ======================= */
object IOS {
    val blue = Color(0xFF0A84FF); val green = Color(0xFF34C759); val red = Color(0xFFFF3B30); val orange = Color(0xFFFF9500)
    val yellow = Color(0xFFFFCC00); val purple = Color(0xFFAF52DE); val pink = Color(0xFFFF2D55); val teal = Color(0xFF30B0C7)
    val indigo = Color(0xFF5E5CE6); val gray = Color(0xFF8E8E93); val cyan = Color(0xFF32ADE6); val mint = Color(0xFF00C7BE); val brown = Color(0xFFA2845E)
}
val TINTS = listOf(0xFF0A84FF, 0xFFAF52DE, 0xFFFF2D55, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF30B0C7, 0xFFFFFFFF, 0xFFA2845E).map { it.toInt() }

/* ======================= User interface preferences ======================= */
data class Ui(val glassTint: Boolean, val iconMode: Int, val tint: Color, val iconSize: Int, val labels: Boolean, val badges: Boolean, val darkSettings: Boolean,
              val accent: Color = Color(0xFF2E7DF6), val wallTint: Color = Color(0xFF3A4A6A), val flux: Boolean = true, val iconShape: Int = 0,
              val dockBg: Boolean = false, val searchBar: Boolean = true)
val ACCENTS = listOf(0xFF2E7DF6, 0xFF00B386, 0xFFFF6A3D, 0xFFE8457C, 0xFF8B5CF6, 0xFFF5A623, 0xFF14B8C8).map { it.toInt() }
fun readUi(p: SharedPreferences, systemDark: Boolean, wallTint: Color = Color(0xFF3A4A6A)) = Ui(
    glassTint = p.getInt("glass", 0) == 1,
    iconMode = p.getInt("iconmode", 0),            // 0 défaut, 1 sombre, 2 teinté, 3 clair
    tint = Color(p.getInt("tint", TINTS[0])),
    iconSize = p.getInt("iconsize", 60),
    labels = p.getBoolean("labels", true),
    badges = p.getBoolean("badges", true),
    darkSettings = when (p.getInt("appearance", 0)) { 1 -> false; 2 -> true; else -> systemDark },
    accent = Color(p.getInt("accent", ACCENTS[0])), wallTint = wallTint, flux = p.getBoolean("flux", true),
    iconShape = p.getInt("iconshape", 0), dockBg = p.getBoolean("dockbg", false), searchBar = p.getBoolean("searchbar", true),
)
val LocalUi = compositionLocalOf { Ui(false, 0, Color(TINTS[0]), 60, true, true, true) }

/* ======================= Liquid Glass surface ======================= */
@Composable
fun Glass(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(26.dp), tint: Boolean = LocalUi.current.glassTint, content: @Composable BoxScope.() -> Unit) {
    val ui = LocalUi.current
    val base = if (ui.flux) ui.wallTint else Color(0xFF2A2A2E)
    val fill = if (tint) Brush.verticalGradient(listOf(base.copy(alpha = .62f).over(Color(0xFF141416)).copy(alpha = .78f), Color(0xCC141416)))
    else Brush.verticalGradient(listOf(Color.White.copy(alpha = .24f), base.copy(alpha = .30f)))
    val edge = Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x14FFFFFF), Color(0x40FFFFFF)))
    Box(modifier.clip(shape).background(fill).border(0.8.dp, edge, shape), content = content)
}

val labelStyle = TextStyle(fontFamily = SF, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, color = Color.White,
    shadow = Shadow(Color(0x99000000), blurRadius = 6f), textAlign = TextAlign.Center)

/** iPhone-style app icon (squircle), with the 4 iOS 18+ icon modes and a red notification badge. */
@Composable
fun AppIcon(a: App?, size: Dp, badge: Int = 0, modifier: Modifier = Modifier) {
    val ui = LocalUi.current
    val shape = when (ui.iconShape) { 1 -> CircleShape; 2 -> RoundedCornerShape(size * 0.14f); else -> RoundedCornerShape(size * 0.27f) }
    Box(modifier.size(size)) {
        val inner = Modifier.fillMaxSize().shadow(8.dp, shape, clip = false, ambientColor = Color(0x55000000), spotColor = Color(0x66000000)).clip(shape)
        when {
            a == null -> Box(inner.background(Color(0x44FFFFFF)))
            ui.iconMode == 0 || a.mono == null -> {
                Box(inner.background(Color.White)) { a.icon?.let { Image(it, a.label, Modifier.fillMaxSize()) } }
                if (ui.iconMode == 1) Box(Modifier.fillMaxSize().clip(shape).background(Color(0x55000000)))
            }
            ui.iconMode == 1 -> Box(inner.background(Brush.verticalGradient(listOf(Color(0xFF2C2C2E), Color(0xFF1C1C1E)))), contentAlignment = Alignment.Center) {
                Image(a.mono, a.label, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(Color(a.color).let { c -> if (c.red + c.green + c.blue < .5f) Color(0xFFDDDDDD) else c }))
            }
            ui.iconMode == 2 -> Box(inner.background(Brush.verticalGradient(listOf(ui.tint.copy(alpha = .28f).over(Color(0xFF151517)), Color(0xFF0E0E10)))), contentAlignment = Alignment.Center) {
                Image(a.mono, a.label, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(ui.tint))
            }
            else -> Glass(Modifier.fillMaxSize(), shape) { Image(a.mono, a.label, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(Color.White)) }
        }
        Box(Modifier.fillMaxSize().clip(shape).border(0.8.dp, Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x00FFFFFF))), shape))
        if (badge > 0 && ui.badges) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).defaultMinSize(22.dp, 22.dp).clip(CircleShape).background(IOS.red).padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center) { Text(if (badge > 99) "99+" else "$badge", color = Color.White, fontSize = 12.sp, fontFamily = SF, fontWeight = FontWeight.SemiBold) }
    }
}

fun Color.over(bg: Color): Color { val a = alpha; return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f) }

@Composable
fun AppLabel(text: String, width: Dp) = Text(text, style = labelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(width).padding(top = 5.dp))
