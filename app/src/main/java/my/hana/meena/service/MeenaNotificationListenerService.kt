package my.hana.meena.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import my.hana.meena.data.preferences.SettingsRepository
import my.hana.meena.data.system.NotificationRepository
import my.hana.meena.data.system.SpendingRepository

class MeenaNotificationListenerService : NotificationListenerService() {
    private val spendingScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "MeenaNotifListener"
        var instance: MeenaNotificationListenerService? = null
            private set
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        NotificationRepository.setListenerConnected(true)
        my.hana.meena.data.system.MediaPlayerRepository.start(applicationContext)
        Log.d(TAG, "Notification listener connected! Syncing active notifications...")

        try {
            val active = activeNotifications ?: emptyArray()
            NotificationRepository.syncActiveNotifications(active, applicationContext)
        } catch (e: Exception) {
            Log.e(TAG, "Error querying active notifications upon connection", e)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance == this) {
            instance = null
        }
        NotificationRepository.setListenerConnected(false)
        my.hana.meena.data.system.MediaPlayerRepository.stop(applicationContext)
        Log.d(TAG, "Notification listener disconnected.")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        try {
            // Forward to real-time notification & conversation repository
            NotificationRepository.onNotificationPosted(sbn, applicationContext)

            // Forward to spending repository for financial / bank transaction detection
            val extras = sbn.notification?.extras
            if (extras != null) {
                val packageName = sbn.packageName ?: ""
                val title = extras.getCharSequence("android.title")?.toString() ?: ""
                val text = extras.getCharSequence("android.text")?.toString() ?: ""

                if (packageName in SpendingRepository.BANK_ALLOWLIST &&
                    (title.isNotBlank() || text.isNotBlank())) {
                    val app = applicationContext
                    val eventTime = sbn.notification.`when`.takeIf { it > 0 } ?: sbn.postTime
                    val eventId = UUID.nameUUIDFromBytes("${sbn.key}:$eventTime".toByteArray()).toString()
                    spendingScope.launch {
                        try {
                            val settings = SettingsRepository(app).userSettingsFlow.first()
                            // The listener can start before Money has ever been composed.
                            val enabled = settings.widgetConfigs[SpendingRepository.id]?.isEnabled == true
                            SpendingRepository.isOptedIn = enabled
                            if (enabled) {
                                SpendingRepository.parseAndRecordFromNotification(
                                    app, packageName, title, text, settings.currencyCode, eventId
                                )
                            }
                        } catch (_: java.io.IOException) {
                            Log.w(TAG, "Could not read spending settings")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling onNotificationPosted", e)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn == null) return

        try {
            NotificationRepository.onNotificationRemoved(sbn)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling onNotificationRemoved", e)
        }
    }

    override fun onDestroy() {
        spendingScope.cancel()
        super.onDestroy()
        if (instance == this) {
            instance = null
        }
        NotificationRepository.setListenerConnected(false)
    }
}

