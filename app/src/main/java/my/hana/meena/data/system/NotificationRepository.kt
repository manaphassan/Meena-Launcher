package my.hana.meena.data.system

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import my.hana.meena.service.MeenaNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.core.graphics.scale
import androidx.core.graphics.createBitmap

/**
 * Data model for an active real-time Android status bar notification.
 */
data class LiveNotificationItem(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val formattedTime: String,
    val isConversation: Boolean = false,
    /** From an email app (Gmail, Outlook and so on): title is the sender, text the subject. */
    val isEmail: Boolean = false,
    val contentIntent: PendingIntent? = null,
    val replyAction: Notification.Action? = null,
    /** Sneak peek: big picture, large icon or message image from the notification. */
    val picture: ImageBitmap? = null
)

/**
 * Data model for a real-time messaging conversation / chat thread (e.g. WhatsApp, Telegram, SMS).
 */
data class LiveConversationItem(
    val key: String,
    val packageName: String,
    val appName: String,
    val senderOrContact: String,
    val conversationTitle: String? = null,
    val messageSnippet: String,
    val timestamp: Long,
    val formattedTime: String,
    val unreadCount: Int = 1,
    val contentIntent: PendingIntent? = null,
    val replyAction: Notification.Action? = null,
    /** Sneak peek: shared image from the conversation. */
    val picture: ImageBitmap? = null
)

object NotificationRepository {
    private const val TAG = "NotificationRepo"
    private val timeFormat get() = SimpleDateFormat("hh:mm a", Locale.getDefault())

    // Known messaging & chat apps package names
    private val MESSAGING_PACKAGES = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.plus",
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.samsung.android.messaging",
        "com.facebook.orca",
        "com.facebook.mlite",
        "org.thoughtcrime.securesms",
        "com.discord",
        "com.Slack",
        "com.viber.voip",
        "com.skype.raider",
        "jp.naver.line.android",
        "com.tencent.mm",
        "com.instagram.android"
    )

    // Email apps: their notifications go to the email section of the inbox.
    internal val EMAIL_PACKAGES = setOf(
        "com.google.android.gm",
        "com.google.android.gm.lite",
        "com.microsoft.office.outlook",
        "com.yahoo.mobile.client.android.mail",
        "ch.protonmail.android",
        "com.samsung.android.email.provider",
        "com.android.email",
        "me.bluemail.mail",
        "com.easilydo.mail"
    )

    private val _notificationsFlow = MutableStateFlow<List<LiveNotificationItem>>(emptyList())
    val notificationsFlow: StateFlow<List<LiveNotificationItem>> = _notificationsFlow.asStateFlow()

    private val _conversationsFlow = MutableStateFlow<List<LiveConversationItem>>(emptyList())
    val conversationsFlow: StateFlow<List<LiveConversationItem>> = _conversationsFlow.asStateFlow()

    private val _isListenerConnectedFlow = MutableStateFlow(false)
    val isListenerConnectedFlow: StateFlow<Boolean> = _isListenerConnectedFlow.asStateFlow()

    fun setListenerConnected(connected: Boolean) {
        _isListenerConnectedFlow.value = connected
    }

    /**
     * Checks if the user has granted Notification Listener Permission in Android Settings.
     */
    fun isNotificationAccessGranted(context: Context): Boolean {
        return try {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            enabledPackages.contains(context.packageName)
        } catch (e: Exception) {
            // Fallback for custom ROMs
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            !TextUtils.isEmpty(flat) && flat.contains(context.packageName)
        }
    }

    /**
     * Launches the system settings page where user can grant Notification Listener access.
     */
    fun openNotificationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch notification settings", e)
        }
    }

    /**
     * Called when MeenaNotificationListenerService connects.
     * Synchronizes all currently active notifications on the device.
     */
    fun syncActiveNotifications(sbns: Array<StatusBarNotification>?, context: Context) {
        if (sbns == null || sbns.isEmpty()) {
            _notificationsFlow.value = emptyList()
            _conversationsFlow.value = emptyList()
            return
        }

        val notifList = mutableListOf<LiveNotificationItem>()
        val convList = mutableListOf<LiveConversationItem>()

        for (sbn in sbns) {
            val parsed = parseNotification(sbn, context) ?: continue
            notifList.add(parsed)

            val conv = parseConversation(sbn, parsed)
            if (conv != null) {
                convList.add(conv)
            }
        }

        // Deduplicate conversations and sort descending by timestamp
        val dedupedConversations = convList
            .groupBy { "${it.packageName}::${it.senderOrContact}" }
            .map { (_, items) ->
                val latest = items.maxByOrNull { it.timestamp } ?: items.first()
                latest.copy(unreadCount = items.size)
            }
            .sortedByDescending { it.timestamp }
            .take(12)

        _notificationsFlow.value = notifList.sortedByDescending { it.timestamp }.take(20)
        _conversationsFlow.value = dedupedConversations
        Log.d(TAG, "Synced active notifications: ${notifList.size} notifs, ${dedupedConversations.size} conversations")
    }

    /**
     * Called whenever a new notification is posted or updated by Android.
     */
    fun onNotificationPosted(sbn: StatusBarNotification, context: Context) {
        val parsed = parseNotification(sbn, context) ?: return

        // 1. Update Notifications Flow
        val currentNotifs = _notificationsFlow.value.toMutableList()
        currentNotifs.removeAll { it.key == parsed.key }
        currentNotifs.add(0, parsed)
        _notificationsFlow.value = currentNotifs.sortedByDescending { it.timestamp }.take(20)

        // 2. Update Conversations Flow if it's a message
        val conv = parseConversation(sbn, parsed)
        if (conv != null) {
            val currentConvs = _conversationsFlow.value.toMutableList()
            // Deduplicate by package and sender/chat title
            currentConvs.removeAll { it.packageName == conv.packageName && it.senderOrContact == conv.senderOrContact }
            currentConvs.add(0, conv)
            _conversationsFlow.value = currentConvs.sortedByDescending { it.timestamp }.take(12)
        }
    }

    /**
     * Called whenever a notification is dismissed / removed.
     */
    fun onNotificationRemoved(sbn: StatusBarNotification) {
        val key = sbn.key
        _notificationsFlow.value = _notificationsFlow.value.filterNot { it.key == key }
        _conversationsFlow.value = _conversationsFlow.value.filterNot { it.key == key }
    }

    /**
     * Parse raw StatusBarNotification into clean LiveNotificationItem
     */
    private fun parseNotification(sbn: StatusBarNotification, context: Context): LiveNotificationItem? {
        val notif = sbn.notification ?: return null
        val extras = notif.extras ?: return null
        val packageName = sbn.packageName ?: return null

        // Ignore Meena's own notifications and ongoing system persistent services
        if (packageName == context.packageName) return null
        // A group summary ("28 messages from 4 chats") only repeats the messages posted with it.
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0 && notif.category != Notification.CATEGORY_CALL) {
            // Filter ongoing system background persistent notifications unless it's an incoming call
            return null
        }

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val rawBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val rawConvTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()

        val title = (rawConvTitle ?: rawTitle ?: "").trim()
        val text = (if (!rawText.isNullOrBlank()) rawText else rawBigText ?: "").trim()

        if (title.isBlank() && text.isBlank()) return null

        val pm = context.packageManager
        val appLabel = try {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            packageName
        }

        val isMsg = packageName !in EMAIL_PACKAGES && (
            notif.category == Notification.CATEGORY_MESSAGE ||
                notif.category == Notification.CATEGORY_SOCIAL ||
                packageName in MESSAGING_PACKAGES ||
                !rawConvTitle.isNullOrBlank()
            )
        val isEmail = packageName in EMAIL_PACKAGES || notif.category == Notification.CATEGORY_EMAIL

        val replyAction = notif.actions?.firstOrNull { action ->
            action.remoteInputs?.any { it.resultKey.isNotBlank() } == true
        }

        // Sneak peek image: BigPictureStyle picture → large icon → MessagingStyle image
        val picture = extractPicture(extras, context)

        val postTime = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis()

        return LiveNotificationItem(
            key = sbn.key,
            packageName = packageName,
            appName = appLabel,
            title = title.ifBlank { appLabel },
            text = text,
            timestamp = postTime,
            formattedTime = timeFormat.format(Date(postTime)),
            isConversation = isMsg,
            isEmail = isEmail,
            contentIntent = notif.contentIntent,
            replyAction = replyAction,
            picture = picture
        )
    }

    /** Tries to pull an image from the notification extras, scaled down for a thumbnail. */
    // typed getParcelable/getParcelableArray alternatives require API 33+
    @Suppress("DEPRECATION")
    private fun extractPicture(extras: android.os.Bundle, context: Context): ImageBitmap? {
        return runCatching {
            // 1. EXTRA_PICTURE (BigPictureStyle — Instagram, gallery shares, etc.)
            val bigPic = extras.getParcelable<Bitmap>(Notification.EXTRA_PICTURE)
            if (bigPic != null) return@runCatching scaleTo(bigPic, 160).asImageBitmap()

            // 2. EXTRA_LARGE_ICON_BIG (expanded big-picture icon)
            run {
                val iconObj = extras.getParcelable<Icon>(Notification.EXTRA_LARGE_ICON_BIG)
                val bmp = iconObj?.loadDrawable(context)?.let { drawableToBitmap(it) }
                if (bmp != null && bmp.width > 48) return@runCatching scaleTo(bmp, 160).asImageBitmap()
            }

            // 3. EXTRA_LARGE_ICON (contact photo or app icon — skip small ones)
            val largeIcon = extras.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
            if (largeIcon != null && largeIcon.width > 48) return@runCatching scaleTo(largeIcon, 160).asImageBitmap()

            // 4. MessagingStyle images (getMessagesFromBundleArray is Android 11+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val messages = Notification.MessagingStyle.Message.getMessagesFromBundleArray(
                    extras.getParcelableArray(Notification.EXTRA_MESSAGES)
                )
                val imageMsg = messages.lastOrNull { it.dataUri != null && it.dataMimeType?.startsWith("image/") == true }
                if (imageMsg != null) {
                    val stream = context.contentResolver.openInputStream(imageMsg.dataUri!!)
                    val bmp = android.graphics.BitmapFactory.decodeStream(stream)
                    stream?.close()
                    if (bmp != null) return@runCatching scaleTo(bmp, 160).asImageBitmap()
                }
            }

            null
        }.getOrNull()
    }

    private fun scaleTo(bmp: Bitmap, maxSide: Int): Bitmap {
        if (bmp.width <= maxSide && bmp.height <= maxSide) return bmp
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        return bmp.scale((bmp.width * scale).toInt(), (bmp.height * scale).toInt())
    }

    private fun drawableToBitmap(drawable: android.graphics.drawable.Drawable): Bitmap {
        val w = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 160
        val h = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 160
        val bmp = createBitmap(w, h)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(android.graphics.Canvas(bmp))
        return bmp
    }

    /**
     * Extracts conversation thread details from a notification.
     */
    private fun parseConversation(sbn: StatusBarNotification, parsedNotif: LiveNotificationItem): LiveConversationItem? {
        if (!parsedNotif.isConversation) return null

        val notif = sbn.notification ?: return null
        val extras = notif.extras ?: return null
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()

        val senderOrContact = when {
            !convTitle.isNullOrBlank() -> convTitle
            !title.isNullOrBlank() -> title
            else -> parsedNotif.appName
        }

        return LiveConversationItem(
            key = sbn.key,
            packageName = parsedNotif.packageName,
            appName = parsedNotif.appName,
            senderOrContact = senderOrContact,
            conversationTitle = convTitle,
            messageSnippet = parsedNotif.text.ifBlank { "sent a message" },
            timestamp = parsedNotif.timestamp,
            formattedTime = parsedNotif.formattedTime,
            unreadCount = 1,
            contentIntent = parsedNotif.contentIntent,
            replyAction = parsedNotif.replyAction,
            picture = parsedNotif.picture
        )
    }

    /**
     * Dismiss a specific notification from launcher and status bar.
     */
    fun dismissNotification(key: String) {
        try {
            MeenaNotificationListenerService.instance?.cancelNotification(key)
        } catch (e: Exception) {
            Log.w(TAG, "Could not cancel notification via service: $key")
        }
        _notificationsFlow.value = _notificationsFlow.value.filterNot { it.key == key }
        _conversationsFlow.value = _conversationsFlow.value.filterNot { it.key == key }
    }

    /**
     * Clear all notifications in Meena Launcher and cancel in status bar.
     */
    fun clearAll() {
        try {
            MeenaNotificationListenerService.instance?.cancelAllNotifications()
        } catch (e: Exception) {
            Log.w(TAG, "Could not cancel all notifications via service")
        }
        _notificationsFlow.value = emptyList()
        _conversationsFlow.value = emptyList()
    }

    /**
     * Helper to open the clicked notification via PendingIntent or package manager.
     */
    fun openNotification(context: Context, item: LiveNotificationItem) {
        if (item.contentIntent != null) {
            try {
                item.contentIntent.send()
                return
            } catch (e: Exception) {
                Log.w(TAG, "PendingIntent failed, falling back to launch intent", e)
            }
        }
        launchApp(context, item.packageName)
    }

    /**
     * Helper to open the clicked conversation via PendingIntent or package manager.
     */
    fun openConversation(context: Context, item: LiveConversationItem) {
        if (item.contentIntent != null) {
            try {
                item.contentIntent.send()
                return
            } catch (e: Exception) {
                Log.w(TAG, "PendingIntent failed, falling back to launch intent", e)
            }
        }
        launchApp(context, item.packageName)
    }

    /**
     * Send an inline reply via the notification's RemoteInput action.
     */
    fun sendReply(context: Context, item: LiveNotificationItem, text: String): Boolean {
        val action = item.replyAction ?: return false
        val remoteInput = action.remoteInputs?.firstOrNull { it.resultKey.isNotBlank() } ?: return false
        return try {
            val intent = Intent()
            val bundle = android.os.Bundle()
            bundle.putCharSequence(remoteInput.resultKey, text)
            android.app.RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
            action.actionIntent.send(context, 0, intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Quick reply failed", e)
            false
        }
    }

    /**
     * Send an inline reply via a conversation's RemoteInput action.
     */
    fun sendReply(context: Context, item: LiveConversationItem, text: String): Boolean {
        val action = item.replyAction ?: return false
        val remoteInput = action.remoteInputs?.firstOrNull { it.resultKey.isNotBlank() } ?: return false
        return try {
            val intent = Intent()
            val bundle = android.os.Bundle()
            bundle.putCharSequence(remoteInput.resultKey, text)
            android.app.RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
            action.actionIntent.send(context, 0, intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Quick reply failed", e)
            false
        }
    }

    private fun launchApp(context: Context, packageName: String) {
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch package: $packageName", e)
        }
    }
}

