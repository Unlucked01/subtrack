package ru.subtrack.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class FormaColors(
    val bg: Color,
    val canvas: Color,
    val hover: Color,
    val line: Color,
    val line2: Color,
    val ink: Color,
    val ink2: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val ok: Color,
    val warn: Color,
    val danger: Color,
    val inverse: Color,
    val toastAction: Color,
)

val LightFormaColors = FormaColors(
    bg = Color(0xFFFFFFFF),
    canvas = Color(0xFFF4F5F7),
    hover = Color(0xFFF0F1F3),
    line = Color(0xFFE8E9EC),
    line2 = Color(0xFFD9DBE0),
    ink = Color(0xFF17191E),
    ink2 = Color(0xFF3D414A),
    muted = Color(0xFF636975),
    faint = Color(0xFF6D737F),
    accent = Color(0xFF1D6CE0),
    ok = Color(0xFF1E9A5F),
    warn = Color(0xFFC97A16),
    danger = Color(0xFFC9372C),
    inverse = Color(0xFFFFFFFF),
    toastAction = Color(0xFF9DBCF2),
)

val DarkFormaColors = FormaColors(
    bg = Color(0xFF16181D),
    canvas = Color(0xFF202328),
    hover = Color(0xFF292D34),
    line = Color(0xFF30343C),
    line2 = Color(0xFF4A505B),
    ink = Color(0xFFF2F3F5),
    ink2 = Color(0xFFD8DCE3),
    muted = Color(0xFFAFB6C3),
    faint = Color(0xFF969EAC),
    accent = Color(0xFF8EBBFF),
    ok = Color(0xFF63D69A),
    warn = Color(0xFFE8A84C),
    danger = Color(0xFFF2736A),
    inverse = Color(0xFF16181D),
    toastAction = Color(0xFF215CA8),
)

val LocalFormaColors: ProvidableCompositionLocal<FormaColors> =
    staticCompositionLocalOf { LightFormaColors }
