package com.spendwise.ai.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spendwise.ai.ui.theme.SW

/**
 * Local soft-3D pastel illustrations rendered with Compose Canvas so there are zero remote image URLs
 * and consistent fintech aesthetics across every screen.
 */

@Composable
fun WalletIllustration(modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Soft mint halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFD1FAE5), Color(0xFFECFDF5).copy(alpha = 0f)),
                center = Offset(w * 0.5f, h * 0.55f),
                radius = w * 0.5f,
            ),
            radius = w * 0.5f,
            center = Offset(w * 0.5f, h * 0.55f),
        )

        // Card peeking out of wallet
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF818CF8), Color(0xFF4F46E5))),
            topLeft = Offset(w * 0.24f, h * 0.16f),
            size = Size(w * 0.52f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
        // Card chip
        drawRoundRect(
            color = Color(0xFFFDE68A),
            topLeft = Offset(w * 0.31f, h * 0.23f),
            size = Size(w * 0.12f, h * 0.09f),
            cornerRadius = CornerRadius(w * 0.025f, w * 0.025f),
        )

        // Wallet body
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF059669))),
            topLeft = Offset(w * 0.12f, h * 0.32f),
            size = Size(w * 0.76f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
        )
        // Soft highlight edge
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(w * 0.15f, h * 0.35f),
            size = Size(w * 0.70f, h * 0.08f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        )
        // Clasp strap
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFECFDF5), Color(0xFFA7F3D0))),
            topLeft = Offset(w * 0.64f, h * 0.48f),
            size = Size(w * 0.26f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
        )
        drawCircle(
            color = Color(0xFF059669),
            radius = w * 0.038f,
            center = Offset(w * 0.72f, h * 0.57f),
        )
    }
}

@Composable
fun SavingsJarIllustration(modifier: Modifier = Modifier, size: Dp = 64.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Soft lavender/mint glow
        drawCircle(
            color = Color(0xFFECFDF5),
            radius = w * 0.46f,
            center = Offset(w * 0.5f, h * 0.54f),
        )

        // Jar body
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFE0F2FE), Color(0xFFBAE6FD))),
            topLeft = Offset(w * 0.24f, h * 0.30f),
            size = Size(w * 0.52f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
        )
        // Jar liquid/savings fill
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF6EE7B7), Color(0xFF10B981))),
            topLeft = Offset(w * 0.28f, h * 0.54f),
            size = Size(w * 0.44f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.11f, w * 0.11f),
        )
        // Jar lid
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFFDE68A), Color(0xFFF59E0B))),
            topLeft = Offset(w * 0.30f, h * 0.20f),
            size = Size(w * 0.40f, h * 0.11f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        )
        // Sprout leaf growing out top-right
        val leaf = Path().apply {
            moveTo(w * 0.52f, h * 0.54f)
            quadraticTo(w * 0.52f, h * 0.36f, w * 0.65f, h * 0.36f)
            quadraticTo(w * 0.65f, h * 0.50f, w * 0.52f, h * 0.54f)
        }
        drawPath(leaf, Color(0xFF047857))
        // Floating coin
        drawCircle(color = Color(0xFFFBBF24), radius = w * 0.075f, center = Offset(w * 0.44f, h * 0.14f))
        drawCircle(color = Color(0xFFFEF3C7), radius = w * 0.038f, center = Offset(w * 0.44f, h * 0.14f))
    }
}

@Composable
fun AiRobotAvatar(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Lavender circular backdrop
        drawCircle(
            brush = Brush.linearGradient(listOf(Color(0xFFEEF0FF), Color(0xFFE0E7FF))),
            radius = w * 0.48f,
            center = Offset(w * 0.5f, h * 0.5f),
        )

        // Antenna
        drawLine(
            color = Color(0xFF6366F1),
            start = Offset(w * 0.5f, h * 0.24f),
            end = Offset(w * 0.5f, h * 0.13f),
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round,
        )
        drawCircle(color = Color(0xFF10B981), radius = w * 0.06f, center = Offset(w * 0.5f, h * 0.12f))

        // Robot head
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE0E7FF))),
            topLeft = Offset(w * 0.20f, h * 0.25f),
            size = Size(w * 0.60f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
        )
        drawRoundRect(
            color = Color(0xFF818CF8),
            topLeft = Offset(w * 0.20f, h * 0.25f),
            size = Size(w * 0.60f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = Stroke(width = w * 0.035f),
        )

        // Visor screen
        drawRoundRect(
            color = Color(0xFF1E293B),
            topLeft = Offset(w * 0.28f, h * 0.36f),
            size = Size(w * 0.44f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        )
        // Friendly glowing eyes
        drawCircle(color = Color(0xFF34D399), radius = w * 0.048f, center = Offset(w * 0.40f, h * 0.48f))
        drawCircle(color = Color(0xFF34D399), radius = w * 0.048f, center = Offset(w * 0.60f, h * 0.48f))
    }
}

@Composable
fun PrivacyShieldIllustration(modifier: Modifier = Modifier, size: Dp = 60.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        drawCircle(
            color = Color(0xFFECFDF5),
            radius = w * 0.48f,
            center = Offset(w * 0.5f, h * 0.5f),
        )

        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.82f, h * 0.25f)
            lineTo(w * 0.82f, h * 0.52f)
            quadraticTo(w * 0.80f, h * 0.77f, w * 0.50f, h * 0.88f)
            quadraticTo(w * 0.20f, h * 0.77f, w * 0.18f, h * 0.52f)
            lineTo(w * 0.18f, h * 0.25f)
            close()
        }
        drawPath(
            path = shield,
            brush = Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF059669))),
        )

        // Lock shackle
        drawArc(
            color = Color.White,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.39f, h * 0.33f),
            size = Size(w * 0.22f, h * 0.20f),
            style = Stroke(width = w * 0.05f, cap = StrokeCap.Round),
        )
        // Lock body
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.35f, h * 0.44f),
            size = Size(w * 0.30f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        )
        drawCircle(color = Color(0xFF059669), radius = w * 0.032f, center = Offset(w * 0.5f, h * 0.54f))
    }
}

@Composable
fun EmptyCalendarIllustration(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        drawCircle(
            color = Color(0xFFEEF0FF),
            radius = w * 0.46f,
            center = Offset(w * 0.5f, h * 0.52f),
        )
        // Calendar base
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.18f, h * 0.22f),
            size = Size(w * 0.64f, h * 0.58f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        )
        drawRoundRect(
            color = Color(0xFFC7D2FE),
            topLeft = Offset(w * 0.18f, h * 0.22f),
            size = Size(w * 0.64f, h * 0.58f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = w * 0.03f),
        )
        // Calendar top header
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF818CF8), Color(0xFF4F46E5))),
            topLeft = Offset(w * 0.18f, h * 0.22f),
            size = Size(w * 0.64f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        )
        // Rings
        drawLine(Color(0xFF312E81), Offset(w * 0.34f, h * 0.16f), Offset(w * 0.34f, h * 0.27f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
        drawLine(Color(0xFF312E81), Offset(w * 0.66f, h * 0.16f), Offset(w * 0.66f, h * 0.27f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)

        // Check / calm sparkle inside
        val check = Path().apply {
            moveTo(w * 0.38f, h * 0.58f)
            lineTo(w * 0.47f, h * 0.67f)
            lineTo(w * 0.64f, h * 0.49f)
        }
        drawPath(check, Color(0xFF10B981), style = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun CelebrationIllustration(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(color = Color(0xFFFEF3C7), radius = w * 0.46f, center = Offset(w * 0.5f, h * 0.5f))
        // Star
        val star = Path().apply {
            moveTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.58f, h * 0.39f)
            lineTo(w * 0.80f, h * 0.41f)
            lineTo(w * 0.63f, h * 0.56f)
            lineTo(w * 0.69f, h * 0.78f)
            lineTo(w * 0.50f, h * 0.66f)
            lineTo(w * 0.31f, h * 0.78f)
            lineTo(w * 0.37f, h * 0.56f)
            lineTo(w * 0.20f, h * 0.41f)
            lineTo(w * 0.42f, h * 0.39f)
            close()
        }
        drawPath(star, Brush.linearGradient(listOf(Color(0xFFFBBF24), Color(0xFFF59E0B))))
        drawCircle(color = Color(0xFF10B981), radius = w * 0.06f, center = Offset(w * 0.20f, h * 0.22f))
        drawCircle(color = Color(0xFF6366F1), radius = w * 0.05f, center = Offset(w * 0.82f, h * 0.24f))
    }
}

/**
 * Compact soft-3D pastel category icon badge rendered via local Compose Canvas primitives.
 */
@Composable
fun CategoryBadgeIcon(category: String, modifier: Modifier = Modifier, size: Dp = 42.dp) {
    val accent = SW.categoryAccent(category)
    val bg = SW.categoryContainer(category)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize(0.54f)) {
            val w = this.size.width
            val h = this.size.height
            val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (category) {
                "Food & Dining" -> {
                    // Bowl / cup
                    drawArc(accent, 0f, 180f, true, Offset(w * 0.10f, h * 0.28f), Size(w * 0.80f, h * 0.76f))
                    drawLine(accent, Offset(w * 0.30f, h * 0.14f), Offset(w * 0.30f, h * 0.32f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                    drawLine(accent, Offset(w * 0.52f, h * 0.10f), Offset(w * 0.52f, h * 0.32f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                    drawLine(accent, Offset(w * 0.72f, h * 0.16f), Offset(w * 0.72f, h * 0.32f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                }
                "Groceries" -> {
                    // Shopping basket
                    drawRoundRect(accent, Offset(w * 0.12f, h * 0.38f), Size(w * 0.76f, h * 0.48f), CornerRadius(w * 0.14f, w * 0.14f), style = stroke)
                    drawLine(accent, Offset(w * 0.28f, h * 0.38f), Offset(w * 0.42f, h * 0.14f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
                    drawLine(accent, Offset(w * 0.72f, h * 0.38f), Offset(w * 0.58f, h * 0.14f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
                }
                "Shopping" -> {
                    // Tote bag
                    drawRoundRect(accent, Offset(w * 0.16f, h * 0.34f), Size(w * 0.68f, h * 0.56f), CornerRadius(w * 0.14f, w * 0.14f), style = stroke)
                    drawArc(accent, 180f, 180f, false, Offset(w * 0.32f, h * 0.12f), Size(w * 0.36f, h * 0.42f), style = stroke)
                }
                "Transport", "Fuel", "Travel" -> {
                    // Car / route silhouette
                    drawRoundRect(accent, Offset(w * 0.10f, h * 0.38f), Size(w * 0.80f, h * 0.34f), CornerRadius(w * 0.12f, w * 0.12f), style = stroke)
                    drawLine(accent, Offset(w * 0.24f, h * 0.38f), Offset(w * 0.34f, h * 0.18f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
                    drawLine(accent, Offset(w * 0.34f, h * 0.18f), Offset(w * 0.66f, h * 0.18f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
                    drawLine(accent, Offset(w * 0.66f, h * 0.18f), Offset(w * 0.76f, h * 0.38f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
                    drawCircle(accent, w * 0.08f, Offset(w * 0.28f, h * 0.78f))
                    drawCircle(accent, w * 0.08f, Offset(w * 0.72f, h * 0.78f))
                }
                "Health" -> {
                    // Medical plus / heart-cross
                    drawRoundRect(accent, Offset(w * 0.38f, h * 0.14f), Size(w * 0.24f, h * 0.72f), CornerRadius(w * 0.08f, w * 0.08f))
                    drawRoundRect(accent, Offset(w * 0.14f, h * 0.38f), Size(w * 0.72f, h * 0.24f), CornerRadius(w * 0.08f, w * 0.08f))
                }
                "Bills & Utilities", "Rent & EMI" -> {
                    // Bolt / utility spark
                    val bolt = Path().apply {
                        moveTo(w * 0.56f, h * 0.10f)
                        lineTo(w * 0.24f, h * 0.54f)
                        lineTo(w * 0.50f, h * 0.54f)
                        lineTo(w * 0.42f, h * 0.90f)
                        lineTo(w * 0.76f, h * 0.44f)
                        lineTo(w * 0.50f, h * 0.44f)
                        close()
                    }
                    drawPath(bolt, accent)
                }
                "Entertainment" -> {
                    // Play triangle inside rounded frame
                    drawRoundRect(accent, Offset(w * 0.12f, h * 0.16f), Size(w * 0.76f, h * 0.68f), CornerRadius(w * 0.18f, w * 0.18f), style = stroke)
                    val play = Path().apply {
                        moveTo(w * 0.42f, h * 0.34f)
                        lineTo(w * 0.68f, h * 0.50f)
                        lineTo(w * 0.42f, h * 0.66f)
                        close()
                    }
                    drawPath(play, accent)
                }
                else -> {
                    // Clean coin / receipt ring
                    drawCircle(accent, w * 0.34f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawCircle(accent, w * 0.11f, Offset(w * 0.5f, h * 0.5f))
                }
            }
        }
    }
}
