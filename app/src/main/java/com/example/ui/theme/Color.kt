package com.example.ui.theme

import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.Color
import com.example.data.ResolvedCountdown

// Strict Swiss Monochrome Black & White Palette
val PureBlack = Color(0xFF000000)
val Obsidian = Color(0xFF0A0A0A)
val Carbon = Color(0xFF141414)
val Charcoal = Color(0xFF1F1F1F)
val Graphite = Color(0xFF525252)
val SlateGray = Color(0xFF737373)
val SilverBorder = Color(0xFFE0E0E0)
val DarkHairline = Color(0xFF262626)
val GalleryPaper = Color(0xFFF4F4F4)
val SoftWhite = Color(0xFFFAFAFA)
val PureWhite = Color(0xFFFFFFFF)
val MutedErrorLight = Color(0xFF2B2B2B)
val MutedErrorDark = Color(0xFFE5E5E5)

// Semantic Countdown Number Status Colors
// > 7 days left -> Green, 0..7 days left -> Amber, < 0 (past) -> Red
val CountdownGreenLight = Color(0xFF2E7D32)
val CountdownGreenDark = Color(0xFF66BB6A)
val CountdownAmberLight = Color(0xFFD97706)
val CountdownAmberDark = Color(0xFFFFB300)
val CountdownRedLight = Color(0xFFC62828)
val CountdownRedDark = Color(0xFFEF5350)

fun countdownStatusColor(resolved: ResolvedCountdown, onDarkSurface: Boolean): Color {
    return when {
        resolved.isPast -> if (onDarkSurface) CountdownRedDark else CountdownRedLight
        resolved.days > 7L -> if (onDarkSurface) CountdownGreenDark else CountdownGreenLight
        else -> if (onDarkSurface) CountdownAmberDark else CountdownAmberLight
    }
}

@ColorInt
fun countdownStatusColorInt(resolved: ResolvedCountdown, onDarkSurface: Boolean): Int {
    return when {
        resolved.isPast -> if (onDarkSurface) 0xFFEF5350.toInt() else 0xFFC62828.toInt()
        resolved.days > 7L -> if (onDarkSurface) 0xFF66BB6A.toInt() else 0xFF2E7D32.toInt()
        else -> if (onDarkSurface) 0xFFFFB300.toInt() else 0xFFD97706.toInt()
    }
}
