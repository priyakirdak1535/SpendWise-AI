package com.spendwise.ai.ui.reports

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.BudgetLabels
import com.spendwise.ai.core.inr
import com.spendwise.ai.reports.OnDevicePdfGenerator
import com.spendwise.ai.reports.ReportData
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.CategoryBars
import com.spendwise.ai.ui.components.CelebrationIllustration
import com.spendwise.ai.ui.components.Disclaimer
import com.spendwise.ai.ui.components.LinearMeter
import com.spendwise.ai.ui.components.Section
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.theme.SW
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ReportPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

@Composable
fun ReportsScreen(
    state: UiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedPeriod by remember { mutableStateOf(ReportPeriod.MONTHLY) }
    var exportStatus by remember { mutableStateOf<String?>(null) }

    val sm = state.summary
    val currentMonth = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM")) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + Export Button
        item {
            SwCard(
                radius = 24.dp,
                containerColor = SW.Lavender,
                borderColor = SW.LavenderBorder,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Spending Statements", style = MaterialTheme.typography.titleLarge, color = SW.Text)
                            Text("Period: $currentMonth · Generated 100% on-device", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                        }
                    }
                    Button(
                        onClick = {
                            try {
                                val outputDir = File(context.cacheDir, "reports").apply { mkdirs() }
                                val outputFile = File(outputDir, "SpendWise_Report_$currentMonth.pdf")
                                val reportData = ReportData(
                                    month = currentMonth,
                                    income = state.profile.monthlyIncome,
                                    fixedExpenses = state.profile.fixedExpenses,
                                    savingsTarget = state.profile.savingsTarget,
                                    totalSpent = sm.totalSpent,
                                    categoryTotals = emptyMap(), // aggregated from transactions
                                    projectedTotal = sm.projectedTotal,
                                )
                                OnDevicePdfGenerator.generateMonthlyPdf(reportData, outputFile)
                                exportStatus = "PDF saved to ${outputFile.name}"
                                Toast.makeText(context, "Exported: ${outputFile.name}", Toast.LENGTH_LONG).show()
                            } catch (e: Exception) {
                                exportStatus = "Export failed: ${e.message}"
                                Toast.makeText(context, "Export error: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SW.Emerald, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Export Monthly PDF", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item {
            AnimatedVisibility(visible = exportStatus != null, enter = fadeIn(), exit = fadeOut()) {
                exportStatus?.let { status ->
                    SwCard(containerColor = SW.MintSoft, borderColor = SW.MintBorder, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CelebrationIllustration(size = 32.dp)
                            Text(status, style = MaterialTheme.typography.bodyMedium, color = SW.Emerald, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // Period Selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReportPeriod.values().forEach { period ->
                    FilterChip(
                        selected = period == selectedPeriod,
                        onClick = { selectedPeriod = period },
                        label = { Text(period.label) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SW.MintSoft,
                            selectedLabelColor = SW.Emerald,
                        ),
                    )
                }
            }
        }

        // Document Preview Card
        item {
            SwCard(raised = true, radius = 24.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Report Preview (${selectedPeriod.label})", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                        Text("${sm.percentUsed}% used", style = MaterialTheme.typography.labelMedium, color = if (sm.overspent) SW.Coral else SW.Emerald)
                    }
                    HorizontalDivider(color = SW.OutlineSoft)
                    ReportRow("Monthly income", state.profile.monthlyIncome.inr(), SW.Text)
                    ReportRow("Fixed expenses", state.profile.fixedExpenses.inr(), SW.Muted)
                    ReportRow("Savings target", state.profile.savingsTarget.inr(), SW.Muted)
                    HorizontalDivider(color = SW.OutlineSoft)
                    ReportRow(BudgetLabels.AVAILABLE, sm.availableBudget.inr(), SW.Emerald)
                    ReportRow("Total spending", sm.totalSpent.inr(), if (sm.overspent) SW.Coral else SW.Text)
                    ReportRow(BudgetLabels.REMAINING, sm.remainingBudget.inr(), if (sm.overspent) SW.Coral else SW.Emerald)
                    LinearMeter(
                        progress = if (sm.availableBudget.signum() > 0) sm.totalSpent.toFloat() / sm.availableBudget.toFloat() else 0f,
                        color = if (sm.overspent) SW.Coral else SW.Emerald,
                    )
                }
            }
        }

        if (state.categoryTotals.isNotEmpty()) {
            item { Section("Category Summary") }
            item {
                SwCard {
                    CategoryBars(state.categoryTotals)
                }
            }
        }

        // Forecast Section
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Month-End Forecast", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                    val proj = sm.projectedTotal
                    if (proj != null) {
                        Text("Projected month total: ${proj.inr()}", style = MaterialTheme.typography.titleLarge, color = if ((sm.projectedOvershoot ?: java.math.BigDecimal.ZERO).signum() > 0) SW.Coral else SW.Emerald)
                        Text(
                            "Rough run-rate estimate based on your variable spending pattern. Rent and fixed obligations excluded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SW.Muted,
                        )
                    } else {
                        Text("Need at least 3 days of activity to calculate forecast.", style = MaterialTheme.typography.bodyMedium, color = SW.Muted)
                    }
                }
            }
        }

        item {
            Disclaimer("Generated completely on-device. No personal transactions or merchants are uploaded.")
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String, valueColor: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SW.Muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}
