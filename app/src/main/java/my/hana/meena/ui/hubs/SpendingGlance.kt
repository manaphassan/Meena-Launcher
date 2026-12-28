package my.hana.meena.ui.hubs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import java.util.Calendar
import kotlinx.coroutines.delay
import my.hana.meena.R
import my.hana.meena.data.system.PrivacyVeil
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.LocalLiveTilePaused
import my.hana.meena.ui.components.PEEK_MS
import my.hana.meena.ui.components.PeekEasing
import my.hana.meena.ui.components.metroClickable

private enum class Chart(val title: Int) {
    DAYS(R.string.spending_week_glance), MONTHS(R.string.spending_month_glance),
    CATEGORIES(R.string.spending_category_month), BUDGET(R.string.spending_budget)
}

@Composable
internal fun LiveSpendingGlance(
    rows: List<SpendingTransaction>, currency: String, symbol: String, budgets: Map<String, Double>,
    animate: Boolean, covered: Boolean, open: (SpendingPeriod, String, String?) -> Unit
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = lifecycle.isAtLeast(Lifecycle.State.RESUMED) && !covered && !LocalLiveTilePaused.current
    val now = spendingDate(active)
    val series = remember(rows, currency, now.get(Calendar.YEAR), now.get(Calendar.DAY_OF_YEAR), now.timeZone.id) {
        spendingSeries(rows.forCurrency(currency), now)
    }
    SpendingGlance(series, symbol, budgets, animate, active, open)
}

@Composable
internal fun spendingDate(active: Boolean): Calendar {
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(active) {
        while (active) {
            now = Calendar.getInstance()
            val midnight = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            delay((midnight.timeInMillis - now.timeInMillis).coerceAtLeast(1L))
        }
    }
    return now
}

@Composable
internal fun SpendingGlance(
    series: SpendingSeries, symbol: String, budgets: Map<String, Double>,
    animate: Boolean, active: Boolean = true, open: (SpendingPeriod, String, String?) -> Unit
) {
    val hidden by PrivacyVeil.hidden.collectAsState()
    if (hidden) return
    val month = series.months.last()
    val today = series.days.last()
    val charts = buildList {
        add(Chart.DAYS)
        add(Chart.MONTHS)
        if (month.total > 0) add(Chart.CATEGORIES)
        if (budgets.isNotEmpty()) add(Chart.BUDGET)
    }
    var index by remember(charts) { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    val rotate = animate && active && visible && !touched
    LaunchedEffect(rotate, index, charts) {
        if (rotate) {
            delay(15_000L)
            index = (index + 1) % charts.size
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            Total(stringResource(R.string.spending_glance_today), symbol, today, Modifier.weight(1f)) {
                open(SpendingPeriod.DAY, today.key, null)
            }
            Total(stringResource(R.string.spending_glance_month), symbol, month, Modifier.weight(1f)) {
                open(SpendingPeriod.MONTH, month.key, null)
            }
        }
        Column(Modifier.fillMaxWidth().onVisibilityChanged(minFractionVisible = 0.5f) { visible = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touched = true
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally { touched = false }
                }
            }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
                val style = MaterialTheme.typography.titleMedium
                BasicText(stringResource(charts[index].title), style = style.copy(color = MeenaTextWhite),
                    modifier = Modifier.weight(1f), maxLines = 1,
                    autoSize = TextAutoSize.StepBased(12.sp, style.fontSize, 1.sp))
                Box(Modifier.heightIn(min = 48.dp).metroClickable { index = (index + 1) % charts.size },
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.spending_next_chart), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            val face: @Composable (Chart) -> Unit = { chart ->
                when (chart) {
                    Chart.DAYS -> Timeline(series.days, symbol, false) { open(SpendingPeriod.DAY, it, null) }
                    Chart.MONTHS -> Timeline(series.months, symbol, true) { open(SpendingPeriod.MONTH, it, null) }
                    Chart.CATEGORIES, Chart.BUDGET -> {
                        val budget = chart == Chart.BUDGET
                        val names = if (budget) budgets.keys.sortedByDescending { (series.categories[it] ?: 0.0) / budgets.getValue(it) }
                            else series.categories.keys.toList()
                        Column(Modifier.fillMaxSize()) {
                            names.take(3).forEach { name ->
                                SpendingBar(name, symbol, series.categories[name] ?: 0.0,
                                    if (budget) budgets.getValue(name) else month.total, budget) {
                                    open(SpendingPeriod.MONTH, month.key, name)
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(162.dp).clipToBounds()) {
                if (animate && active) {
                    AnimatedContent(charts[index], transitionSpec = {
                        slideInVertically(tween(PEEK_MS, easing = PeekEasing)) { it } togetherWith
                            slideOutVertically(tween(PEEK_MS, easing = PeekEasing)) { -it }
                    }, label = "spending chart") { face(it) }
                } else face(charts[index])
            }
        }
    }
}

@Composable
private fun Total(label: String, symbol: String, point: SpendingPoint, modifier: Modifier, open: () -> Unit) {
    Column(modifier.metroClickable(onClick = open).padding(vertical = MeenaSpacing.s),
        verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        val style = MaterialTheme.typography.headlineLarge
        BasicText(stringResource(R.string.finance_amount, symbol, spendingValue(point.total)),
            style = style.copy(color = MeenaTextWhite), maxLines = 1,
            autoSize = TextAutoSize.StepBased(14.sp, style.fontSize, 1.sp))
        Text(pluralStringResource(R.plurals.spending_payment_count, point.count, point.count),
            style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
    }
}

@Composable
private fun Timeline(points: List<SpendingPoint>, symbol: String, line: Boolean, open: (String) -> Unit) {
    val peak = points.maxOf { it.total }
    val accent = MaterialTheme.colorScheme.primary
    fun fraction(point: SpendingPoint) = if (peak > 0) (point.total / peak).toFloat() else 0f
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val target = 48.dp
        val stagger = maxWidth < target * points.size
        val plotHeight = if (stagger) 108.dp - target else 108.dp
        val width = maxOf(target, maxWidth / points.size)
        // Keep the outer targets inside the face and centre each mark over its label.
        val step = (maxWidth - width) / points.lastIndex
        if (line && peak > 0) Canvas(Modifier.fillMaxWidth().height(plotHeight)) {
            fun position(i: Int) = Offset((step * i + width / 2).toPx(),
                4.dp.toPx() + (size.height - 8.dp.toPx()) * (1f - fraction(points[i])))
            for (i in 1..points.lastIndex) drawLine(accent, position(i - 1), position(i), 1.5.dp.toPx())
            drawCircle(accent, 3.dp.toPx(), position(points.lastIndex))
        }
        points.forEachIndexed { index, point ->
            val current = index == points.lastIndex
            val amount = stringResource(R.string.finance_amount, symbol, spendingValue(point.total))
            val description = stringResource(R.string.spending_chart_value, point.key, amount)
            val x = step * index
            if (!line && point.total > 0) {
                Box(Modifier.offset(x = x).width(width).height(plotHeight), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.width(step * 0.62f).fillMaxHeight(fraction(point))
                        .background(if (current) accent else accent.copy(alpha = 0.5f)))
                }
            }
            val area = if (stagger) {
                Modifier.align(Alignment.BottomStart).offset(x, if (index % 2 == 0) -target else 0.dp).size(target)
            } else Modifier.offset(x = x).width(width).fillMaxHeight()
            Box(area.semantics { contentDescription = description }.metroClickable { open(point.key) }
                .padding(top = if (stagger) 0.dp else plotHeight + MeenaSpacing.s),
                contentAlignment = if (stagger) Alignment.Center else Alignment.TopCenter) {
                Text(point.label, style = MaterialTheme.typography.bodySmall, color = if (current) accent else MeenaTextMuted)
            }
        }
    }
}

@Composable
internal fun SpendingBar(name: String, symbol: String, amount: Double, limit: Double, budget: Boolean, open: () -> Unit) {
    val amountText = stringResource(R.string.finance_amount, symbol, spendingValue(amount))
    val color = if (budget && amount > limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable(onClick = open),
        verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s, Alignment.CenterVertically)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.s),
            verticalAlignment = Alignment.CenterVertically) {
            Text(name.lowercase(), modifier = Modifier.weight(1f), color = MeenaTextWhite,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (budget) stringResource(R.string.spending_limit_progress, amountText, spendingValue(limit)) else amountText,
                color = MeenaTextWhite, style = MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(color.copy(alpha = 0.12f))) {
            if (amount > 0 && limit > 0) Box(Modifier.fillMaxHeight().fillMaxWidth((amount / limit).coerceIn(0.0, 1.0).toFloat()).background(color))
        }
    }
}
