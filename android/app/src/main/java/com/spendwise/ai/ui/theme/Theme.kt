package com.spendwise.ai.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * SpendWise AI Light-Only Fintech Design System.
 * Crisp slate-50 canvas (#F8FAFC), pure white cards (#FFFFFF), Emerald primary (#059669),
 * Soft Mint (#ECFDF5), Lavender (#EEF0FF), and high-contrast Ink text (#172033).
 */
object SW {
    // Core Surfaces
    val Background = Color(0xFFF8FAFC)     // App canvas
    val Card = Color(0xFFFFFFFF)           // Elevated white card
    val Ink = Color(0xFFF8FAFC)            // Alias kept for backwards compatibility with screen containers
    val Surface = Color(0xFFFFFFFF)        // Primary card surface
    val SurfaceHigh = Color(0xFFF1F5F9)    // Subtle raised / input fill
    val Outline = Color(0xFFE2E8F0)        // Hairline card border
    val OutlineSoft = Color(0xFFEEF2F6)    // Ultra-subtle divider

    // Brand & Accent Palette
    val Neon = Color(0xFF059669)           // Primary Emerald green
    val Emerald = Color(0xFF059669)
    val Mint = Color(0xFF10B981)           // Bright emerald accent
    val MintSoft = Color(0xFFECFDF5)       // Soft mint surface
    val MintBorder = Color(0xFFA7F3D0)

    val Violet = Color(0xFF4F46E5)         // Indigo accent
    val Lavender = Color(0xFFEEF0FF)       // Soft lavender surface
    val LavenderBorder = Color(0xFFC7D2FE)

    val Sky = Color(0xFF0284C7)            // Info / manual blue
    val SkySoft = Color(0xFFE0F2FE)

    // Semantic Status Colors
    val Amber = Color(0xFFD97706)          // Warning accent
    val AmberSoft = Color(0xFFFEF3C7)      // Soft amber surface
    val AmberBorder = Color(0xFFFDE68A)

    val Rose = Color(0xFFF43F5E)           // Overspending soft coral
    val Coral = Color(0xFFF43F5E)
    val CoralSoft = Color(0xFFFFF1F2)      // Soft coral background
    val CoralBorder = Color(0xFFFECDD3)

    // Typography Colors
    val Text = Color(0xFF172033)           // Primary text
    val Muted = Color(0xFF64748B)          // Secondary text
    val SubtleText = Color(0xFF94A3B8)     // Tertiary / caption

    val chartColors = listOf(
        Color(0xFF059669), // Emerald
        Color(0xFF4F46E5), // Indigo
        Color(0xFF0284C7), // Sky
        Color(0xFFD97706), // Amber
        Color(0xFFEC4899), // Pink
        Color(0xFF0D9488), // Teal
        Color(0xFF7C3AED), // Violet
    )

    fun categoryAccent(category: String): Color = when (category) {
        "Food & Dining" -> Color(0xFFEA580C)
        "Groceries" -> Color(0xFF059669)
        "Transport" -> Color(0xFF0284C7)
        "Fuel" -> Color(0xFFD97706)
        "Shopping" -> Color(0xFF4F46E5)
        "Bills & Utilities" -> Color(0xFF7C3AED)
        "Entertainment" -> Color(0xFFDB2777)
        "Health" -> Color(0xFF0D9488)
        "Education" -> Color(0xFF2563EB)
        "Travel" -> Color(0xFF0891B2)
        "Rent & EMI" -> Color(0xFF6366F1)
        "Transfers" -> Color(0xFF475569)
        else -> Color(0xFF64748B)
    }

    fun categoryContainer(category: String): Color = when (category) {
        "Food & Dining" -> Color(0xFFFFF7ED)
        "Groceries" -> Color(0xFFECFDF5)
        "Transport" -> Color(0xFFE0F2FE)
        "Fuel" -> Color(0xFFFEF3C7)
        "Shopping" -> Color(0xFFEEF0FF)
        "Bills & Utilities" -> Color(0xFFF3E8FF)
        "Entertainment" -> Color(0xFFFDF2F8)
        "Health" -> Color(0xFFCCFBF1)
        "Education" -> Color(0xFFDBEAFE)
        "Travel" -> Color(0xFFCFFAFE)
        "Rent & EMI" -> Color(0xFFE0E7FF)
        "Transfers" -> Color(0xFFF1F5F9)
        else -> Color(0xFFF1F5F9)
    }
}

private val scheme = lightColorScheme(
    primary = SW.Emerald,
    onPrimary = Color.White,
    primaryContainer = SW.MintSoft,
    onPrimaryContainer = SW.Emerald,
    secondary = SW.Violet,
    onSecondary = Color.White,
    secondaryContainer = SW.Lavender,
    onSecondaryContainer = SW.Violet,
    background = SW.Background,
    onBackground = SW.Text,
    surface = SW.Card,
    onSurface = SW.Text,
    surfaceVariant = SW.SurfaceHigh,
    onSurfaceVariant = SW.Muted,
    error = SW.Coral,
    onError = Color.White,
    errorContainer = SW.CoralSoft,
    onErrorContainer = SW.Coral,
    outline = SW.Outline,
)

private fun ts(weight: FontWeight, size: Int, line: Int, spacing: Double = 0.0, tabular: Boolean = false) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

val Typo = Typography(
    displayLarge = ts(FontWeight.Bold, 40, 46, -1.0, true),
    displayMedium = ts(FontWeight.Bold, 30, 36, -0.6, true),
    headlineSmall = ts(FontWeight.SemiBold, 21, 27, -0.3, true),
    titleLarge = ts(FontWeight.SemiBold, 19, 25, -0.2),
    titleMedium = ts(FontWeight.SemiBold, 16, 22, 0.0, true),
    bodyLarge = ts(FontWeight.Normal, 15, 22),
    bodyMedium = ts(FontWeight.Normal, 14, 20, 0.0, true),
    bodySmall = ts(FontWeight.Normal, 12, 17, 0.0, true),
    labelLarge = ts(FontWeight.SemiBold, 14, 18),
    labelMedium = ts(FontWeight.Medium, 12, 16),
)

val SwShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun SpendWiseTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = SW.Background.toArgb()
                window.navigationBarColor = SW.Card.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = true
                controller.isAppearanceLightNavigationBars = true
            }
        }
    }
    MaterialTheme(colorScheme = scheme, typography = Typo, shapes = SwShapes, content = content)
}
