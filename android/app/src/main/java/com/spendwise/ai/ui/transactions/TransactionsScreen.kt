package com.spendwise.ai.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.BudgetEngine
import com.spendwise.ai.core.inr
import com.spendwise.ai.core.parseMoney
import com.spendwise.ai.data.NewManualTxn
import com.spendwise.ai.domain.Categories
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.domain.TxnKind
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.CategoryBadgeIcon
import com.spendwise.ai.ui.components.EmptyState
import com.spendwise.ai.ui.components.NoticeBanner
import com.spendwise.ai.ui.components.OriginBadge
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.components.TxnRow
import com.spendwise.ai.ui.theme.SW
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(s: UiState, onAdd: (NewManualTxn) -> Unit, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf<Origin?>(null) }
    var category by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var selectedTxn by remember { mutableStateOf<Txn?>(null) }

    val origins = if (s.includeSample) BudgetEngine.DEFAULT_ORIGINS + Origin.DEMO else BudgetEngine.DEFAULT_ORIGINS
    val q = query.trim().lowercase()
    val filtered = s.transactions.filter { t ->
        (origin == null || t.origin == origin) &&
            (category == null || t.category == category) &&
            (q.isEmpty() || (t.merchant ?: "").lowercase().contains(q) || t.category.lowercase().contains(q))
    }
    val grouped = filtered.groupBy { it.at.toLocalDate() }.toSortedMap(compareByDescending { it })

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(40) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SW.Muted) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = SW.Muted)
                            }
                        }
                    },
                    placeholder = { Text("Search merchant or category", color = SW.Muted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SW.Card,
                        unfocusedContainerColor = SW.Card,
                        focusedBorderColor = SW.Emerald,
                        unfocusedBorderColor = SW.Outline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = origin == null,
                            onClick = { origin = null },
                            label = { Text("All") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SW.MintSoft,
                                selectedLabelColor = SW.Emerald,
                            ),
                        )
                    }
                    items(Origin.values().toList()) { o ->
                        FilterChip(
                            selected = origin == o,
                            onClick = { origin = if (origin == o) null else o },
                            label = { Text(o.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SW.MintSoft,
                                selectedLabelColor = SW.Emerald,
                            ),
                        )
                    }
                    item {
                        Box {
                            FilterChip(
                                selected = category != null,
                                onClick = { menu = true },
                                label = { Text(category ?: "Category") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SW.Lavender,
                                    selectedLabelColor = SW.Violet,
                                ),
                            )
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("All categories") }, onClick = { category = null; menu = false })
                                Categories.all.forEach { c ->
                                    DropdownMenuItem(text = { Text(c) }, onClick = { category = c; menu = false })
                                }
                            }
                        }
                    }
                }
            }
            if (s.showingSample) {
                item {
                    NoticeBanner("Sample transactions are shown and labelled \"Sample\". Manual and detected ones carry their own label.")
                }
            }
            if (filtered.isEmpty()) {
                item {
                    SwCard {
                        EmptyState(
                            if (s.transactions.isEmpty()) "No transactions yet. Monitoring only sees new payment notifications after you allow it; it cannot import past bank history. You can also add one manually with the + button."
                            else "Nothing matches these filters.",
                        )
                    }
                }
            }
            grouped.forEach { (day, list) ->
                val dayTotal = BudgetEngine.totalSpending(list, day, day, origins)
                item(key = "h-$day") { DayHeader(day, dayTotal, s.today) }
                item(key = "c-$day") {
                    SwCard(radius = 22.dp, padding = 14.dp) {
                        Column {
                            list.forEachIndexed { idx, txn ->
                                TxnRow(txn, onClick = { selectedTxn = txn })
                                if (idx < list.lastIndex) {
                                    HorizontalDivider(color = SW.OutlineSoft, thickness = 1.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { adding = true },
            containerColor = SW.Emerald,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add a transaction manually")
        }
    }

    if (adding) {
        AddDialog(onDismiss = { adding = false }, onConfirm = { onAdd(it); adding = false })
    }

    selectedTxn?.let { txn ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sign = if (txn.kind == TxnKind.DEBIT) "-" else "+"
        ModalBottomSheet(
            onDismissRequest = { selectedTxn = null },
            sheetState = sheetState,
            containerColor = SW.Background,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CategoryBadgeIcon(txn.category, size = 52.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(txn.merchant ?: txn.category, style = MaterialTheme.typography.titleLarge, color = SW.Text)
                        OriginBadge(txn.origin)
                    }
                    Text(
                        "$sign${txn.amount.inr()}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (txn.kind == TxnKind.DEBIT) SW.Text else SW.Emerald,
                        fontWeight = FontWeight.Bold,
                    )
                }

                SwCard(radius = 20.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        DetailRow("Category", txn.category)
                        HorizontalDivider(color = SW.OutlineSoft)
                        DetailRow("Type", txn.kind.name.lowercase().replaceFirstChar { it.uppercase() })
                        HorizontalDivider(color = SW.OutlineSoft)
                        DetailRow("Date & Time", txn.at.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy · h:mm a")))
                        if (!txn.sourceApp.isNullOrBlank()) {
                            HorizontalDivider(color = SW.OutlineSoft)
                            DetailRow("Source App", txn.sourceApp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SW.Muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = SW.Text)
    }
}

@Composable
private fun DayHeader(day: LocalDate, total: BigDecimal, today: LocalDate) {
    val label = when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = SW.Muted)
        if (total.signum() > 0) {
            Text(total.inr(), style = MaterialTheme.typography.labelMedium, color = SW.Muted)
        }
    }
}

@Composable
private fun AddDialog(onDismiss: () -> Unit, onConfirm: (NewManualTxn) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(Categories.all.last()) }
    var yesterday by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }

    val parsed = parseMoney(amount, allowZero = false)
    val amountError = showErrors && parsed == null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SW.Card,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Add a transaction", color = SW.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Entered by you, so it is labelled \"Manual\".", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(12) },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    isError = amountError,
                    supportingText = { if (amountError) Text("Enter an amount greater than zero") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it.filter { c -> !c.isISOControl() }.take(40) },
                    label = { Text("Merchant (optional)") },
                    singleLine = true,
                )
                Box {
                    TextButton(onClick = { menu = true }) {
                        Text("Category: $category", color = SW.Emerald, fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        Categories.all.forEach { c ->
                            DropdownMenuItem(text = { Text(c) }, onClick = { category = c; menu = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !yesterday,
                        onClick = { yesterday = false },
                        label = { Text("Today") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SW.MintSoft, selectedLabelColor = SW.Emerald),
                    )
                    FilterChip(
                        selected = yesterday,
                        onClick = { yesterday = true },
                        label = { Text("Yesterday") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SW.MintSoft, selectedLabelColor = SW.Emerald),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = parsed
                if (v == null) showErrors = true
                else {
                    val day = if (yesterday) LocalDate.now().minusDays(1) else LocalDate.now()
                    val time = if (yesterday) LocalTime.NOON else LocalTime.now().withNano(0)
                    onConfirm(NewManualTxn(v, merchant.trim().ifEmpty { null }, category, LocalDateTime.of(day, time)))
                }
            }) { Text("Save", color = SW.Emerald, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = SW.Muted) } },
    )
}
