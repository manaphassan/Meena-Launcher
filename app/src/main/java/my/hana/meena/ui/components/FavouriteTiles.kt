package my.hana.meena.ui.components

import androidx.compose.ui.res.stringResource
import my.hana.meena.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import my.hana.meena.data.system.DeviceAppInfo
import my.hana.meena.data.system.FavouriteRules
import my.hana.meena.data.system.FavouriteSlot
import my.hana.meena.data.system.InstalledAppsRepository
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaTextWhite
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FavouriteTiles(
    pinnedAppIds: List<String>,
    notificationCounts: Map<String, Int>,
    isMonochrome: Boolean,
    colorful: Boolean = false,
    isSmall: Boolean = false,
    onLaunchApp: (String) -> Unit,
    onOpenApps: () -> Unit,
    onTogglePin: (String) -> Unit,
    onMoveApp: (Int, Int) -> Unit,
    onSetPinned: (List<String>) -> Unit = {},
    wideIds: List<String> = emptyList(),
    onSetWide: (List<String>) -> Unit = {},
    largeIds: List<String> = emptyList(),
    onSetLarge: (List<String>) -> Unit = {},
    liveFaces: Map<String, List<my.hana.meena.data.system.LiveFace>> = emptyMap(),
    /** Fuller faces for wide tiles; a wide tile without its own falls back to [liveFaces]. */
    liveFacesWide: Map<String, List<my.hana.meena.data.system.LiveFace>> = emptyMap(),
    animateLive: Boolean = false,
    transparentTiles: Boolean = false
) {
    // While shake to hide is on, tiles neither show nor read out who wrote.
    val veiled by my.hana.meena.data.system.PrivacyVeil.hidden.collectAsState()
    val haptic = LocalHapticFeedback.current
    var selectedForMenu by remember { mutableStateOf<String?>(null) }
    // Slot id whose group is getting a new app, or losing one.
    var addingTo by remember { mutableStateOf<String?>(null) }
    var removingFrom by remember { mutableStateOf<String?>(null) }
    var confirmRemoveGroup by remember { mutableStateOf<String?>(null) }
    var shortcutPickApp by remember { mutableStateOf(false) }
    var shortcutPickFrom by remember { mutableStateOf<String?>(null) }
    val groupFullMsg = stringResource(R.string.favourites_group_full)

    // Redraw when a shortcut tile finishes loading (or another app pins one).
    val shortcutRevision by my.hana.meena.data.system.ShortcutRepository.revision.collectAsState()
    val slots = remember(pinnedAppIds, shortcutRevision, InstalledAppsRepository.revision) {
        FavouriteRules.visible(pinnedAppIds) { id ->
            if (FavouriteRules.isShortcut(id)) {
                my.hana.meena.data.system.ShortcutRepository.getCachedShortcut(id)
            } else {
                InstalledAppsRepository.getCachedApp(id)
            }
        }
    }
    val perRow = if (isSmall) FavouriteRules.PER_ROW_SMALL else FavouriteRules.PER_ROW

    val tileColor = my.hana.meena.theme.MeenaAccentFill.let {
        if (transparentTiles) it.copy(alpha = 0.65f) else it
    }

    if (slots.isEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .metroClickable(onClick = onOpenApps)
                .padding(vertical = my.hana.meena.theme.MeenaSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(tileColor),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_thin_add),
                    contentDescription = null,
                    tint = my.hana.meena.theme.MeenaOnAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = stringResource(R.string.favourites_add),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        return
    }

    // Unified WP-style grid: large (2 by 2), wide (2 by 1), and normal (1 by 1) tiles
    // flow together with uniform gaps, exactly like Windows Phone 8.
    FavouriteGrid(
        slots = slots,
        perRow = perRow,
        wideIds = wideIds,
        largeIds = largeIds,
        showAdd = true,
        onAdd = onOpenApps,
        addColor = tileColor,
        onMove = { from, to ->
            val fromIndex = pinnedAppIds.indexOf(slots[from].id)
            val toIndex = pinnedAppIds.indexOf(slots[to].id)
            if (fromIndex >= 0 && toIndex >= 0) onMoveApp(fromIndex, toIndex)
        },
        onHold = { index -> selectedForMenu = slots[index].id }
    ) { index, slot, isWide, isLarge, tileModifier, gesture ->
            // Screen readers can't hold and drag; their long press opens the menu, which can move tiles too.
            val menuLabel = stringResource(R.string.favourites_menu_action)
            val openMenu: () -> Boolean = { selectedForMenu = slot.id; true }
            when (slot) {
                is FavouriteSlot.Group -> GroupTile(
                    apps = slot.apps,
                    color = tileColor,
                    isMonochrome = isMonochrome,
                    notificationCounts = notificationCounts,
                    onLaunchApp = onLaunchApp,
                    onAdd = { addingTo = slot.id },
                    gesture = gesture.semantics { onLongClick(label = menuLabel, action = openMenu) },
                    modifier = tileModifier
                )

                is FavouriteSlot.App -> {
                    val app = slot.app
                    val appTileColor = if (colorful && app.dominantColor != 0) {
                        androidx.compose.ui.graphics.Color(app.dominantColor).let {
                            if (transparentTiles) it.copy(alpha = 0.65f) else it
                        }
                    } else {
                        tileColor
                    }
                    val realPkg = app.shortcutPackage ?: app.packageName
                    // Shortcut tiles (e.g. a WhatsApp conversation) look up per-contact counts
                    // by their slot ID; regular tiles use the package name.
                    val isShortcutTile = app.shortcutId != null
                    val unreadCount = if (isShortcutTile) {
                        notificationCounts[slot.id] ?: 0
                    } else {
                        notificationCounts[realPkg] ?: 0
                    }
                    val faces = (if (isWide || isLarge) liveFacesWide[slot.id] else null) ?: liveFaces[slot.id].orEmpty()
                    val tileDescription = buildString {
                        append(app.label.lowercase())
                        if (!veiled) faces.forEach { face ->
                            append(", ").append(face.primary).append(' ').append(face.secondary)
                            if (face.third.isNotBlank()) append(' ').append(face.third)
                        }
                    }

                    val pressSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    LiveTileFlip(
                        faces = faces,
                        animate = animateLive,
                        index = index,
                        color = appTileColor,
                        interactionSource = pressSource,
                        wide = isWide || isLarge,
                        modifier = tileModifier
                            .semantics { contentDescription = tileDescription }
                            .combinedClickable(
                                interactionSource = pressSource,
                                indication = null, // no ripple (Meena UI)
                                onClick = { onLaunchApp(slot.id) }
                            )
                            .semantics { onLongClick(label = menuLabel, action = openMenu) }
                            .then(gesture)
                    ) {
                        // Shortcut tiles always show their full icon (contact photo); app tiles use glyph in monochrome.
                        val glyph = if (isMonochrome && !isShortcutTile && !colorful) app.glyphBitmap else null
                        val bitmap = glyph ?: app.iconBitmap
                        if (bitmap != null) {
                            if (isShortcutTile && glyph == null) {
                                // Contact shortcut: profile photo fills the whole tile
                                // (Windows Phone People tile behaviour)
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                // App tile: icon centred on accent background (WP8 style).
                                // The icon includes Android's adaptive mask and padding;
                                // it stays at a fixed size, never fills the tile.
                                val iconSize = when {
                                    isLarge && glyph != null -> 88.dp
                                    isLarge -> 72.dp
                                    isSmall && glyph != null -> 40.dp
                                    isSmall -> 32.dp
                                    glyph != null -> 56.dp
                                    else -> 44.dp
                                }
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(iconSize),
                                    colorFilter = if (glyph != null) ColorFilter.tint(my.hana.meena.theme.MeenaOnAccent) else null
                                )
                            }
                        }

                        // App Label: hidden on small tiles, unless the tile is wide
                        if (!isSmall || isWide || isLarge) {
                            Text(
                                text = app.label.lowercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = my.hana.meena.theme.MeenaOnAccent,
                                maxLines = 1,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(my.hana.meena.theme.MeenaSpacing.s)
                            )
                        }

                        // Unread count, Metro style: a plain number in the corner, no badge box.
                        // Bounces when the count changes.
                        if (unreadCount > 0) {
                            val countScale = remember { Animatable(1f) }
                            LaunchedEffect(unreadCount) {
                                if (unreadCount > 0) {
                                    countScale.snapTo(1.4f)
                                    countScale.animateTo(
                                        1f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            }
                            Text(
                                text = unreadCount.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = my.hana.meena.theme.MeenaOnAccent,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(my.hana.meena.theme.MeenaSpacing.s)
                                    .graphicsLayer {
                                        scaleX = countScale.value
                                        scaleY = countScale.value
                                    }
                            )
                        }
                    }
                }
            }
    }

    // Long press menu, for an app, shortcut, or group
    val menuId = selectedForMenu
    if (menuId != null) {
        val index = pinnedAppIds.indexOf(menuId)
        val isGroup = FavouriteRules.isGroup(menuId)
        val members = FavouriteRules.members(menuId).mapNotNull { id ->
            if (FavouriteRules.isShortcut(id)) {
                my.hana.meena.data.system.ShortcutRepository.getCachedShortcut(id)
            } else {
                InstalledAppsRepository.getCachedApp(id)
            }
        }
        if (index >= 0 && members.isNotEmpty()) {
            Dialog(onDismissRequest = { selectedForMenu = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MeenaBlack)
                        .padding(my.hana.meena.theme.MeenaSpacing.l)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)) {
                        Text(
                            text = if (isGroup) stringResource(R.string.favourites_group_title) else members.first().label.lowercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MeenaTextWhite
                        )
                        if (isGroup) {
                            Text(
                                text = members.joinToString(", ") { it.label.lowercase() },
                                style = MaterialTheme.typography.bodySmall,
                                color = my.hana.meena.theme.MeenaTextMuted
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
                            @Composable
                            fun MenuItem(text: String, color: Color = MeenaTextWhite, onClick: () -> Unit) {
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = color,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .metroClickable {
                                            selectedForMenu = null
                                            onClick()
                                        }
                                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                                )
                            }
                            if (isGroup && members.size < FavouriteRules.GROUP_MAX) {
                                MenuItem(stringResource(R.string.favourites_group_add)) { addingTo = menuId }
                            }
                            if (!isGroup) {
                                MenuItem(stringResource(R.string.favourites_make_group)) {
                                    val grouped = FavouriteRules.makeGroup(pinnedAppIds, index)
                                    onSetPinned(grouped)
                                    addingTo = grouped[index]
                                }
                                val wide = menuId in wideIds
                                val isLarge = menuId in largeIds
                                MenuItem(stringResource(if (wide) R.string.favourites_make_normal else R.string.favourites_make_wide)) {
                                    onSetWide(if (wide) wideIds - menuId else (wideIds + menuId).filter { it in pinnedAppIds })
                                    // Only remove from large when the tile is actually large (avoids a racing save)
                                    if (!wide && menuId in largeIds) onSetLarge(largeIds - menuId)
                                }
                                if (isLarge) {
                                    MenuItem(stringResource(R.string.favourites_make_normal)) {
                                        onSetLarge(largeIds - menuId)
                                    }
                                } else {
                                    MenuItem(stringResource(R.string.favourites_make_large)) {
                                        onSetLarge((largeIds + menuId).filter { it in pinnedAppIds })
                                        // Only remove from wide when the tile is actually wide (avoids a racing save)
                                        if (menuId in wideIds) onSetWide(wideIds - menuId)
                                    }
                                }
                            }
                            if (index > 0) {
                                MenuItem(stringResource(R.string.favourites_move_left)) { onMoveApp(index, index - 1) }
                            }
                            if (index < pinnedAppIds.size - 1) {
                                MenuItem(stringResource(R.string.favourites_move_right)) { onMoveApp(index, index + 1) }
                            }
                            if (true) {
                                MenuItem(stringResource(R.string.favourites_add_shortcut)) {
                                    shortcutPickApp = true
                                }
                            }
                            if (isGroup) {
                                MenuItem(stringResource(R.string.favourites_group_take_out)) { removingFrom = menuId }
                                MenuItem(stringResource(R.string.favourites_group_remove), MaterialTheme.colorScheme.error) {
                                    confirmRemoveGroup = menuId
                                }
                            } else {
                                MenuItem(stringResource(R.string.action_remove), MaterialTheme.colorScheme.error) {
                                    if (FavouriteRules.isShortcut(menuId)) {
                                        onSetPinned(pinnedAppIds - menuId)
                                    } else {
                                        onTogglePin(members.first().packageName)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Pick an app to add to a group: every installed app not already in it, with search.
    val addId = addingTo
    if (addId != null) {
        val members = FavouriteRules.members(addId)
        val choices = InstalledAppsRepository.cachedAppList()
            .filter { it.packageName !in members }
            .distinctBy { it.packageName }
        MetroListPicker(
            title = stringResource(R.string.favourites_group_add_title),
            items = choices.map { MetroPickerItem(key = it.packageName, title = it.label.lowercase()) },
            selectedKey = "",
            onSelect = { pkg ->
                val index = pinnedAppIds.indexOf(addId)
                if (index >= 0) {
                    val updated = FavouriteRules.addToGroup(pinnedAppIds, index, pkg)
                    if (updated == null) MetroMessage.show(groupFullMsg) else onSetPinned(updated)
                }
            },
            onDismiss = { addingTo = null },
            enableSearch = true
        )
    }

    // Pick an app to take out of a group.
    val takeOutId = removingFrom
    if (takeOutId != null) {
        val members = FavouriteRules.members(takeOutId).mapNotNull { InstalledAppsRepository.getCachedApp(it) }
        MetroListPicker(
            title = stringResource(R.string.favourites_group_take_out_title),
            items = members.map { MetroPickerItem(key = it.packageName, title = it.label.lowercase()) },
            selectedKey = "",
            onSelect = { pkg -> onSetPinned(FavouriteRules.remove(pinnedAppIds, pkg)) },
            onDismiss = { removingFrom = null },
            enableSearch = false
        )
    }

    val removeId = confirmRemoveGroup
    if (removeId != null) {
        MetroDialog(
            title = stringResource(R.string.favourites_group_remove_title),
            message = stringResource(R.string.favourites_group_remove_question),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                onSetPinned(pinnedAppIds - removeId)
                confirmRemoveGroup = null
            },
            onDismiss = { confirmRemoveGroup = null }
        )
    }

    // Step 1: pick an app that publishes shortcuts
    if (shortcutPickApp) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val apps = remember {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N_MR1) {
                my.hana.meena.data.system.ShortcutRepository.appsWithShortcuts(context)
            } else emptyList()
        }
        if (apps.isEmpty()) {
            shortcutPickApp = false
            val msg = stringResource(
                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N_MR1)
                    R.string.favourites_shortcuts_unavailable
                else R.string.favourites_no_shortcuts
            )
            MetroMessage.show(msg)
        } else {
            MetroListPicker(
                title = stringResource(R.string.favourites_pick_app),
                items = apps.map { MetroPickerItem(key = it.packageName, title = it.label.lowercase()) },
                selectedKey = "",
                onSelect = { pkg ->
                    shortcutPickApp = false
                    shortcutPickFrom = pkg
                },
                onDismiss = { shortcutPickApp = false },
                enableSearch = true
            )
        }
    }

    // Step 2: pick a shortcut from the chosen app
    val scPkg = shortcutPickFrom
    if (scPkg != null) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val shortcuts = remember(scPkg) {
            my.hana.meena.data.system.ShortcutRepository.queryShortcuts(context, scPkg)
        }
        if (shortcuts.isEmpty()) {
            shortcutPickFrom = null
            MetroMessage.show(stringResource(R.string.favourites_no_shortcuts))
        } else {
            MetroListPicker(
                title = stringResource(R.string.favourites_pick_shortcut),
                items = shortcuts.map { MetroPickerItem(key = it.packageName, title = it.label.lowercase()) },
                selectedKey = "",
                onSelect = { key ->
                    if (key !in pinnedAppIds) {
                        onSetPinned(pinnedAppIds + key)
                    }
                    shortcutPickFrom = null
                },
                onDismiss = { shortcutPickFrom = null },
                enableSearch = true
            )
        }
    }
}

/**
 * Lays out favourite slots in a 2D grid supporting mixed sizes: normal (1 by 1),
 * wide (2 by 1), and large (2 by 2). Tiles are placed at the first cell where they
 * fit, reading order. Uniform gaps between all tiles, exactly like Windows Phone 8.
 */
@Composable
private fun FavouriteGrid(
    slots: List<FavouriteSlot<my.hana.meena.data.system.DeviceAppInfo>>,
    perRow: Int,
    wideIds: List<String>,
    largeIds: List<String>,
    showAdd: Boolean,
    onAdd: () -> Unit,
    addColor: Color,
    onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    onHold: (index: Int) -> Unit = {},
    tile: @Composable (index: Int, slot: FavouriteSlot<my.hana.meena.data.system.DeviceAppInfo>, isWide: Boolean, isLarge: Boolean, modifier: Modifier, gesture: Modifier) -> Unit
) {
    val colSpans = slots.map { s ->
        when {
            s is FavouriteSlot.App && s.id in largeIds && perRow >= 2 -> 2
            s is FavouriteSlot.App && s.id in wideIds && perRow >= 2 -> 2
            else -> 1
        }
    }
    val rowSpans = slots.map { s ->
        if (s is FavouriteSlot.App && s.id in largeIds && perRow >= 2) 2 else 1
    }
    val allColSpans = colSpans + (if (showAdd) listOf(1) else emptyList())
    val allRowSpans = rowSpans + (if (showAdd) listOf(1) else emptyList())
    val placements = my.hana.meena.data.system.FavouriteRules.packGrid(
        allColSpans, allRowSpans, perRow, my.hana.meena.data.system.FavouriteRules.MAX_GRID_ROWS
    )
    val addPlaced = showAdd && placements.any { it.index == slots.size }

    val bounds = remember(slots) { androidx.compose.runtime.mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    var dragIndex by remember(slots) { mutableStateOf<Int?>(null) }
    var dragOffset by remember(slots) { mutableStateOf(Offset.Zero) }
    val slop = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
    val haptic = LocalHapticFeedback.current
    fun targetOf(from: Int): Int? {
        val start = bounds[from] ?: return null
        val point = start.center + dragOffset
        return bounds.entries.firstOrNull { (i, r) -> i != from && r.contains(point) }?.key
    }
    val target = dragIndex?.let { targetOf(it) }

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val gap = my.hana.meena.theme.MeenaSpacing.s
        val cell = (maxWidth - gap * (perRow - 1)) / perRow
        val totalGridRows = placements.maxOfOrNull { it.row + it.rowSpan } ?: return@BoxWithConstraints
        val totalHeight = cell * totalGridRows + gap * (totalGridRows - 1)

        Box(modifier = Modifier.fillMaxWidth().height(totalHeight)) {
            placements.forEach { p ->
                val i = p.index
                val xOff = (cell + gap) * p.col
                val yOff = (cell + gap) * p.row
                val w = cell * p.colSpan + gap * (p.colSpan - 1)
                val h = cell * p.rowSpan + gap * (p.rowSpan - 1)

                if (i < slots.size) {
                    val isWide = p.colSpan >= 2 && p.rowSpan == 1
                    val isLarge = p.colSpan >= 2 && p.rowSpan >= 2
                    val dragging = dragIndex == i
                    val dragModifier = Modifier
                        .offset(x = xOff, y = yOff)
                        .size(width = w, height = h)
                        .onGloballyPositioned { bounds[i] = it.boundsInRoot() }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            if (dragging) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                scaleX = 1.05f
                                scaleY = 1.05f
                            }
                            alpha = if (target == i) 0.5f else 1f
                        }
                    val gesture = Modifier
                        .pointerInput(slots[i].id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragIndex = i
                                    dragOffset = Offset.Zero
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount
                                },
                                onDragEnd = {
                                    val moved = dragOffset.getDistance() > slop * 2
                                    val to = targetOf(i)
                                    dragIndex = null
                                    dragOffset = Offset.Zero
                                    when {
                                        !moved -> onHold(i)
                                        to != null -> onMove(i, to)
                                    }
                                },
                                onDragCancel = {
                                    dragIndex = null
                                    dragOffset = Offset.Zero
                                }
                            )
                        }
                    androidx.compose.runtime.key(slots[i].id) {
                        tile(i, slots[i], isWide, isLarge, dragModifier, gesture)
                    }
                } else if (addPlaced && i == slots.size) {
                    val addSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val addPressed by addSource.collectIsPressedAsState()
                    val addTurn by androidx.compose.animation.core.animateFloatAsState(if (addPressed) 90f else 0f, label = "addTurn")
                    Box(
                        modifier = Modifier
                            .offset(x = xOff, y = yOff)
                            .size(width = w, height = h)
                            .background(addColor.copy(alpha = 0.2f))
                            .metroClickable(interactionSource = addSource, onClick = onAdd),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_thin_add),
                            contentDescription = stringResource(R.string.favourites_add),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer { rotationZ = addTurn }
                        )
                    }
                }
            }
        }
    }
}

/**
 * One favourite slot split into four small tiles, Windows Phone style. Each small tile opens its
 * own app; a spare one adds an app. The gaps are drawn, so every small tile keeps its full
 * quarter of the slot as a touch target. Long press anywhere opens the group menu.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun GroupTile(
    apps: List<DeviceAppInfo>,
    color: Color,
    isMonochrome: Boolean,
    notificationCounts: Map<String, Int>,
    onLaunchApp: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    /** Hold and drag for the whole group, added to every small tile after its own click. */
    gesture: Modifier = Modifier
) {
    val gap = my.hana.meena.theme.MeenaSpacing.s
    val addLabel = stringResource(R.string.favourites_group_add)
    Column(modifier = modifier) {
        for (row in 0 until 2) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                for (col in 0 until 2) {
                    val app = apps.getOrNull(row * 2 + col)
                    val unread = app?.let { notificationCounts[it.packageName] } ?: 0
                    val description = when {
                        app == null -> addLabel
                        unread > 0 -> "${app.label.lowercase()}, $unread"
                        else -> app.label.lowercase()
                    }
                    val fill = if (app == null) color.copy(alpha = 0.2f) else color
                    val miniInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val miniPressed by miniInteraction.collectIsPressedAsState()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .drawBehind {
                                // Half the gap on the inner sides only, so the group lines up with whole tiles.
                                val half = gap.toPx() / 2f
                                val left = if (col == 1) half else 0f
                                val right = if (col == 0) half else 0f
                                val top = if (row == 1) half else 0f
                                val bottom = if (row == 0) half else 0f
                                drawRect(fill, Offset(left, top), Size(size.width - left - right, size.height - top - bottom))
                            }
                            .semantics { contentDescription = description }
                            .metroPressEffect(isPressed = miniPressed)
                            .combinedClickable(
                                interactionSource = miniInteraction,
                                indication = null,
                                onClick = { if (app != null) onLaunchApp(app.packageName) else onAdd() }
                            )
                            .then(gesture),
                        contentAlignment = Alignment.Center
                    ) {
                        if (app == null) {
                            androidx.compose.material3.Icon(
                                painter = androidx.compose.ui.res.painterResource(R.drawable.ic_thin_add),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            val glyph = if (isMonochrome) app.glyphBitmap else null
                            val bitmap = glyph ?: app.iconBitmap
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    modifier = Modifier.size(if (glyph != null) 28.dp else 24.dp),
                                    colorFilter = if (glyph != null) ColorFilter.tint(my.hana.meena.theme.MeenaOnAccent) else null
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
