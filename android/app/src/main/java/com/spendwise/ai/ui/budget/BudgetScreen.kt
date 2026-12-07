package com.spendwise.ai.ui.budget

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.BudgetEngine
import com.spendwise.ai.core.BudgetLabels
import com.spendwise.ai.core.inr
import com.spendwise.ai.core.parseMoney
import com.spendwise.ai.domain.BudgetMethod
import com.spendwise.ai.domain.BudgetProfile
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.CelebrationIllustration
import com.spendwise.ai.ui.components.Disclaimer
import com.spendwise.ai.ui.components.SavingsJarIllustration
import com.spendwise.ai.ui.components.Section
import com.spendwise.ai.ui.components.StatTile
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.theme.SW

@Composable
fun BudgetScreen(s: UiState, onSave: (BudgetProfile) -> Unit, modifier: Modifier = Modifier) {
    val p = s.profile
    var income by remember(p) { mutableStateOf(p.monthlyIncome.toPlainString()) }
    var fixed by remember(p) { mutableStateOf(p.fixedExpenses.toPlainString()) }
    var savings by remember(p) { mutableStateOf(p.savingsTarget.toPlainString()) }
    var method by remember(p) { mutableStateOf(p.method) }
    var saved by remember { mutableStateOf(false) }

    val inc = parseMoney(income)
    val fx = parseMoney(fixed)
    val sv = parseMoney(savings)
    val valid = inc != null && fx != null && sv != null
    val preview = if (valid) BudgetEngine.availableMonthlyBudget(inc!!, fx!!, sv!!) else null
    val sm = s.summary

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Goal Header with Savings Jar Illustration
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
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SavingsJarIllustration(size = 62.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Monthly Budget Plan", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                        Text(
                            "Set your income, fixed commitments, and savings goal. Everything stays encrypted on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SW.Muted,
                        )
                    }
                    if (preview != null && preview.signum() >= 0 && sv != null && sv.signum() > 0) {
                        CelebrationIllustration(size = 36.dp)
                    }
                }
            }
        }

        // Inputs Card
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Your monthly numbers", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                    MoneyField("Monthly income (₹)", income, inc == null) { income = it; saved = false }
                    MoneyField("Fixed expenses: rent, EMIs, bills (₹)", fixed, fx == null) { fixed = it; saved = false }
                    MoneyField("Savings target (₹)", savings, sv == null) { savings = it; saved = false }
                    Text("Amounts stay on this phone.", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                }
            }
        }

        // Method Selector Card
        item {
            SwCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Budget method", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BudgetMethod.values().forEach { m ->
                            FilterChip(
                                selected = method == m,
                                onClick = { method = m; saved = false },
                                label = { Text(m.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SW.Lavender,
                                    selectedLabelColor = SW.Violet,
                                ),
                            )
                        }
                    }
                    Text(method.explanation, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                }
            }
        }

        // Live Available Spending Budget Card
        item {
            val isNegative = preview != null && preview.signum() < 0
            SwCard(
                raised = true,
                containerColor = if (isNegative) SW.CoralSoft else SW.MintSoft,
                borderColor = if (isNegative) SW.CoralBorder else SW.MintBorder,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(BudgetLabels.AVAILABLE, style = MaterialTheme.typography.labelLarge, color = SW.Muted)
                    Text(
                        preview?.inr() ?: "-",
                        style = MaterialTheme.typography.displayMedium,
                        color = if (isNegative) SW.Coral else SW.Emerald,
                    )
                    Text("Monthly income − fixed expenses − savings target", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                    if (isNegative) {
                        Text("Fixed expenses plus savings target are higher than income.", style = MaterialTheme.typography.bodySmall, color = SW.Coral)
                    }
                }
            }
        }

        item {
            Button(
                onClick = { onSave(BudgetProfile(inc!!, fx!!, sv!!, method)); saved = true },
                enabled = valid,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SW.Emerald, contentColor = Color.White),
            ) {
                AnimatedContent(targetState = saved, label = "save_budget") { isSaved ->
                    Text(
                        if (isSaved) "✓ Budget Saved" else "Save budget",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        item { Section("Where you stand this month") }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    BudgetLabels.REMAINING,
                    sm.remainingBudget.inr(),
                    Modifier.weight(1f),
                    if (sm.overspent) SW.Coral else SW.Emerald,
                )
                StatTile(BudgetLabels.DAILY, sm.recommendedDailyAllowance.inr(), Modifier.weight(1f))
            }
        }
        if (sm.warnings.isNotEmpty()) {
            item {
                SwCard(containerColor = SW.AmberSoft, borderColor = SW.AmberBorder) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sm.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = SW.Amber) }
                    }
                }
            }
        }
        item { Disclaimer(BudgetLabels.DISCLAIMER) }
    }
}

@Composable
private fun MoneyField(label: String, value: String, error: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(14)) },
        label = { Text(label) },
        singleLine = true,
        isError = error,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
        supportingText = { if (error) Text("Enter a valid amount (0 or more)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SW.Emerald,
            unfocusedBorderColor = SW.Outline,
            focusedLabelColor = SW.Emerald,
        ),
    )
}
