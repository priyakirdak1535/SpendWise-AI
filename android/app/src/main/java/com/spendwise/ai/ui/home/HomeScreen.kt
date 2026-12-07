package com.spendwise.ai.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.BudgetLabels
import com.spendwise.ai.core.inr
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.AiRobotAvatar
import com.spendwise.ai.ui.components.CategoryBars
import com.spendwise.ai.ui.components.Disclaimer
import com.spendwise.ai.ui.components.DualRing
import com.spendwise.ai.ui.components.EmptyState
import com.spendwise.ai.ui.components.LinearMeter
import com.spendwise.ai.ui.components.NoticeBanner
import com.spendwise.ai.ui.components.Section
import com.spendwise.ai.ui.components.StatTile
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.components.TxnRow
import com.spendwise.ai.ui.components.WalletIllustration
import com.spendwise.ai.ui.components.bounceClick
import com.spendwise.ai.ui.theme.SW
import java.math.BigDecimal
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    s: UiState,
    onSeeAllTransactions: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenCalendar: () -> Unit = {},
    onOpenBudget: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val sm = s.summary
    val outer = if (sm.availableBudget.signum() > 0) sm.totalSpent.toFloat() / sm.availableBudget.toFloat() else if (sm.totalSpent.signum() > 0) 1f else 0f
    val inner = when {
        sm.recommendedDailyAllowance.signum() > 0 -> sm.todaySpent.toFloat() / sm.recommendedDailyAllowance.toFloat()
        sm.todaySpent.signum() > 0 -> 1f
        else -> 0f
    }
    val todayOver = sm.remainingToday.signum() < 0
    val leftValue = if (todayOver) sm.remainingToday.negate() else sm.remainingToday

    val hour = LocalTime.now().hour
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
    val dateLabel = s.today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy"))

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (s.showingSample) {
            item {
                NoticeBanner("You are looking at sample data, not your own transactions. You can turn it off in Privacy & Security.")
            }
        }

        // Greeting & current date header with wallet illustration
        item {
            SwCard(
                radius = 24.dp,
                containerColor = SW.MintSoft,
                borderColor = SW.MintBorder.copy(alpha = 0.7f),
                padding = 16.dp,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(greeting, style = MaterialTheme.typography.headlineSmall, color = SW.Text)
                        Text(dateLabel, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${BudgetLabels.AVAILABLE}: ${sm.availableBudget.inr()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = SW.Emerald,
                        )
                    }
                    WalletIllustration(size = 64.dp)
                }
            }
        }

        // 2x2 Key Metrics: Available Budget, Total Spent This Month, Spent Today, Remaining Today
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = BudgetLabels.AVAILABLE,
                        value = sm.availableBudget.inr(),
                        modifier = Modifier.weight(1f),
                        valueColor = SW.Emerald,
                    )
                    StatTile(
                        label = "Spent this month",
                        value = sm.totalSpent.inr(),
                        modifier = Modifier.weight(1f),
                        valueColor = if (sm.overspent) SW.Coral else SW.Text,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = "Spent today",
                        value = sm.todaySpent.inr(),
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = if (todayOver) "Over today" else "Remaining today",
                        value = leftValue.inr(),
                        modifier = Modifier.weight(1f),
                        valueColor = if (todayOver) SW.Coral else SW.Emerald,
                    )
                }
            }
        }

        // Animated Dual-Ring Progress Hero Card
        item {
            SwCard(radius = 28.dp, raised = true) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Budget Pulse", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                        Text(
                            "${sm.percentUsed}% used",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (sm.overspent) SW.Coral else SW.Emerald,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sm.overspent) SW.CoralSoft else SW.MintSoft)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    DualRing(
                        outer = outer,
                        inner = inner,
                        outerColor = if (sm.overspent) SW.Coral else SW.Emerald,
                        innerColor = if (todayOver) SW.Coral else SW.Violet,
                        size = 204.dp,
                        description = "Month budget ${sm.percentUsed} percent used. Today ${sm.todaySpent.inr()} spent of ${sm.recommendedDailyAllowance.inr()} allowance.",
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                leftValue.inr(),
                                style = MaterialTheme.typography.displayMedium,
                                color = if (todayOver) SW.Coral else SW.Text,
                            )
                            Text(
                                if (todayOver) "over today's allowance" else "left today",
                                style = MaterialTheme.typography.bodySmall,
                                color = SW.Muted,
                            )
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Figure("Daily allowance", sm.recommendedDailyAllowance.inr())
                        Figure(BudgetLabels.REMAINING, sm.remainingBudget.inr())
                        Figure("Days left", sm.daysRemaining.toString())
                    }

                    LinearMeter(outer, if (sm.overspent) SW.Coral else SW.Emerald, height = 8.dp)

                    val proj = sm.projectedTotal
                    if (proj != null) {
                        val over = sm.projectedOvershoot ?: BigDecimal.ZERO
                        Text(
                            if (over.signum() > 0) "At this pace the month may end around ${proj.inr()}, about ${over.inr()} over budget (rough estimate)."
                            else "At this pace the month may end around ${proj.inr()}, within budget (rough estimate).",
                            style = MaterialTheme.typography.bodySmall,
                            color = SW.Muted,
                        )
                    }
                    sm.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = SW.Amber) }
                }
            }
        }

        // Quick Navigation Shortcuts
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickShortcut("Calendar", Icons.Filled.DateRange, SW.Violet, SW.Lavender, Modifier.weight(1f), onOpenCalendar)
                QuickShortcut("Budget", Icons.Filled.AccountBox, SW.Emerald, SW.MintSoft, Modifier.weight(1f), onOpenBudget)
                QuickShortcut("AI Advisor", Icons.Filled.Face, SW.Violet, SW.Lavender, Modifier.weight(1f), onOpenAssistant)
                QuickShortcut("Reports", Icons.Filled.Star, SW.Sky, SW.SkySoft, Modifier.weight(1f), onOpenReports)
            }
        }

        // Compact Spending Category Preview (top 3 categories)
        if (s.categoryTotals.isNotEmpty()) {
            item {
                Section("Top spending categories")
            }
            item {
                val topCategories = s.categoryTotals.entries
                    .sortedByDescending { it.value }
                    .take(3)
                    .associate { it.key to it.value }
                SwCard {
                    CategoryBars(topCategories)
                }
            }
        }

        // Latest 3-4 transactions
        item {
            Section("Recent transactions") {
                TextButton(onClick = onSeeAllTransactions) {
                    Text("See all", color = SW.Emerald, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            SwCard {
                val latest = s.transactions.take(4)
                if (latest.isEmpty()) {
                    EmptyState("No transactions yet. Turn on monitoring in Privacy & Security, or add one manually from the Transactions tab.")
                } else {
                    Column {
                        latest.forEachIndexed { idx, txn ->
                            TxnRow(txn, onClick = onSeeAllTransactions)
                            if (idx < latest.lastIndex) {
                                HorizontalDivider(color = SW.OutlineSoft, thickness = 1.dp)
                            }
                        }
                    }
                }
            }
        }

        // AI Financial Digest Card
        item {
            SwCard(
                radius = 24.dp,
                containerColor = SW.Lavender,
                borderColor = SW.LavenderBorder.copy(alpha = 0.7f),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AiRobotAvatar(size = 42.dp)
                        Column(Modifier.weight(1f)) {
                            Text("AI Financial Digest", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                            Text("Computed on-device from your verified figures", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                        }
                    }
                    Text(s.insight, style = MaterialTheme.typography.bodyMedium, color = SW.Text)
                    TextButton(onClick = onOpenAssistant, contentPadding = PaddingValues(0.dp)) {
                        Text("Ask AI Advisor →", color = SW.Violet, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item { Disclaimer(BudgetLabels.DISCLAIMER) }
    }
}

@Composable
private fun QuickShortcut(
    label: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(SW.Card)
            .border(1.dp, SW.Outline.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
            .bounceClick(onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = SW.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = SW.Text, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.bodySmall, color = SW.Muted, textAlign = TextAlign.Center)
    }
}
