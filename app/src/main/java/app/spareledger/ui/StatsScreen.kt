package app.spareledger.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.spareledger.data.Category
import app.spareledger.data.DateSpan
import app.spareledger.data.LedgerSnapshot
import app.spareledger.data.Money
import app.spareledger.data.PeriodTotals
import app.spareledger.data.SpendingPoint
import app.spareledger.data.balances
import app.spareledger.data.periodTotals
import app.spareledger.data.spendingTrend
import app.spareledger.data.supportedYears
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private enum class StatsRange(val label: String) {
    MONTH("By month"), TODAY("Today"), WEEK("Last 7 days"), THIRTY("Last 30 days"), CUSTOM("Custom range"),
}

private data class CategoryAmount(val category: Category, val minor: Long)

@Composable
internal fun StatsScreen(
    data: LedgerSnapshot,
    today: LocalDate,
    month: YearMonth,
    money: Money,
    onMonth: (YearMonth) -> Unit,
    onCategory: (Long, DateSpan) -> Unit,
    onAccounts: () -> Unit,
) {
    var range by rememberSaveable { mutableStateOf(StatsRange.MONTH) }
    var customSpan by rememberSaveable { mutableStateOf<DateSpan?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val day = today.toEpochDay()
    val monthSpan = DateSpan(month.atDay(1).toEpochDay(), minOf(month.atEndOfMonth(), today).toEpochDay())
    val span = when (range) {
        StatsRange.MONTH -> monthSpan
        StatsRange.TODAY -> DateSpan(day, day)
        StatsRange.WEEK -> DateSpan(day - 6, day)
        StatsRange.THIRTY -> DateSpan(day - 29, day)
        StatsRange.CUSTOM -> customSpan?.let { DateSpan(minOf(it.first, day), minOf(it.last, day)) } ?: monthSpan
    }
    val totals = remember(data, span) { data.periodTotals(span) }
    val ranked = remember(data, totals) {
        totals.categories.mapNotNull { (id, value) ->
            data.categoriesById[id]?.takeIf { value != 0L }?.let { CategoryAmount(it, value) }
        }.sortedWith(compareByDescending<CategoryAmount> { it.minor }.thenBy { it.category.name })
    }
    val trend = remember(data, span) { data.spendingTrend(span) }
    val balances = remember(data, today) { data.balances(today) }
    val currentMonth = YearMonth.from(today)
    val choices = remember(data, currentMonth) { availableMonths(data, currentMonth) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = screenWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = screenGutter, end = screenGutter, top = 6.dp, bottom = bottomSpace),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (range == StatsRange.MONTH) "Period" else spanLabel(span), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Box {
                            TextButton(onClick = { menu = true }) {
                                Text(range.label)
                                Icon(Icons.Outlined.ExpandMore, null, Modifier.padding(start = 3.dp).size(18.dp))
                            }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                StatsRange.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            menu = false
                                            if (option == StatsRange.CUSTOM) choosing = true else range = option
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (range == StatsRange.MONTH) MonthControl(month, choices, onMonth)
                }
            }
            item { StatsTotals(totals, money) }
            item {
                Column {
                    SectionTitle("Top spending categories")
                    if (ranked.isEmpty()) {
                        EmptyPanel(Icons.Outlined.PieChart, "No category spending in this period")
                    } else {
                        CategoryBreakdown(ranked, money) { onCategory(it, span) }
                    }
                }
            }
            if (trend.size > 1 && trend.any { it.minor != 0L }) {
                item {
                    Column {
                        SectionTitle("Spending over time")
                        SpendingChart(trend, money)
                    }
                }
            }
            if (data.activeAccounts.isNotEmpty()) {
                item {
                    Column {
                        SectionTitle("Current account balances", "View accounts", onAccounts)
                        Panel {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                data.activeAccounts.take(4).forEach { account ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(account.kind.icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(account.name, Modifier.weight(1.15f), style = MaterialTheme.typography.bodyMedium)
                                        val amount = balances.getValue(account.id)
                                        AmountText(
                                            money.format(amount), Modifier.weight(1f), alignment = TextAlign.End,
                                            color = if (amount < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (choosing) {
        StatsRangeDialog(customSpan ?: span, day, { choosing = false }) {
            customSpan = it
            range = StatsRange.CUSTOM
            choosing = false
        }
    }
}

@Composable
private fun StatsTotals(totals: PeriodTotals, money: Money) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.primaryContainer, shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Total spent", color = colors.onPrimaryContainer, style = MaterialTheme.typography.titleSmall)
            AmountText(
                money.format(totals.spent), Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.displayLarge, color = colors.onPrimaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatMetric("Income", money.format(totals.income), Modifier.weight(1f))
                StatMetric("Income minus spending", money.format(totals.net, signed = true), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatMetric(label: String, value: String, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = ink, style = MaterialTheme.typography.bodySmall)
        AmountText(value, Modifier.fillMaxWidth(), color = ink, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun CategoryBreakdown(ranked: List<CategoryAmount>, money: Money, onClick: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val palette = listOf(colors.primary, Color(0xFF168E93), Color(0xFF8E69D4), Color(0xFFCB7538), Color(0xFF8974A6))
    val positive = ranked.takeWhile { it.minor > 0 }
    val total = positive.sumOf { it.minor }
    val top = positive.firstOrNull()
    Panel {
        Column {
            if (top != null) {
                val slices = positive.take(palette.size).mapIndexed { index, item -> item.minor to palette[index] } +
                    listOfNotNull(positive.drop(palette.size).sumOf { it.minor }
                        .takeIf { it > 0 }?.let { it to colors.outline })
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(Modifier.size(100.dp)) {
                        val width = 12.dp.toPx()
                        val inset = width / 2f
                        val diameter = minOf(size.width, size.height) - width
                        var angle = -90f
                        for ((minor, color) in slices) {
                            val sweep = (360.0 * minor / total).toFloat()
                            val gap = if (slices.size == 1) 0f else minOf(3f, sweep / 2)
                            drawArc(
                                color, angle + gap / 2, sweep - gap, useCenter = false,
                                topLeft = Offset(inset, inset), size = Size(diameter, diameter), style = Stroke(width),
                            )
                            angle += sweep
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Highest spending", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Text(top.category.name, style = MaterialTheme.typography.titleLarge)
                        val share = (100.0 * top.minor / total).roundToInt()
                        Text("$share% of spending", color = colors.primary, style = MaterialTheme.typography.titleSmall)
                    }
                }
                Rule()
            }
            ranked.forEachIndexed { index, item ->
                if (index > 0) Rule()
                Surface(
                    onClick = { onClick(item.category.id) }, color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 55.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tint = if (item.minor > 0) palette.getOrElse(index) { colors.outline } else colors.secondary
                        Box(Modifier.size(8.dp).background(tint, CircleShape))
                        Column(Modifier.weight(1.2f)) {
                            Text(item.category.name, style = MaterialTheme.typography.titleSmall)
                            val detail = if (item.minor > 0) {
                                (100.0 * item.minor / total).roundToInt().toString() + "%"
                            } else {
                                "Net refunds"
                            }
                            Text(detail, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        AmountText(money.format(item.minor), Modifier.weight(1f), alignment = TextAlign.End)
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(17.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpendingChart(points: List<SpendingPoint>, money: Money) {
    val colors = MaterialTheme.colorScheme
    val high = points.maxOf { it.minor }.coerceAtLeast(0)
    val low = points.minOf { it.minor }.coerceAtMost(0)
    val scale = high.toDouble() - low
    Panel {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.fillMaxWidth().height(104.dp)) {
                val zero = (size.height * high / scale).toFloat()
                drawLine(colors.outlineVariant, Offset(0f, zero), Offset(size.width, zero), strokeWidth = 1.dp.toPx())
                val cell = size.width / points.size
                val width = (cell * 0.48f).coerceAtMost(26.dp.toPx())
                points.forEachIndexed { index, point ->
                    val end = (size.height * (high.toDouble() - point.minor) / scale).toFloat()
                    val height = kotlin.math.abs(end - zero)
                    if (height > 0f) {
                        drawRoundRect(
                            color = if (point.minor > 0) colors.primary else colors.tertiary,
                            topLeft = Offset(index * cell + (cell - width) / 2, minOf(end, zero)),
                            size = Size(width, height), cornerRadius = CornerRadius(3.dp.toPx()),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                points.forEach { point ->
                    Text(
                        shortDate(LocalDate.ofEpochDay(point.span.first)),
                        Modifier.weight(1f).clearAndSetSemantics {
                            contentDescription = spanLabel(point.span) + ", " + money.format(point.minor)
                        },
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsRangeDialog(span: DateSpan, today: Long, onDismiss: () -> Unit, onSelect: (DateSpan) -> Unit) {
    val dayMillis = 86_400_000L
    val rules = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = Math.floorDiv(utcTimeMillis, dayMillis) <= today
        }
    }
    val picker = rememberDateRangePickerState(
        initialSelectedStartDateMillis = minOf(span.first, today) * dayMillis,
        initialSelectedEndDateMillis = minOf(span.last, today) * dayMillis,
        yearRange = supportedYears, selectableDates = rules,
    )
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.widthIn(max = 460.dp).fillMaxWidth().fillMaxHeight(0.88f),
                shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    DateRangePicker(picker, modifier = Modifier.weight(1f))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        val start = picker.selectedStartDateMillis
                        val end = picker.selectedEndDateMillis
                        TextButton(
                            enabled = start != null && end != null,
                            onClick = {
                                if (start != null && end != null) {
                                    onSelect(DateSpan(Math.floorDiv(start, dayMillis), Math.floorDiv(end, dayMillis)))
                                }
                            },
                        ) { Text("Apply range") }
                    }
                }
            }
        }
    }
}

internal fun spanLabel(span: DateSpan): String {
    val first = LocalDate.ofEpochDay(span.first)
    val last = LocalDate.ofEpochDay(span.last)
    val formatter = DateTimeFormatter.ofPattern(if (first.year == last.year) "MMM d" else "MMM d, yyyy")
    return if (first == last) first.format(formatter) else first.format(formatter) + " – " + last.format(formatter)
}
