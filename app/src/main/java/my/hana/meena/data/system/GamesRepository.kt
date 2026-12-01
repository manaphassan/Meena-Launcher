package my.hana.meena.data.system

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Process
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One installed game with storage and usage data. */
data class InstalledGame(
    val packageName: String,
    val label: String,
    /** App bytes + data bytes; 0 when unavailable (pre-API 26 or no usage access). */
    val sizeBytes: Long,
    /** Cache bytes; 0 when unavailable. */
    val cacheBytes: Long,
    /** Minutes spent in the foreground today. */
    val minutesToday: Long,
    /** Last foreground timestamp in ms; 0 = never recorded. */
    val lastUsed: Long
)

/**
 * Current network type and estimated speed, read directly from [ConnectivityManager].
 * No IO — safe to call from any thread.
 */
data class NetworkSnapshot(
    /** "wifi", "mobile", "ethernet", "other", or "offline". */
    val typeName: String,
    /** OS estimate in kbps; 0 = not available. */
    val estimatedDownKbps: Int,
    /** Measured round-trip latency in ms, or null = not tested yet. */
    val pingMs: Long? = null
)

object GamesRepository {

    @Suppress("DEPRECATION")
    private fun isGame(info: ApplicationInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            info.category == ApplicationInfo.CATEGORY_GAME
        } else {
            (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        }

    /**
     * Returns every installed game sorted by most-recently-used first.
     * Requires usage access ([ScreenTimeRepository.hasAccess]).
     * Storage stats require API 26 or later; older devices return 0 for size/cache.
     */
    suspend fun loadGames(context: Context): List<InstalledGame> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps

        val appList = runCatching {
            launcherApps.getActivityList(null, Process.myUserHandle())
                .map { it.applicationInfo }
                .filter { isGame(it) }
                .distinctBy { it.packageName }
        }.getOrDefault(emptyList())

        // Foreground time and last-used for today.
        val usageMap: Map<String, Pair<Long, Long>> = runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@runCatching emptyMap()
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, startOfDay, System.currentTimeMillis()
            )?.associateBy { it.packageName }
                ?.mapValues { (_, s) -> s.totalTimeInForeground / 60_000L to s.lastTimeUsed }
                ?: emptyMap()
        }.getOrDefault(emptyMap())

        // Per-game storage stats (API 26+).
        val storageMap: Map<String, Pair<Long, Long>> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ssm = context.getSystemService(android.app.usage.StorageStatsManager::class.java)
                val user = android.os.Process.myUserHandle()
                appList.associate { info ->
                    val stats = runCatching {
                        ssm?.queryStatsForPackage(info.storageUuid, info.packageName, user)
                    }.getOrNull()
                    info.packageName to (
                        (stats?.let { it.appBytes + it.dataBytes } ?: 0L) to (stats?.cacheBytes ?: 0L)
                    )
                }
            } else emptyMap()

        appList.map { info ->
            val label = runCatching { pm.getApplicationLabel(info).toString() }
                .getOrDefault(info.packageName)
            val (sizeBytes, cacheBytes) = storageMap[info.packageName] ?: (0L to 0L)
            val (minutesToday, lastUsed) = usageMap[info.packageName] ?: (0L to 0L)
            InstalledGame(info.packageName, label, sizeBytes, cacheBytes, minutesToday, lastUsed)
        }.sortedByDescending { it.lastUsed }
    }

    /** Fast OS-level network snapshot — no IO, safe on any thread. */
    fun networkSnapshot(context: Context): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkSnapshot("offline", 0)
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            ?: return NetworkSnapshot("offline", 0)
        val typeName = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
        return NetworkSnapshot(typeName, caps.linkDownstreamBandwidthKbps)
    }

    /**
     * Measures TCP round-trip latency to Google's public DNS (8.8.8.8:53).
     * This is the same method Android itself uses for connectivity checks.
     * Manual trigger only — returns null on timeout or network failure.
     */
    suspend fun measurePing(): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            Socket().use { socket ->
                socket.connect(InetSocketAddress("8.8.8.8", 53), 3_000)
            }
            System.currentTimeMillis() - start
        }.getOrNull()
    }
}
