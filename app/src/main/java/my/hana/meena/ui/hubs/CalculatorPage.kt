package my.hana.meena.ui.hubs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import my.hana.meena.ui.components.MetroMessage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.edit
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroPickerItem
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import my.hana.meena.R
import my.hana.meena.data.finance.ExchangeRatesData
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaSurface
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.metroClickable

@Composable
internal fun CalculatorPage(
    initialQuery: String,
    rates: ExchangeRatesData?,
    rateLabel: String?,
    onExternalCalculator: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val history = remember { mutableStateListOf<Pair<String, String>>() }
    var input by remember(initialQuery) {
        val start = initialQuery.takeIf { it.length <= MAX_MATH_LENGTH }.orEmpty().lowercase()
        mutableStateOf(TextFieldValue(start, TextRange(start.length)))
    }
    var tooLong by remember(initialQuery) { mutableStateOf(initialQuery.length > MAX_MATH_LENGTH) }
    var submitted by remember(initialQuery) { mutableStateOf(false) }
    val query = input.text
    val result = remember(query, rates) { quickMath(query, rates) }
    val currency = remember(query) { isCurrencyQuery(query) }
    val display = result?.let(::mathDisplay)
    val conversion = remember(query) { conversionParts(query) }
    val currencies = remember(rates) {
        if (rates == null) emptyList() else (listOf(rates.baseCurrency) + rates.rates.map { it.currency })
            .map { it.lowercase() }.distinct()
    }
    val preferences = remember(context) { context.getSharedPreferences("math_favourites", Context.MODE_PRIVATE) }
    var favourites by remember { mutableStateOf(preferences.getStringSet("pairs", emptySet()).orEmpty().toSet()) }
    var choosingFrom by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf<String?>(null) }
    var pendingPair by remember { mutableStateOf<Pair<String, String>?>(null) }
    val pair = conversion?.second ?: pendingPair
    val accent = MaterialTheme.colorScheme.primary
    val title = stringResource(R.string.math_title)
    val hint = stringResource(R.string.math_input)
    val copied = stringResource(R.string.math_copied)
    val plus = stringResource(R.string.math_plus)
    val separator = stringResource(R.string.math_to)
    val amountHint = stringResource(R.string.math_enter_amount)
    val amount = conversion?.first ?: query.trim().takeIf { it.toBigDecimalOrNull() != null }
    val pendingLabel = if (pendingPair != null && conversion == null) pendingPair else null

    fun edit(next: TextFieldValue) {
        tooLong = next.text.length > MAX_MATH_LENGTH
        if (!tooLong) input = next
        submitted = false
    }

    fun show(text: String) {
        focus.clearFocus()
        pendingPair = null
        edit(TextFieldValue(text, TextRange(text.length)))
        scope.launch { scroll.scrollTo(0) }
    }

    fun usePair(units: Pair<String, String>) {
        val number = amount.orEmpty()
        val next = "$number ${units.first} $separator ${units.second}"
        focus.clearFocus()
        pendingPair = units.takeIf { number.isEmpty() }
        edit(TextFieldValue(next, TextRange(number.length)))
        scope.launch { scroll.scrollTo(0) }
    }

    fun shortcut(operation: String) {
        val base = result?.substringBefore(' ') ?: amount?.takeIf { conversion == null }
        if (base == null) {
            MetroMessage.show(amountHint)
            return
        }
        pendingPair = null
        show("$base $operation ")
    }

    fun insert(key: String) {
        focus.clearFocus()
        if (submitted && result != null && key.isNotEmpty()) {
            val prefix = if (key in listOf("+", "-", "*", "/", "%")) result.substringBefore(' ') else ""
            show(prefix + key)
            return
        }
        val selection = input.selection
        if (key.isEmpty() && pendingPair != null && selection.collapsed && selection.min == 0) {
            show("")
            return
        }
        val start = if (key.isEmpty() && selection.collapsed) {
            Character.offsetByCodePoints(query, selection.min, if (selection.min > 0) -1 else 0)
        } else selection.min
        edit(TextFieldValue(query.replaceRange(start, selection.max, key), TextRange(start + key.length)))
    }

    fun calculate() {
        focus.clearFocus()
        if (!tooLong && result != null) {
            val entry = query to mathDisplay(result)
            history.remove(entry)
            history.add(0, entry)
            if (history.size > 12) history.removeAt(history.lastIndex)
        }
        submitted = true
        scope.launch { scroll.scrollTo(0) }
    }

    val hidden by my.hana.meena.data.system.PrivacyVeil.hidden.collectAsState()
    if (hidden) {
        Column(Modifier.fillMaxSize().background(MeenaSurface).safeDrawingPadding().padding(MeenaSpacing.l)) {
            MathKey(stringResource(R.string.action_back), onClick = onBack)
            Text(stringResource(R.string.shake_hidden_message), color = MeenaTextMuted)
        }
        return
    }

    if (choosingFrom) {
        val choices = (mathUnits + currencies).distinct()
        MetroListPicker(
            title = stringResource(R.string.math_from),
            items = choices.map { MetroPickerItem(it, it, stringResource(unitFamily(it))) },
            selectedKey = pair?.first.orEmpty(),
            onSelect = { source = it },
            onDismiss = { choosingFrom = false }
        )
    }
    source?.let { from ->
        MetroListPicker(
            title = stringResource(R.string.math_target),
            items = conversionTargets(from, currencies).map { MetroPickerItem(it, it, stringResource(unitFamily(it))) },
            selectedKey = pair?.second.orEmpty(),
            onSelect = { usePair(from to it) },
            onDismiss = { source = null }
        )
    }

    Column(
        Modifier.fillMaxSize().background(MeenaSurface).safeDrawingPadding().imePadding()
            .verticalScroll(scroll).padding(horizontal = MeenaSpacing.l, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = accent, style = MaterialTheme.typography.headlineMedium)
            MathKey(stringResource(R.string.action_back), onClick = onBack)
        }
        BasicTextField(
            value = input,
            onValueChange = { next ->
                pendingPair = null
                if (next.text.length > MAX_MATH_LENGTH) edit(next)
                else edit(next.copy(text = next.text.lowercase()))
            },
            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp).semantics { contentDescription = hint },
            textStyle = MaterialTheme.typography.headlineSmall.copy(color = MeenaTextWhite),
            cursorBrush = SolidColor(accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { calculate() }),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(hint, color = MeenaTextMuted)
                    field()
                }
            }
        )
        Row(Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                tooLong -> Text(stringResource(R.string.math_limit), color = MeenaTextWhite)
                display != null -> {
                    val style = MaterialTheme.typography.displaySmall
                    BasicText(
                        text = display, modifier = Modifier.weight(1f),
                        style = style.copy(color = accent, lineHeight = 1.12.em),
                        maxLines = 2, autoSize = TextAutoSize.StepBased(16.sp, style.fontSize, 1.sp),
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    MathKey(stringResource(R.string.scanner_copy)) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(title, display))
                        if (Build.VERSION.SDK_INT < 33) MetroMessage.show(copied)
                    }
                }
                pendingLabel != null -> Text(stringResource(R.string.math_favourite_hint), color = MeenaTextMuted)
                query.endsWith(" tax ") || query.endsWith(" off ") -> Text(stringResource(R.string.math_percent_hint), color = MeenaTextMuted)
                query.endsWith(" split ") -> Text(stringResource(R.string.math_people_hint), color = MeenaTextMuted)
                currency -> Text(if (rates == null && rateLabel != null) rateLabel else stringResource(R.string.math_no_rate), color = MeenaTextMuted)
                submitted -> Text(stringResource(R.string.math_invalid), color = MeenaTextMuted)
            }
        }
        if (currency && display != null && !rateLabel.isNullOrBlank()) Text(rateLabel.lowercase(), color = MeenaTextMuted)
        if (display != null && display.substringBefore(' ').toBigDecimal().compareTo(result.substringBefore(' ').toBigDecimal()) != 0) {
            Text(stringResource(R.string.math_rounded), style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MathKey(stringResource(R.string.math_clear), Modifier.weight(1f)) { show("") }
            MathKey(stringResource(R.string.math_choose), Modifier.weight(2f)) { focus.clearFocus(); choosingFrom = true }
            MathKey(stringResource(R.string.math_backspace), Modifier.weight(1f)) { insert("") }
        }
        MathGrid(stringArrayResource(R.array.math_keys).toList(), large = true) {
            if (it == "=") calculate() else insert(if (it == plus) "+" else it)
        }
        Row(Modifier.fillMaxWidth()) {
            MathKey(stringResource(R.string.math_discount), Modifier.weight(1f)) { shortcut("off") }
            MathKey(stringResource(R.string.math_tax), Modifier.weight(1f)) { shortcut("tax") }
            MathKey(stringResource(R.string.math_split), Modifier.weight(1f)) { shortcut("split") }
        }
        if (pair != null) {
            val id = "${pair.first}:${pair.second}"
            val saved = id in favourites
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MathKey(stringResource(R.string.math_swap)) { usePair(pair.second to pair.first) }
                MathKey(stringResource(if (saved) R.string.math_remove_pair else R.string.math_save_pair)) {
                    favourites = if (saved) favourites - id else favourites + id
                    preferences.edit { putStringSet("pairs", favourites) }
                }
            }
        }
        if (favourites.isNotEmpty()) {
            Text(stringResource(R.string.math_saved_pairs), style = MaterialTheme.typography.headlineSmall, color = accent)
            favourites.sorted().forEach { entry ->
                val from = entry.substringBefore(':')
                val to = entry.substringAfter(':')
                MathKey(stringResource(R.string.math_pair, from, to)) { usePair(Pair(from, to)) }
            }
        }
        if (history.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.math_history), Modifier.weight(1f), color = accent,
                    style = MaterialTheme.typography.headlineSmall)
                MathKey(stringResource(R.string.math_clear_history)) { history.clear() }
            }
            for ((expression, answer) in history) {
                MathKey(stringResource(R.string.math_record, expression, answer)) { show(expression) }
            }
        }
        MathKey(stringResource(R.string.core_external_calc), onClick = onExternalCalculator)
        Text(stringResource(R.string.math_examples), color = accent, style = MaterialTheme.typography.headlineSmall)
        for (sample in stringArrayResource(R.array.math_samples)) {
            MathKey(sample) { show(sample) }
        }
    }
}

@Composable
private fun MathGrid(keys: List<String>, large: Boolean = false, onKey: (String) -> Unit) {
    for (row in keys.chunked(4)) {
        Row(Modifier.fillMaxWidth()) {
            for (key in row) MathKey(key, Modifier.weight(1f), large) { onKey(key) }
            if (row.size < 4) Box(Modifier.weight((4 - row.size).toFloat()))
        }
    }
}

@Composable
private fun MathKey(label: String, modifier: Modifier = Modifier, large: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics { role = Role.Button }
            .metroClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, textAlign = TextAlign.Center, color = if (large && !label.first().isDigit()) MaterialTheme.colorScheme.primary else MeenaTextWhite,
            style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge)
    }
}
