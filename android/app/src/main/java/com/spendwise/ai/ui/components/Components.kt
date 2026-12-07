package com.spendwise.ai.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.inr
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import com.spendwise.ai.ui.theme.SW
import java.math.BigDecimal
import java.time.format.DateTimeFormatter

/** Tactile scale feedback for clickable cards/buttons. */
fun Modifier.bounceClick(onClick: () -> Unit): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "press_scale",
    )
    this
        .scale(scale)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
}

@Composable
fun SwCard(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    raised: Boolean = false,
    containerColor: Color? = null,
    borderColor: Color? = null,
    padding: Dp = 18.dp,
    content: @Composable () -> Unit,
) {
    val bg = containerColor ?: if (raised) SW.Card else SW.Card
    val border = borderColor ?: SW.Outline.copy(alpha = 0.75f)
    val elevation = if (raised) 3.dp else 1.dp
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radius),
        color = bg,
        shadowElevation = elevation,
        tonalElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, border),
    ) {
        Box(Modifier.padding(padding)) { content() }
    }
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = SW.Text)
        trailing?.invoke()
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = SW.Text,
    containerColor: Color = SW.Card,
    borderColor: Color = SW.Outline.copy(alpha = 0.75f),
) {
    SwCard(modifier = modifier, radius = 20.dp, containerColor = containerColor, borderColor = borderColor, padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = SW.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Sample / detected / manual marker. Uses text + colour so it never relies on colour alone. */
@Composable
fun OriginBadge(origin: Origin) {
    val (fg, bg) = when (origin) {
        Origin.DETECTED -> SW.Emerald to SW.MintSoft
        Origin.MANUAL -> SW.Sky to SW.SkySoft
        Origin.DEMO -> SW.Amber to SW.AmberSoft
    }
    Text(
        origin.label,
        color = fg,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun NoticeBanner(text: String, color: Color = SW.Amber, modifier: Modifier = Modifier) {
    val bg = when (color) {
        SW.Violet -> SW.Lavender
        SW.Emerald, SW.Neon -> SW.MintSoft
        SW.Coral, SW.Rose -> SW.CoralSoft
        else -> SW.AmberSoft
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.bodySmall, color = SW.Text)
    }
}

@Composable
fun Disclaimer(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = SW.Muted,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
fun LinearMeter(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val p by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "meter",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height))
            .background(SW.SurfaceHigh),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(p)
                .clip(RoundedCornerShape(height))
                .background(color),
        )
    }
}

/**
 * The signature element: two concentric animated rings.
 * Outer = share of the month's Available Spending Budget already used.
 * Inner = today's spending against today's Recommended Daily Allowance.
 */
@Composable
fun DualRing(
    outer: Float,
    inner: Float,
    outerColor: Color,
    innerColor: Color,
    size: Dp,
    description: String,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    val o by animateFloatAsState(outer.coerceIn(0f, 1f), tween(950, easing = FastOutSlowInEasing), label = "outer")
    val i by animateFloatAsState(inner.coerceIn(0f, 1f), tween(950, easing = FastOutSlowInEasing), label = "inner")
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.minDimension
            val sw1 = w * 0.08f
            val sw2 = w * 0.062f
            val gap = w * 0.045f
            fun ring(inset: Float, stroke: Float, progress: Float, color: Color, track: Color) {
                val d = w - inset * 2
                val tl = Offset(inset, inset)
                drawArc(track, 135f, 270f, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
                if (progress > 0f) {
                    drawArc(color, 135f, 270f * progress, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            ring(sw1 / 2, sw1, o, outerColor, SW.SurfaceHigh)
            ring(sw1 + gap + sw2 / 2, sw2, i, innerColor, SW.Lavender.copy(alpha = 0.7f))
        }
        center()
    }
}

private val palette = SW.chartColors
fun categoryColor(index: Int): Color = palette[index % palette.size]

@Composable
fun CategoryBars(totals: Map<String, BigDecimal>, modifier: Modifier = Modifier) {
    val sorted = totals.entries.sortedByDescending { it.value }
    val max = sorted.firstOrNull()?.value?.toFloat()?.coerceAtLeast(1f) ?: 1f
    val sum = sorted.fold(0f) { acc, e -> acc + e.value.toFloat() }.coerceAtLeast(1f)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        sorted.forEach { e ->
            val accent = SW.categoryAccent(e.key)
            val sharePct = ((e.value.toFloat() / sum) * 100f).toInt()
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CategoryBadgeIcon(e.key, size = 36.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(e.key, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = SW.Text)
                        Text(
                            "${e.value.inr()} · $sharePct%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SW.Muted,
                        )
                    }
                    LinearMeter(e.value.toFloat() / max, accent, height = 8.dp)
                }
            }
        }
    }
}

@Composable
fun DayBars(days: List<Pair<String, BigDecimal>>, highlightLast: Boolean = true, modifier: Modifier = Modifier) {
    val max = days.maxOfOrNull { it.second.toFloat() }?.coerceAtLeast(1f) ?: 1f
    Row(
        modifier.fillMaxWidth().height(160.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEachIndexed { i, (label, v) ->
            val last = highlightLast && i == days.lastIndex
            val targetRatio = (v.toFloat() / max).coerceIn(0f, 1f)
            val animRatio by animateFloatAsState(
                targetValue = targetRatio,
                animationSpec = tween(700, delayMillis = i * 45, easing = FastOutSlowInEasing),
                label = "day_bar_$i",
            )
            Column(
                Modifier.weight(1f).fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (v.signum() > 0) {
                    Text(
                        v.inr(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (last) SW.Emerald else SW.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((96f * animRatio).coerceAtLeast(4f).dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(if (last) SW.Emerald else SW.Violet.copy(alpha = 0.72f)),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (last) SW.Text else SW.Muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Cumulative spending this month against the straight-line pace that would use exactly the whole budget. */
@Composable
fun PaceChart(cumulative: List<Float>, daysInMonth: Int, budget: Float, modifier: Modifier = Modifier) {
    val ceiling = maxOf(budget, cumulative.maxOrNull() ?: 0f, 1f) * 1.08f
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(850, easing = FastOutSlowInEasing),
        label = "pace_reveal",
    )
    Canvas(
        modifier
            .fillMaxWidth()
            .height(175.dp)
            .semantics { contentDescription = "Cumulative spending this month compared with an even pace through the budget" },
    ) {
        val w = size.width
        val h = size.height
        fun x(day: Int) = if (daysInMonth <= 1) 0f else w * (day - 1) / (daysInMonth - 1)
        fun y(v: Float) = h - h * (v / ceiling)

        // Subtle horizontal guide lines
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            drawLine(SW.OutlineSoft, Offset(0f, h * frac), Offset(w, h * frac), 2f)
        }
        drawLine(SW.Outline, Offset(0f, h), Offset(w, h), 2.5f)

        // Even budget pace line
        drawLine(
            color = SW.Violet.copy(alpha = 0.65f),
            start = Offset(x(1), y(0f)),
            end = Offset(x(daysInMonth), y(budget)),
            strokeWidth = 3.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
        )

        if (cumulative.size >= 2) {
            val count = (cumulative.size * progress).toInt().coerceAtLeast(2)
            val visible = cumulative.take(count)
            val linePath = Path()
            val fillPath = Path()
            visible.forEachIndexed { i, v ->
                val px = x(i + 1)
                val py = y(v)
                if (i == 0) {
                    linePath.moveTo(px, py)
                    fillPath.moveTo(px, h)
                    fillPath.lineTo(px, py)
                } else {
                    linePath.lineTo(px, py)
                    fillPath.lineTo(px, py)
                }
            }
            fillPath.lineTo(x(visible.size), h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(SW.Emerald.copy(alpha = 0.22f), SW.Emerald.copy(alpha = 0.0f)),
                ),
            )
            drawPath(linePath, SW.Emerald, style = Stroke(6.5f, cap = StrokeCap.Round))

            val lastIdx = visible.lastIndex
            drawCircle(Color.White, radius = 8f, center = Offset(x(lastIdx + 1), y(visible[lastIdx])))
            drawCircle(SW.Emerald, radius = 5.5f, center = Offset(x(lastIdx + 1), y(visible[lastIdx])))
        }
    }
}

@Composable
fun TxnRow(t: Txn, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val sign = if (t.kind == TxnKind.DEBIT) "-" else "+"
    val color = if (t.kind == TxnKind.DEBIT) SW.Text else SW.Emerald
    val rowModifier = modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.clip(RoundedCornerShape(14.dp)).bounceClick(onClick) else Modifier)
        .padding(vertical = 10.dp, horizontal = 2.dp)

    Row(
        rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryBadgeIcon(t.category, size = 42.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                t.merchant ?: t.category,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = SW.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t.category + " · " + t.at.format(DateTimeFormatter.ofPattern("d MMM, h:mm a")),
                    style = MaterialTheme.typography.bodySmall,
                    color = SW.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                OriginBadge(t.origin)
            }
        }
        Text(
            "$sign${t.amount.inr()}",
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun EmptyState(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = SW.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(280.dp),
        )
    }
}
