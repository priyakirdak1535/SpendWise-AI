package com.spendwise.ai.ui.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.BudgetEngine
import com.spendwise.ai.core.UnusualSpending
import com.spendwise.ai.core.inr
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.CategoryBars
import com.spendwise.ai.ui.components.DayBars
import com.spendwise.ai.ui.components.Disclaimer
import com.spendwise.ai.ui.components.EmptyState
import com.spendwise.ai.ui.components.PaceChart
import com.spendwise.ai.ui.components.Section
import com.spendwise.ai.ui.components.StatTile
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.components.TxnRow
import com.spendwise.ai.ui.theme.SW
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private enum class Period(val label: String) { DAY("Today"), WEEK("7 days"), MONTH("This month") }

@Composable
fun AnalyticsScreen(
    s: UiState,
    onOpenReports: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var period by remember { mutableStateOf(Period.MONTH) }
    val origins = if (s.includeSample) BudgetEngine.DEFAULT_ORIGINS + Origin.DEMO else BudgetEngine.DEFAULT_ORIGINS
    val today = s.today
    val from = when (period) {
        Period.DAY -> today
        Period.WEEK -> today.minusDays(6)
        Period.MONTH -> YearMonth.from(today).atDay(1)
    }
    val total = BudgetEngine.totalSpending(s.transactions, from, today, origins)
    val cats = BudgetEngine.categoryTotals(s.transactions, from, today, origins)
    val daysCount = (today.toEpochDay() - from.toEpochDay() + 1).toInt()
    val avg = if (daysCount > 0) total.divide(BigDecimal(daysCount), 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
    val sm = s.summary

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Period.values().forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SW.MintSoft,
                            selectedLabelColor = SW.Emerald,
                        ),
                    )
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Spent (${period.label})", total.inr(), Modifier.weight(1f), valueColor = SW.Text)
                StatTile("Average per day", avg.inr(), Modifier.weight(1f), valueColor = SW.Emerald)
            }
        }

        item {
            SwCard(raised = true) {
                AnimatedContent(
                    targetState = period,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                    label = "analytics_chart",
                ) { activePeriod ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (activePeriod) {
                            Period.DAY -> {
                                Text("Today's breakdown", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                                if (cats.isEmpty()) {
                                    EmptyState("No spending recorded today yet.")
                                } else {
                                    CategoryBars(cats)
                                }
                            }
                            Period.WEEK -> {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Daily spending, last 7 days", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                                    LegendChip("Today", SW.Emerald)
                                }
                                DayBars(s.last7Days.map { (d, v) -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) to v })
                            }
                            Period.MONTH -> {
                                Text("Spending pace this month", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                                var running = 0f
                                val cumulative = s.dailyTotals.map { running += it.toFloat(); running }
                                PaceChart(cumulative, YearMonth.from(today).lengthOfMonth(), sm.availableBudget.toFloat().coerceAtLeast(0f))
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    LegendChip("Actual spend", SW.Emerald)
                                    LegendChip("Even budget pace", SW.Violet)
                                }
                                Text(
                                    "Green shows cumulative spending so far. The dashed line is an even pace through your available budget.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SW.Muted,
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Section("Category breakdown") }
        item {
            SwCard {
                if (cats.isEmpty()) EmptyState("No spending in this period yet.") else CategoryBars(cats)
            }
        }

        item { Section("Unusual spending") }
        item {
            SwCard(
                containerColor = if (s.unusual.isEmpty()) SW.Card else SW.AmberSoft.copy(alpha = 0.35f),
                borderColor = if (s.unusual.isEmpty()) SW.Outline.copy(alpha = 0.75f) else SW.AmberBorder,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (s.unusual.isEmpty()) {
                        Text(
                            "Nothing unusual in the last 7 days. A category needs at least 8 earlier transactions before this check can judge it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SW.Muted,
                        )
                    } else {
                        s.unusual.forEachIndexed { idx, a ->
                            TxnRow(a.txn)
                            a.reasons.forEach { reason ->
                                Text(
                                    "Why: $reason",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SW.Amber,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SW.AmberSoft)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                            if (idx < s.unusual.lastIndex) {
                                HorizontalDivider(color = SW.OutlineSoft)
                            }
                        }
                    }
                    Text(UnusualSpending.DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                }
            }
        }

        item { Section("Month-end forecast") }
        item {
            val proj = sm.projectedTotal
            val over = sm.projectedOvershoot ?: BigDecimal.ZERO
            SwCard(
                containerColor = when {
                    proj == null -> SW.Card
                    over.signum() > 0 -> SW.CoralSoft.copy(alpha = 0.5f)
                    else -> SW.MintSoft.copy(alpha = 0.6f)
                },
                borderColor = when {
                    proj == null -> SW.Outline.copy(alpha = 0.75f)
                    over.signum() > 0 -> SW.CoralBorder
                    else -> SW.MintBorder
                },
            ) {
                if (proj == null) {
                    Text(
                        "Not enough days of data for a forecast yet. It needs at least three completed days this month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SW.Muted,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            proj.inr(),
                            style = MaterialTheme.typography.displayMedium,
                            color = if (over.signum() > 0) SW.Coral else SW.Emerald,
                        )
                        Text(
                            if (over.signum() > 0) "Projected month total, about ${over.inr()} above your ${sm.availableBudget.inr()} budget."
                            else "Projected month total, within your ${sm.availableBudget.inr()} budget.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SW.Text,
                        )
                        Text(
                            "A simple estimate that repeats your average daily spending so far. Real spending can differ.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SW.Muted,
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenReports,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("View Detailed Reports & Export PDF", color = SW.Emerald, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Disclaimer("Analytics use only transactions this app detected or you added" + if (s.showingSample) ", plus the sample data you chose to show." else ".")
        }
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
    }
}
