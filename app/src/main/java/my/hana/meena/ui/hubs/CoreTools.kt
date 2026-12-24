package my.hana.meena.ui.hubs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.hana.meena.R
import my.hana.meena.data.finance.ExchangeRateRepository
import my.hana.meena.data.finance.ExchangeRatesData
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.widgets.WidgetState

enum class CoreTool(val label: Int, val keywords: String, val setting: String? = null) {
    PHONE(R.string.core_phone_title, "phone battery charging heat temperature memory brightness screen time"),
    STORAGE(R.string.phone_storage_label, "storage free space downloads files"),
    REVIEW(R.string.app_review_title, "manage apps unused installed uninstall app info"),
    CALCULATOR(R.string.math_title, "calculator calc convert conversion unit currency rates discount tax split"),
    NOTES(R.string.widget_name_notes, "notes tasks checklist shopping list archive"),
    SCAN(R.string.scanner_title, "scan scanner qr barcode"),
    WEATHER(R.string.weather_title, "weather forecast rain"),
    MAP(R.string.map_title, "nearby map compass qibla"),
    SETTINGS(R.string.settings_caption, "settings preferences"),
    THEME(R.string.settings_theme_title, "theme accent color colour dark light", "look:theme"),
    TEXT(R.string.settings_text_title, "text size font", "look:typography"),
    WALLPAPER(R.string.settings_wallpaper_title, "wallpaper background", "look:wallpaper"),
    TIME(R.string.settings_datetime_title, "clock date time seconds", "look:datetime"),
    MOTION(R.string.settings_hand_title, "touch motion animation vibration", "look:ergonomics"),
    PRIVACY(R.string.settings_privacy_title, "privacy", "look:privacy"),
    BACKUP(R.string.settings_backup_title, "backup restore", "look:backup")
}

internal fun matchTools(query: String): List<CoreTool> {
    val text = query.trim().lowercase()
    if (text.length !in 2..48) return emptyList()
    return CoreTool.entries.filter { it.keywords.contains(text) }
        .sortedByDescending { it.keywords.startsWith(text) }
}

@Composable
internal fun coreRates(codes: List<String>, base: String): Pair<ExchangeRatesData?, String?> {
    val context = LocalContext.current
    val state by ExchangeRateRepository.state.collectAsState()
    LaunchedEffect(codes, base) {
        ExchangeRateRepository.initialize(context, codes, base)
    }
    val data = when (val current = state) {
        is WidgetState.Ready -> current.data
        is WidgetState.Stale -> current.data
        else -> null
    }?.takeIf { it.baseCurrency == base && it.rates.all { rate -> rate.currency in codes } }
    val label = if (data != null) stringResource(
        if (state is WidgetState.Stale) R.string.rates_source_saved else R.string.rates_source_live,
        data.dateString
    ) else if (state is WidgetState.Loading) stringResource(R.string.rates_loading) else null
    return data to label
}

@Composable
internal fun SearchTools(
    query: String, matches: List<CoreTool>, calculation: String?, currency: Boolean,
    codes: List<String>, base: String, open: (CoreTool, String) -> Unit
) {
    val (rates, label) = if (currency) coreRates(codes, base) else null to null
    val answer = if (currency) remember(query, rates) { quickMath(query, rates) } else calculation
    if (answer != null || currency) {
        Column(Modifier.fillMaxWidth().metroClickable { open(CoreTool.CALCULATOR, query) }
            .heightIn(min = 48.dp).padding(vertical = MeenaSpacing.m)) {
            Text(answer?.let(::mathDisplay) ?: if (rates == null && label != null) label else stringResource(R.string.math_no_rate),
                style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            if (answer != null && label != null) Text(label, color = MeenaTextMuted, style = MaterialTheme.typography.bodyMedium)
        }
    }
    for (tool in matches) {
        Text(stringResource(tool.label), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().metroClickable { open(tool, "") }.heightIn(min = 48.dp).padding(vertical = MeenaSpacing.m))
    }

}
