package com.spendwise.ai.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendwise.ai.core.BudgetEngine
import com.spendwise.ai.core.BudgetLabels
import com.spendwise.ai.core.inr
import com.spendwise.ai.domain.Origin
import com.spendwise.ai.domain.Txn
import com.spendwise.ai.ui.UiState
import com.spendwise.ai.ui.components.CategoryBars
import com.spendwise.ai.ui.components.EmptyCalendarIllustration
import com.spendwise.ai.ui.components.NoticeBanner
import com.spendwise.ai.ui.components.StatTile
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.components.TxnRow
import com.spendwise.ai.ui.theme.SW
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private enum class CalendarViewMode(val label: String) {
    MONTHLY("Monthly"),
    WEEKLY("Weekly"),
}

private enum class SpendStatus { NONE, WITHIN, APPROACHING, EXCEEDED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(s: UiState, modifier: Modifier = Modifier) {
    val origins = if (s.includeSample) BudgetEngine.DEFAULT_ORIGINS + Origin.DEMO else BudgetEngine.DEFAULT_ORIGINS
    var currentMonth by remember { mutableStateOf(YearMonth.from(s.today)) }
    var selectedDate by remember { mutableStateOf(s.today) }
    var viewMode by remember { mutableStateOf(CalendarViewMode.MONTHLY) }
    var showDaySheet by remember { mutableStateOf(false) }

    val dailyAllowance = s.summary.recommendedDailyAllowance

    // Index existing transactions by date without modifying any financial formulas.
    val txnsByDate: Map<LocalDate, List<Txn>> = remember(s.transactions) {
        s.transactions.groupBy { it.at.toLocalDate() }
    }

    fun daySpent(date: LocalDate): BigDecimal =
        BudgetEngine.totalSpending(txnsByDate[date].orEmpty(), date, date, origins)

    fun dayStatus(spent: BigDecimal): SpendStatus {
        if (spent.signum() <= 0) return SpendStatus.NONE
        if (dailyAllowance.signum() <= 0) return SpendStatus.EXCEEDED
        return when {
            spent > dailyAllowance -> SpendStatus.EXCEEDED
            spent >= dailyAllowance.multiply(BigDecimal("0.80")) -> SpendStatus.APPROACHING
            else -> SpendStatus.WITHIN
        }
    }

    val monthStart = currentMonth.atDay(1)
    val monthEnd = currentMonth.atEndOfMonth()
    val monthTotal = BudgetEngine.totalSpending(s.transactions, monthStart, monthEnd, origins)
    val monthTxnCount = (1..currentMonth.lengthOfMonth()).sumOf { day ->
        txnsByDate[currentMonth.atDay(day)].orEmpty().size
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (s.showingSample) {
            item {
                NoticeBanner("Showing sample transactions alongside your entries. Manage sample data in Privacy & Security.")
            }
        }

        // Month Header + Controls + View Selector
        item {
            SwCard(padding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                                style = MaterialTheme.typography.titleLarge,
                                color = SW.Text,
                            )
                            Text(
                                "${monthTotal.inr()} spent · $monthTxnCount transactions",
                                style = MaterialTheme.typography.bodySmall,
                                color = SW.Muted,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    currentMonth = YearMonth.from(s.today)
                                    selectedDate = s.today
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text("Today", color = SW.Emerald, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(
                                onClick = {
                                    if (viewMode == CalendarViewMode.MONTHLY) {
                                        currentMonth = currentMonth.minusMonths(1)
                                    } else {
                                        selectedDate = selectedDate.minusWeeks(1)
                                        currentMonth = YearMonth.from(selectedDate)
                                    }
                                },
                                modifier = Modifier.size(36.dp).clip(CircleShape).background(SW.SurfaceHigh),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous", tint = SW.Text)
                            }
                            IconButton(
                                onClick = {
                                    if (viewMode == CalendarViewMode.MONTHLY) {
                                        currentMonth = currentMonth.plusMonths(1)
                                    } else {
                                        selectedDate = selectedDate.plusWeeks(1)
                                        currentMonth = YearMonth.from(selectedDate)
                                    }
                                },
                                modifier = Modifier.size(36.dp).clip(CircleShape).background(SW.SurfaceHigh),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next", tint = SW.Text)
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CalendarViewMode.values().forEach { mode ->
                                FilterChip(
                                    selected = viewMode == mode,
                                    onClick = { viewMode = mode },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SW.MintSoft,
                                        selectedLabelColor = SW.Emerald,
                                    ),
                                )
                            }
                        }
                        Text(
                            "Limit: ${dailyAllowance.inr()}/d",
                            style = MaterialTheme.typography.labelMedium,
                            color = SW.Muted,
                        )
                    }
                }
            }
        }

        // Calendar Grid Card
        item {
            SwCard(padding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Seven-column weekday header (Mon .. Sun)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { dayName ->
                            Text(
                                dayName,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = SW.Muted,
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = Triple(viewMode, currentMonth, selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))),
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                        label = "calendar_grid",
                    ) { (mode, ym, weekStart) ->
                        if (mode == CalendarViewMode.MONTHLY) {
                            val firstDay = ym.atDay(1)
                            val leadingEmpty = firstDay.dayOfWeek.value - 1 // Monday = 1 -> 0 offset
                            val daysInMonth = ym.lengthOfMonth()
                            val totalSlots = leadingEmpty + daysInMonth
                            val rows = (totalSlots + 6) / 7

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (row in 0 until rows) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        for (col in 0 until 7) {
                                            val index = row * 7 + col
                                            val dayNum = index - leadingEmpty + 1
                                            if (dayNum in 1..daysInMonth) {
                                                val date = ym.atDay(dayNum)
                                                val spent = daySpent(date)
                                                val hasTxns = txnsByDate[date].orEmpty().isNotEmpty()
                                                CalendarDayCell(
                                                    date = date,
                                                    spent = spent,
                                                    hasTxns = hasTxns,
                                                    status = dayStatus(spent),
                                                    isSelected = date == selectedDate,
                                                    isToday = date == s.today,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        selectedDate = date
                                                        showDaySheet = true
                                                    },
                                                )
                                            } else {
                                                Spacer(Modifier.weight(1f).height(58.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Weekly 7-column strip
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (offset in 0 until 7) {
                                    val date = weekStart.plusDays(offset.toLong())
                                    val spent = daySpent(date)
                                    val hasTxns = txnsByDate[date].orEmpty().isNotEmpty()
                                    CalendarDayCell(
                                        date = date,
                                        spent = spent,
                                        hasTxns = hasTxns,
                                        status = dayStatus(spent),
                                        isSelected = date == selectedDate,
                                        isToday = date == s.today,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            selectedDate = date
                                            showDaySheet = true
                                        },
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = SW.OutlineSoft, thickness = 1.dp)

                    // Allowance Status Legend
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDot("Within limit", SW.Emerald)
                        LegendDot("Approaching", SW.Amber)
                        LegendDot("Exceeded", SW.Coral)
                    }
                }
            }
        }

        // Inline Selected Day Preview Card (quick glance before tapping to open full bottom sheet)
        item {
            val dayTxns = txnsByDate[selectedDate].orEmpty()
            val spent = daySpent(selectedDate)
            val remaining = dailyAllowance.subtract(spent)
            SwCard(
                modifier = Modifier.clickable { showDaySheet = true },
                radius = 22.dp,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(
                                selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy")),
                                style = MaterialTheme.typography.titleMedium,
                                color = SW.Text,
                            )
                            Text(
                                "${dayTxns.size} transaction${if (dayTxns.size == 1) "" else "s"} · Tap for full breakdown",
                                style = MaterialTheme.typography.bodySmall,
                                color = SW.Muted,
                            )
                        }
                        Text(
                            spent.inr(),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (remaining.signum() < 0) SW.Coral else SW.Emerald,
                        )
                    }
                    if (dayTxns.isEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            EmptyCalendarIllustration(size = 48.dp)
                            Text("No transactions recorded for this date.", style = MaterialTheme.typography.bodySmall, color = SW.Muted)
                        }
                    } else {
                        dayTxns.take(2).forEach { TxnRow(it, onClick = { showDaySheet = true }) }
                    }
                }
            }
        }
    }

    if (showDaySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val dayTxns = txnsByDate[selectedDate].orEmpty()
        val spent = daySpent(selectedDate)
        val remaining = dailyAllowance.subtract(spent)
        val dayCategories = BudgetEngine.categoryTotals(dayTxns, selectedDate, selectedDate, origins)

        ModalBottomSheet(
            onDismissRequest = { showDaySheet = false },
            sheetState = sheetState,
            containerColor = SW.Background,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            LazyColumn(
                Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")),
                                style = MaterialTheme.typography.titleLarge,
                                color = SW.Text,
                            )
                            Text(
                                "${dayTxns.size} transaction${if (dayTxns.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SW.Muted,
                            )
                        }
                        if (selectedDate == s.today) {
                            Text(
                                "Today",
                                style = MaterialTheme.typography.labelMedium,
                                color = SW.Emerald,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SW.MintSoft)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile("Total spent", spent.inr(), Modifier.weight(1f))
                            StatTile("Transactions", dayTxns.size.toString(), Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile(BudgetLabels.DAILY, dailyAllowance.inr(), Modifier.weight(1f))
                            StatTile(
                                label = if (remaining.signum() < 0) "Over allowance" else "Remaining allowance",
                                value = (if (remaining.signum() < 0) remaining.negate() else remaining).inr(),
                                modifier = Modifier.weight(1f),
                                valueColor = if (remaining.signum() < 0) SW.Coral else SW.Emerald,
                            )
                        }
                    }
                }

                if (dayTxns.isEmpty()) {
                    item {
                        SwCard {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                EmptyCalendarIllustration(size = 84.dp)
                                Text("No spending on this date", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                                Text(
                                    "There are no detected or manual transactions logged for ${selectedDate.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SW.Muted,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    if (dayCategories.isNotEmpty()) {
                        item {
                            SwCard {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Category breakdown", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                                    CategoryBars(dayCategories)
                                }
                            }
                        }
                    }
                    item {
                        SwCard {
                            Column {
                                Text(
                                    "Transactions",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SW.Text,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                                dayTxns.forEachIndexed { idx, txn ->
                                    TxnRow(txn)
                                    if (idx < dayTxns.lastIndex) {
                                        HorizontalDivider(color = SW.OutlineSoft, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    spent: BigDecimal,
    hasTxns: Boolean,
    status: SpendStatus,
    isSelected: Boolean,
    isToday: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.03f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cell_scale",
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isSelected -> SW.Lavender
            isToday -> SW.MintSoft
            status == SpendStatus.EXCEEDED -> SW.CoralSoft.copy(alpha = 0.55f)
            status == SpendStatus.APPROACHING -> SW.AmberSoft.copy(alpha = 0.55f)
            status == SpendStatus.WITHIN -> SW.MintSoft.copy(alpha = 0.55f)
            else -> SW.Background
        },
        animationSpec = tween(220),
        label = "cell_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> SW.Violet
            isToday -> SW.Emerald
            else -> SW.OutlineSoft
        },
        animationSpec = tween(220),
        label = "cell_border",
    )
    val indicatorColor = when (status) {
        SpendStatus.WITHIN -> SW.Emerald
        SpendStatus.APPROACHING -> SW.Amber
        SpendStatus.EXCEEDED -> SW.Coral
        SpendStatus.NONE -> if (hasTxns) SW.Sky else Color.Transparent
    }

    Column(
        modifier = modifier
            .scale(scale)
            .height(60.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(if (isSelected || isToday) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isSelected -> SW.Violet
                    isToday -> SW.Emerald
                    else -> SW.Text
                },
            )
            if (indicatorColor != Color.Transparent) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(indicatorColor))
            }
        }

        if (spent.signum() > 0) {
            Text(
                compactInr(spent),
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = when (status) {
                    SpendStatus.EXCEEDED -> SW.Coral
                    SpendStatus.APPROACHING -> SW.Amber
                    else -> SW.Emerald
                },
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        } else {
            Spacer(Modifier.height(11.dp))
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = SW.Muted)
    }
}

private fun compactInr(amount: BigDecimal): String {
    val v = amount.toDouble()
    return when {
        v >= 100000.0 -> String.format("₹%.1fL", v / 100000.0)
        v >= 1000.0 -> String.format("₹%.1fk", v / 1000.0)
        else -> amount.inr()
    }
}
