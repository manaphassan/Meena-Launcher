package my.hana.meena.ui.hubs

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import my.hana.meena.ui.components.MetroMessage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.system.AppLaunchStats
import my.hana.meena.data.system.InstalledAppsRepository
import my.hana.meena.data.system.ScreenTimeRepository
import my.hana.meena.theme.MeenaSurface
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.components.sensitive
import my.hana.meena.ui.settings.MetroSubPageHeader
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

internal enum class ReviewFilter { DAYS_30, DAYS_90, MISSING, ALL }

internal class AppReview(
    val label: String,
    val packageName: String,
    installed: Long,
    entry: AppLaunchStats.Entry?,
    androidLastUsed: Long?,
    now: Long,
    val systemApp: Boolean = false
) {
    private val valid = maxOf(1L, installed)..now
    val meenaLaunch = entry?.takeIf { it.count > 0 }?.lastUsed?.takeIf { it in valid }
    val androidUsage = androidLastUsed?.takeIf { it in valid }
    val noMeenaLaunch = entry == null || entry.lastUsed in 1L until installed
    val lastUsed = listOfNotNull(meenaLaunch, androidUsage).maxOrNull()
    private val daysAgo = lastUsed?.let { TimeUnit.MILLISECONDS.toDays(now - it) }
    val inactive = !systemApp && daysAgo != null && daysAgo >= 30

    fun matches(query: String, filter: ReviewFilter = ReviewFilter.ALL): Boolean {
        val included = when (filter) {
            ReviewFilter.DAYS_30 -> inactive
            ReviewFilter.DAYS_90 -> inactive && daysAgo != null && daysAgo >= 90
            ReviewFilter.MISSING -> lastUsed == null
            ReviewFilter.ALL -> true
        }
        if (!included) return false
        val term = query.trim()
        return label.contains(term, ignoreCase = true) || packageName.contains(term, ignoreCase = true)
    }
}

private fun loadReviews(context: Context): List<AppReview> {
    val launcher = checkNotNull(context.getSystemService(LauncherApps::class.java))
    // Package-only history and settings links cannot safely distinguish other profiles.
    val apps = launcher.getActivityList(null, Process.myUserHandle())
        .filterNot { it.componentName.packageName == context.packageName }
        .distinctBy { it.componentName.packageName }
    val launches = AppLaunchStats.load(context)
    val now = System.currentTimeMillis()
    val usage = runCatching {
        if (ScreenTimeRepository.hasAccess(context)) {
            context.getSystemService(UsageStatsManager::class.java)
                ?.queryAndAggregateUsageStats(now - TimeUnit.DAYS.toMillis(365), now)
        } else null
    }.getOrNull()
    return apps.map { app ->
        val id = app.componentName.packageName
        AppReview(
            label = runCatching { app.label.toString() }.getOrDefault(id).ifBlank { id }.lowercase(),
            packageName = id,
            installed = app.firstInstallTime,
            entry = launches[id],
            androidLastUsed = usage?.get(id)?.lastTimeUsed,
            now = now,
            systemApp = app.applicationInfo.flags and
                (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        )
    }.sortedBy { it.label }
}

private val ReviewFilter.title: Int
    get() = when (this) {
        ReviewFilter.DAYS_30 -> R.string.app_review_30
        ReviewFilter.DAYS_90 -> R.string.app_review_90
        ReviewFilter.MISSING -> R.string.app_review_missing
        ReviewFilter.ALL -> R.string.app_review_all
    }

@Composable
internal fun AppReviewPage(onBack: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(ReviewFilter.DAYS_30) }
    var picking by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (picking) picking = false else onBack() }
    val context = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val version by AppLaunchStats.version.collectAsState()
    var retry by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Result<List<AppReview>>?>(null) }
    LaunchedEffect(lifecycle, version, InstalledAppsRepository.revision, retry) {
        if (lifecycle == Lifecycle.State.RESUMED) {
            result = withContext(Dispatchers.IO) { runCatching { loadReviews(context) } }
        }
    }
    var query by remember { mutableStateOf("") }
    val matches = remember(result, query, filter) {
        result?.getOrNull().orEmpty().filter { it.matches(query, filter) }
    }
    val state = rememberLazyListState()
    val hint = stringResource(R.string.apps_search_hint)
    val dates = remember { DateFormat.getDateInstance(DateFormat.SHORT) }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().background(MeenaSurface).safeDrawingPadding().imePadding().sensitive(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (picking) {
            item {
                MetroSubPageHeader(stringResource(R.string.app_review_title), stringResource(R.string.app_review_filter)) {
                    picking = false
                }
            }
            items(ReviewFilter.entries) { option ->
                Text(
                    stringResource(option.title), color = MeenaTextWhite, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth().metroClickable {
                        filter = option
                        picking = false
                        state.requestScrollToItem(0)
                    }.heightIn(min = 48.dp).padding(vertical = 12.dp)
                )
            }
            return@LazyColumn
        }
        item {
            MetroSubPageHeader(stringResource(R.string.app_review_parent), stringResource(R.string.app_review_title), onBack)
            Text(stringResource(R.string.app_review_explanation), color = MeenaTextMuted, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.app_review_show, stringResource(filter.title)),
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().metroClickable(onClickLabel = stringResource(R.string.app_review_filter)) {
                    picking = true
                    state.requestScrollToItem(0)
                }.heightIn(min = 48.dp).padding(vertical = 12.dp)
            )
            BasicTextField(
                value = query,
                onValueChange = { query = it; state.requestScrollToItem(0) },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(color = MeenaTextWhite),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
                decorationBox = { input ->
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(hint, color = MeenaTextMuted, style = MaterialTheme.typography.titleLarge)
                        input()
                    }
                }
            )
        }
        if (matches.isEmpty()) item {
            when {
                result == null -> Text(stringResource(R.string.app_review_loading), color = MeenaTextMuted)
                result?.isFailure == true -> Text(
                    stringResource(R.string.app_review_error), color = MeenaTextWhite,
                    modifier = Modifier.metroClickable { result = null; retry++ }.heightIn(min = 48.dp)
                )
                query.isNotBlank() -> Text(stringResource(R.string.apps_no_match, query.lowercase()), color = MeenaTextMuted)
                filter != ReviewFilter.ALL -> Text(stringResource(R.string.app_review_empty_filter), color = MeenaTextMuted)
                else -> Text(stringResource(R.string.apps_none), color = MeenaTextMuted)
            }
        }
        items(matches, key = { it.packageName }) { app ->
            val details = stringResource(R.string.app_review_info)
            Column(Modifier.fillMaxWidth().metroClickable(onClickLabel = details) { openSettings(context, app) }
                .heightIn(min = 48.dp).padding(vertical = 6.dp)) {
                Text(app.label, color = MeenaTextWhite, style = MaterialTheme.typography.titleLarge)
                if (app.systemApp) Text(stringResource(R.string.app_review_system), color = MeenaTextMuted)
                app.androidUsage?.let {
                    Text(stringResource(R.string.app_review_os_date, dates.format(Date(it)).lowercase()), color = MeenaTextMuted)
                }
                app.meenaLaunch?.let {
                    Text(stringResource(R.string.app_review_launch_date, dates.format(Date(it)).lowercase()), color = MeenaTextMuted)
                }
                if (app.lastUsed == null) Text(stringResource(R.string.app_review_missing), color = MeenaTextMuted)
                Text(details, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
            }
            // Android 9+ requires REQUEST_DELETE_PACKAGES; leave removal to app info there.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P && app.inactive) {
                Text(
                    stringResource(R.string.menu_uninstall), color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().metroClickable(onClickLabel = stringResource(R.string.app_review_uninstall, app.label)) {
                        openSettings(context, app, uninstall = true)
                    }.heightIn(min = 48.dp).padding(vertical = 12.dp)
                )
            }
        }
    }
}

private fun openSettings(context: Context, app: AppReview, uninstall: Boolean = false) {
    val uri = Uri.fromParts("package", app.packageName, null)
    if (uninstall && runCatching { context.startActivity(Intent(Intent.ACTION_DELETE, uri)) }.isSuccess) return
    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
        .onFailure { MetroMessage.show(context.getString(R.string.app_review_settings_error)) }
}
