package my.hana.meena.ui.hubs

import my.hana.meena.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import my.hana.meena.ui.components.ContinuumSource
import my.hana.meena.ui.components.continuum
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.components.metroFeatherIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.system.InboxSort
import my.hana.meena.data.system.MalaysianEnglish
import my.hana.meena.data.system.NotificationRepository
import my.hana.meena.ui.components.sensitive
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextSecondary
import my.hana.meena.theme.MeenaProfitGreen
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.CollapsibleWidget
import my.hana.meena.ui.components.ConversationsWidget
import my.hana.meena.ui.components.InboxRows
import my.hana.meena.ui.components.MetroDialog
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import my.hana.meena.data.system.InstalledAppsRepository
import my.hana.meena.theme.MeenaOnAccent
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun InboxHub(
    settings: MeenaUserSettings,
    listState: LazyListState,
    isNowPlayingOpen: Boolean = false,
    onOpenNowPlaying: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val notifications by NotificationRepository.notificationsFlow.collectAsState()
    // Chats and email have their own sections when they're on; alerts keep the rest, grouped by app,
    // so nothing shows twice.
    val chatsOn = settings.widgetConfigs["widget-conversations"]?.isEnabled != false
    val emailOn = settings.widgetConfigs["widget-email"]?.isEnabled != false
    val emails = remember(notifications) { InboxSort.email(notifications) }
    val alertGroups = remember(notifications, chatsOn, emailOn) {
        InboxSort.byApp(InboxSort.alerts(notifications, chatsOn, emailOn))
    }
    val lines = settings.widgetLines
    val chatMax = (settings.widgetConfigs["widget-conversations"]?.maxLinesOrItems ?: lines).coerceIn(1, 12)
    val emailMax = (settings.widgetConfigs["widget-email"]?.maxLinesOrItems ?: lines).coerceIn(1, 12)
    val alertMax = (settings.widgetConfigs["widget-notifications"]?.maxLinesOrItems ?: lines).coerceIn(1, 12)
    val isListenerConnected by NotificationRepository.isListenerConnectedFlow.collectAsState()
    var isNotificationAccessGranted by remember {
        mutableStateOf(NotificationRepository.isNotificationAccessGranted(context))
    }
    var showNotificationDisclosure by remember { mutableStateOf(false) }

    if (showNotificationDisclosure) {
        MetroDialog(
            title = stringResource(R.string.notif_access_title),
            message = stringResource(R.string.notif_access_question),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                showNotificationDisclosure = false
                NotificationRepository.openNotificationSettings(context)
            },
            onDismiss = { showNotificationDisclosure = false }
        )
    }

    // Access can change in settings before the listener connects.
    androidx.lifecycle.compose.LifecycleResumeEffect(isListenerConnected) {
        isNotificationAccessGranted = isListenerConnected || NotificationRepository.isNotificationAccessGranted(context)
        onPauseOrDispose { }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
    ) {
        item { Spacer(modifier = Modifier.height(8.dp)) }

        val inboxWidgets = settings.widgetConfigs.entries
            .filter { (it.value.hubId == "inbox" || it.value.hubId == "start" && (it.key == "widget-conversations" || it.key == "widget-notifications")) && it.value.isEnabled }
            .sortedBy { it.value.position }
            .map { (id, _) ->
                when (id) {
                    "widget-conversations", "widget-email", "widget-notifications" ->
                        if (isNotificationAccessGranted) id else "notification-setup"
                    else -> id
                }
            }
            .distinct()

        items(inboxWidgets.size, key = { inboxWidgets[it] }) { index ->
            when (inboxWidgets[index]) {
                "notification-setup" -> AccessPrompt(
                    text = stringResource(R.string.inbox_notification_setup),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showNotificationDisclosure = true
                    }
                )
                "widget-music-player" -> {
                    val nowPlaying by my.hana.meena.data.system.MediaPlayerRepository.nowPlaying.collectAsState()
                    val track = nowPlaying
                    if (track != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable(
                                        onClickLabel = stringResource(R.string.now_playing_show),
                                        onClick = onOpenNowPlaying
                                    )
                            ) {
                                // The cover the player shares, square like everything else; none when it shares none.
                                val art = track.art
                                if (art != null) {
                                    Image(
                                        bitmap = art,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(56.dp)
                                    )
                                    Spacer(modifier = Modifier.width(my.hana.meena.theme.MeenaSpacing.m))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    ContinuumSource(pageOpen = isNowPlayingOpen) {
                                        Text(
                                            text = track.title.lowercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MeenaTextWhite,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            modifier = Modifier.continuum(NOW_PLAYING_TITLE_KEY)
                                        )
                                    }
                                    if (track.artist.isNotBlank()) {
                                        Text(
                                            text = track.artist.lowercase(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MeenaTextMuted,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (track.durationMs > 0) {
                                TrackLine(
                                    track = track,
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.s)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = my.hana.meena.theme.MeenaSpacing.s),
                                horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_thin_skip_prev),
                                    contentDescription = stringResource(R.string.now_playing_previous),
                                    tint = MeenaTextWhite,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .metroClickable { my.hana.meena.data.system.MediaPlayerRepository.previous() }
                                        .padding(my.hana.meena.theme.MeenaSpacing.m)
                                )
                                val playPauseLabel = stringResource(if (track.isPlaying) R.string.now_playing_pause else R.string.now_playing_play)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .metroClickable(onClickLabel = playPauseLabel) { my.hana.meena.data.system.MediaPlayerRepository.playPause() }
                                        .semantics { contentDescription = playPauseLabel }
                                ) {
                                    my.hana.meena.ui.components.AnimatedPlayPause(
                                        isPlaying = track.isPlaying,
                                        color = MeenaTextWhite,
                                        size = 24.dp,
                                        animate = !settings.reducedMotion
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_thin_skip_next),
                                    contentDescription = stringResource(R.string.now_playing_next),
                                    tint = MeenaTextWhite,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .metroClickable { my.hana.meena.data.system.MediaPlayerRepository.next() }
                                        .padding(my.hana.meena.theme.MeenaSpacing.m)
                                    )
                                }
                                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.s))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                )
                            }
                        }
                }

                "widget-conversations" -> {
                    // Chats and messaging threads
                    ConversationsWidget(
                        is24Hour = settings.is24HourFormat,
                        maxItems = chatMax,
                        reducedMotion = settings.reducedMotion
                    )
                }

                "widget-email" -> {
                    // Email from the phone's mail apps (Gmail and others), newest first
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_email),
                        collapsedSummary = {
                            Text(
                                text = when {
                                    emails.isNotEmpty() -> stringResource(R.string.state_new_count, emails.size)
                                    else -> stringResource(R.string.state_all_quiet)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    ) {
                        InboxRows(settings.reducedMotion, my.hana.meena.theme.MeenaSpacing.s) { motion ->
                            when {
                                emails.isEmpty() -> QuietLine()
                                else -> {
                                    emails.take(emailMax).forEachIndexed { idx, mail ->
                                        key(mail.key) {
                                            InboxNotificationRow(
                                                reducedMotion = settings.reducedMotion,
                                                modifier = motion
                                                    .metroFeatherIn(index = idx, reducedMotion = settings.reducedMotion)
                                                    .sensitive(),
                                                packageName = mail.packageName,
                                                badgeColor = MaterialTheme.colorScheme.primary,
                                                app = mail.appName,
                                                title = mail.title,
                                                text = mail.text,
                                                time = MalaysianEnglish.clockTime(mail.timestamp, settings.is24HourFormat),
                                                picture = mail.picture,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    NotificationRepository.openNotification(context, mail)
                                                },
                                                onDismiss = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    NotificationRepository.dismissNotification(mail.key)
                                                }
                                            )
                                        }
                                    }
                                    MoreLine(motion, hidden = emails.size - emailMax)
                                }
                            }
                        }
                    }
                }

                "widget-notifications" -> {
                    // Alerts stream
                    CollapsibleWidget(
                        title = stringResource(R.string.widget_name_alerts),
                        collapsedSummary = {
                            Text(
                                text = when {
                                    alertGroups.isNotEmpty() -> stringResource(R.string.state_new_count, alertGroups.sumOf { it.items.size })
                                    else -> stringResource(R.string.state_all_quiet)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    ) {
                        InboxRows(settings.reducedMotion, my.hana.meena.theme.MeenaSpacing.s) { motion ->
                            if (alertGroups.isNotEmpty()) {
                                var expandedApps by remember { mutableStateOf(emptySet<String>()) }
                                alertGroups.take(alertMax).forEachIndexed { idx, group ->
                                    key(group.packageName) {
                                        val isExpanded = group.packageName in expandedApps
                                        val items = if (isExpanded) group.items else listOf(group.latest)
                                        // App header with count - tappable to expand/collapse if multiple
                                        if (group.items.size > 1) {
                                            Row(
                                                modifier = motion
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .metroClickable {
                                                        expandedApps = if (isExpanded) expandedApps - group.packageName
                                                        else expandedApps + group.packageName
                                                    }
                                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = group.appName.lowercase(),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = if (isExpanded) stringResource(R.string.inbox_less)
                                                           else stringResource(R.string.inbox_more, group.items.size - 1),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MeenaTextMuted
                                                )
                                            }
                                        }
                                        items.forEachIndexed { itemIdx, notif ->
                                            key(notif.key) {
                                                InboxNotificationRow(
                                                    reducedMotion = settings.reducedMotion,
                                                    modifier = motion
                                                        .metroFeatherIn(index = idx + itemIdx, reducedMotion = settings.reducedMotion)
                                                        .sensitive(),
                                                    packageName = group.packageName,
                                                    badgeColor = MeenaTextWhite,
                                                    app = if (group.items.size == 1) group.appName else "",
                                                    title = notif.title,
                                                    text = notif.text,
                                                    time = MalaysianEnglish.clockTime(notif.timestamp, settings.is24HourFormat),
                                                    picture = notif.picture,
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        NotificationRepository.openNotification(context, notif)
                                                    },
                                                    onDismiss = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        NotificationRepository.dismissNotification(notif.key)
                                                    },
                                                    onReply = if (notif.replyAction != null) { text ->
                                                        NotificationRepository.sendReply(context, notif, text)
                                                    } else null
                                                )
                                            }
                                        }
                                    }
                                }
                                MoreLine(motion, hidden = alertGroups.size - alertMax)

                                // Clear All Row
                                Row(
                                    modifier = motion
                                        .fillMaxWidth()
                                        .padding(top = my.hana.meena.theme.MeenaSpacing.s),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_clear_all),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .metroClickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                NotificationRepository.clearAll()
                                            }
                                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s, horizontal = my.hana.meena.theme.MeenaSpacing.s)
                                    )
                                }
                            } else {
                                QuietLine()
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(64.dp)) }
    }
}

@Composable
private fun QuietLine() {
    Text(
        text = stringResource(R.string.state_all_quiet),
        style = MaterialTheme.typography.bodyMedium,
        color = MeenaTextMuted,
        modifier = Modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
    )
}

/** "2 more" under a shortened list; nothing when everything fits. */
@Composable
private fun MoreLine(modifier: Modifier, hidden: Int) {
    if (hidden <= 0) return
    Text(
        text = stringResource(R.string.inbox_more, hidden),
        style = MaterialTheme.typography.labelSmall,
        color = MeenaTextMuted,
        modifier = modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
    )
}

@Composable
private fun AccessPrompt(text: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().metroClickable(onClick = onClick)
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite)
        Text(
            stringResource(R.string.inbox_connect),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun InboxNotificationRow(
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    packageName: String = "",
    badgeColor: Color,
    app: String,
    title: String,
    text: String,
    time: String,
    picture: androidx.compose.ui.graphics.ImageBitmap? = null,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    onReply: ((String) -> Unit)? = null
) {
    var showReplyField by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var replySent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var rowWidth by remember { mutableIntStateOf(1) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { rowWidth = it.width }
            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
            .alpha((1f - abs(offsetX.value) / (rowWidth * 0.6f)).coerceIn(0f, 1f))
            .pointerInput(onDismiss, reducedMotion) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(offsetX.value) > rowWidth * 0.35f) {
                            scope.launch {
                                if (!reducedMotion) {
                                    val dir = if (offsetX.value > 0) 1f else -1f
                                    offsetX.animateTo(rowWidth.toFloat() * dir, tween(150))
                                }
                                onDismiss()
                            }
                        } else {
                            scope.launch {
                                if (reducedMotion) offsetX.snapTo(0f)
                                else offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            }
                        }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                    }
                )
            }
    ) {
        // Accent left indicator (WP Action Center style)
        val accentColor = MaterialTheme.colorScheme.primary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .drawBehind {
                    drawRect(
                        color = accentColor,
                        topLeft = Offset.Zero,
                        size = Size(3.dp.toPx(), size.height)
                    )
                }
                .metroClickable(onClick = onClick)
                .padding(
                    start = my.hana.meena.theme.MeenaSpacing.m,
                    top = my.hana.meena.theme.MeenaSpacing.s,
                    bottom = my.hana.meena.theme.MeenaSpacing.s
                ),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
        ) {
            val appInfo = remember(packageName) {
                if (packageName.isNotEmpty()) InstalledAppsRepository.getCachedApp(packageName) else null
            }
            if (appInfo?.iconBitmap != null) {
                Image(
                    bitmap = appInfo.iconBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(top = my.hana.meena.theme.MeenaSpacing.s)
                        .size(40.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .padding(top = my.hana.meena.theme.MeenaSpacing.s)
                        .size(40.dp)
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.firstOrNull()?.lowercase() ?: "#",
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaOnAccent
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.lowercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = time.lowercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextMuted
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Normal,
                    color = MeenaTextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (text.isNotBlank()) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp
                    )
                }
                // Photo sneak peek
                if (picture != null) {
                    androidx.compose.foundation.Image(
                        bitmap = picture,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .padding(top = my.hana.meena.theme.MeenaSpacing.s)
                            .fillMaxWidth()
                            .heightIn(max = 120.dp)
                    )
                }
                // Reply link and sent confirmation
                if (onReply != null && !showReplyField) {
                    Text(
                        text = if (replySent) stringResource(R.string.inbox_reply_sent)
                               else stringResource(R.string.inbox_reply),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (replySent) MeenaProfitGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .metroClickable {
                                replySent = false
                                showReplyField = true
                            }
                            .padding(top = my.hana.meena.theme.MeenaSpacing.s)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .metroClickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_thin_close),
                    contentDescription = stringResource(R.string.inbox_dismiss),
                    tint = MeenaTextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Inline reply field
        if (onReply != null && showReplyField) {
            val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
            val underline = MaterialTheme.colorScheme.primary
            LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = my.hana.meena.theme.MeenaSpacing.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = replyText,
                    onValueChange = { replyText = it.take(500) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MeenaTextWhite),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(underline),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Send
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSend = {
                            if (replyText.isNotBlank()) {
                                onReply(replyText.trim())
                                replyText = ""
                                showReplyField = false
                                replySent = true
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .focusRequester(focusRequester)
                        .drawBehind {
                            val y = size.height - 1.dp.toPx()
                            drawLine(underline, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m),
                    decorationBox = { field ->
                        if (replyText.isEmpty()) {
                            Text(
                                stringResource(R.string.inbox_reply_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MeenaTextMuted
                            )
                        }
                        field()
                    }
                )
                Text(
                    text = stringResource(R.string.inbox_reply),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (replyText.isBlank()) MeenaTextMuted else MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable {
                            if (replyText.isNotBlank()) {
                                onReply(replyText.trim())
                                replyText = ""
                                showReplyField = false
                                replySent = true
                            }
                        }
                        .padding(
                            start = my.hana.meena.theme.MeenaSpacing.m,
                            top = my.hana.meena.theme.MeenaSpacing.m,
                            bottom = my.hana.meena.theme.MeenaSpacing.m
                        )
                )
            }
        }
    }
}

