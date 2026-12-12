@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lakefront.tvlauncher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.lakefront.tvlauncher.R
import com.lakefront.tvlauncher.logic.AppEntry
import com.lakefront.tvlauncher.logic.ComponentKey
import com.lakefront.tvlauncher.logic.GtvLayout
import com.lakefront.tvlauncher.logic.Poster
import com.lakefront.tvlauncher.logic.PosterRow
import com.lakefront.tvlauncher.logic.TvSnapshot
import com.lakefront.tvlauncher.logic.TvUnavailable
import com.lakefront.tvlauncher.ui.components.LakeCard
import com.lakefront.tvlauncher.ui.components.PosterCard
import com.lakefront.tvlauncher.ui.components.PublisherIcon
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.lakefront.tvlauncher.ui.components.TvBanner

internal val GtvInset = 56.dp

private data class HomeApp(
    val key: String,
    val entry: AppEntry? = null,
    val title: Int? = null,
    val icon: ImageVector? = null,
)

@Composable
internal fun HomeScreen(
    state: LauncherUiState,
    requesters: MutableMap<String, FocusRequester>,
    activeTab: FocusRequester,
    focusSignal: FocusSignal?,
    focusEnabled: Boolean = true,
    scrollEnabled: Boolean = true,
    contentDimmed: Boolean = false,
    scrollOffset: Animatable<Float, AnimationVector1D>,
    onPoster: (Poster) -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenStore: () -> Unit,
    onOpenAdd: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onPinMenu: (ComponentKey) -> Unit,
    onHomeFocus: (String) -> Unit,
    onRequestFocus: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val posters = remember(state.tv) {
        (state.tv as? TvSnapshot.Ready)?.rows.orEmpty().filter { it.posters.isNotEmpty() }
    }
    val sections = remember(posters) { GtvLayout.shelves(posters) }
    val apps = remember(state.apps, state.pins, state.files.tile, state.store.tile) {
        val byKey = state.apps.associateBy { it.key }
        buildList {
            val pins = state.pins.mapNotNull { byKey[it] }
            addAll(pins.map { HomeApp("pin:${it.id}", it) })
            if (pins.size < 6) {
                val skip = pins.mapTo(mutableSetOf()) { it.packageName }
                state.files.tile?.let { skip.add(it.packageName) }
                state.store.tile?.let { skip.add(it.packageName) }
                addAll(state.apps.asSequence()
                    .sortedBy { homeSuggestionOrder(it.packageName) }
                    .filter { skip.add(it.packageName) }
                    .take(6 - pins.size)
                    .map { HomeApp("suggested:${it.id}", it) })
            }
            add(HomeApp("tile:files", state.files.tile, R.string.file_manager, LakeIcons.Folder))
            add(HomeApp("tile:store", state.store.tile, R.string.app_store, LakeIcons.Bag))
            add(HomeApp("tile:add", title = R.string.add, icon = LakeIcons.Plus))
            add(HomeApp("tile:all", title = R.string.all_apps, icon = LakeIcons.AllApps))
        }
    }
    val focusedKey = remember { mutableStateOf<String?>(null) }
    val rowMemory = remember { mutableStateMapOf<String, String>() }
    val liveKey = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val liveSection = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val lastVerticalAt = remember { LongArray(1) }
    val currentOnHomeFocus by rememberUpdatedState(onHomeFocus)
    val currentScrollEnabled by rememberUpdatedState(scrollEnabled)
    val currentApps by rememberUpdatedState(apps)
    val currentPosters by rememberUpdatedState(posters)
    val trackFocus = remember {
        { key: String ->
            if (currentScrollEnabled) focusedKey.value = key
            liveKey.set(key)
            val section = if (currentApps.any { it.key == key }) {
                GtvLayout.HOME_APPS
            } else {
                currentPosters.firstOrNull { row -> row.posters.any { it.id == key } }?.id
            }
            liveSection.set(section)
            if (section != null) rowMemory[section] = key
            currentOnHomeFocus(key)
        }
    }
    val matchedSection = remember(focusSignal, apps, posters) {
        val key = focusSignal?.key
        when {
            apps.any { it.key == key } -> GtvLayout.HOME_APPS
            else -> posters.firstOrNull { row -> row.posters.any { it.id == key } }?.id
        }
    }
    val isMissingContent = focusSignal?.key?.let {
        !it.startsWith("nav:") && !it.startsWith("status:") && matchedSection == null
    } == true
    val appFocus = if (isMissingContent) focusSignal?.copy(key = apps.first().key) else focusSignal
    if (posters.isEmpty()) {
        Column(modifier.fillMaxSize().padding(top = 94.dp), verticalArrangement = Arrangement.Bottom) {
            Text(
                stringResource(
                    if (state.tvLoading) R.string.loading_programs
                    else when ((state.tv as? TvSnapshot.Unavailable)?.reason) {
                        TvUnavailable.PermissionDenied -> R.string.permission_tv
                        TvUnavailable.ProviderMissing -> R.string.provider_tv
                        TvUnavailable.Unknown -> R.string.unknown_tv
                        else -> R.string.gtv_no_recommendations
                    },
                ),
                Modifier.padding(start = GtvInset, end = GtvInset, bottom = 20.dp),
                color = Color(0xFFBCC8D6), fontSize = 14.sp, maxLines = 2,
            )
            HomeApps(apps, state.bannerRevision, requesters, activeTab, null, focusEnabled, false, appFocus, trackFocus,
                onOpenAllApps, onOpenFiles, onOpenStore, onOpenAdd, onLaunch, onPinMenu)
            androidx.compose.foundation.layout.Spacer(Modifier.height(28.dp))
        }
        return
    }

    val sectionTops = remember { mutableStateMapOf<String, Float>() }
    val sectionSizes = remember { mutableStateMapOf<String, Float>() }
    val contentHeight = remember { mutableStateOf(0) }
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val viewportPx = with(LocalDensity.current) { maxHeight.toPx() }
        val maxScroll = (contentHeight.value - viewportPx).coerceAtLeast(0f)
        val focusedSection = remember(focusedKey.value, apps, posters) {
            val key = focusedKey.value
            when {
                key == null -> null
                apps.any { it.key == key } -> GtvLayout.HOME_APPS
                else -> posters.firstOrNull { row -> row.posters.any { it.id == key } }?.id
            }
        }
        // GTV pushes the focused shelf to the top: title lands ~149px below the edge,
        // which is 91dp above the shelf's (untranslated) title box.
        val topAlign = with(LocalDensity.current) { 88.dp.toPx() }
        val target = remember(
            focusedSection,
            maxScroll,
            sectionTops.toMap(),
        ) {
            val section = focusedSection ?: return@remember 0f
            if (section == sections.firstOrNull()) return@remember 0f
            val top = sectionTops[section] ?: return@remember scrollOffset.value
            (top - topAlign).coerceIn(0f, maxScroll)
        }
        LaunchedEffect(target) {
            if (abs(target - scrollOffset.value) > 0.5f) {
                scrollOffset.animateTo(target, tween(200, easing = FastOutSlowInEasing))
            }
        }
        val moveRow: (String, Int, Boolean) -> Boolean = moveRow@ { section, delta, repeat ->
            // GTV walks rows at roughly 3 per second while a direction key is held;
            // ignore repeats that arrive faster than one row scroll (~300ms).
            val now = android.os.SystemClock.uptimeMillis()
            if (repeat && now - lastVerticalAt[0] < 300) return@moveRow true
            lastVerticalAt[0] = now
            // Use the synchronously tracked section so quick repeated UP/DOWN presses
            // do not act on a stale composition state.
            val index = sections.indexOf(liveSection.get() ?: section)
            if (index < 0) {
                false
            } else {
                val targetIndex = index + delta
                when {
                    targetIndex < 0 -> {
                        activeTab.requestFocus()
                        true
                    }
                    targetIndex >= sections.size -> true
                    else -> {
                        val targetSection = sections[targetIndex]
                        val firstKey = if (targetSection == GtvLayout.HOME_APPS) {
                            apps.firstOrNull()?.key
                        } else {
                            posters.firstOrNull { it.id == targetSection }?.posters?.firstOrNull()?.id
                        }
                        // Restore the row's last focused card, like GTV does in both
                        // directions; fall back to the first card when the row is new.
                        val targetKey = rowMemory[targetSection] ?: firstKey
                        if (targetKey != null) {
                            val requester = requesters[targetKey]
                            if (requester != null) runCatching { requester.requestFocus() }
                            if (requester == null || liveKey.get() != targetKey) {
                                onRequestFocus(targetKey)
                            }
                            true
                        } else {
                            false
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = -scrollOffset.value }
                .onGloballyPositioned { contentHeight.value = it.size.height },
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Spacer(Modifier.height(108.dp))
            sections.forEach { section ->
                val titleActive = !contentDimmed && section == focusedSection
                Box(
                    Modifier.fillMaxWidth().onGloballyPositioned { coords ->
                        sectionTops[section] = coords.positionInParent().y
                        sectionSizes[section] = coords.size.height.toFloat()
                    },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        val up = if (section == sections.first()) activeTab else null
                        val below = if (section == sections.last()) FocusRequester.Cancel else null
                        if (section == GtvLayout.HOME_APPS) {
                            HomeApps(apps, state.bannerRevision, requesters, up, below, focusEnabled, titleActive, appFocus, trackFocus,
                                onOpenAllApps, onOpenFiles, onOpenStore, onOpenAdd, onLaunch, onPinMenu,
                                onVerticalMove = { delta, repeat -> moveRow(section, delta, repeat) })
                        } else {
                            val row = posters.first { it.id == section }
                            PublisherRow(row, requesters, up, below, focusEnabled, titleActive, focusSignal, trackFocus, onPoster,
                                onVerticalMove = { delta, repeat -> moveRow(section, delta, repeat) })
                        }
                        Spacer(Modifier.height(44.dp))
                    }
                    if (!titleActive) {
                        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.42f)))
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun PublisherRow(
    row: PosterRow,
    requesters: MutableMap<String, FocusRequester>,
    up: FocusRequester?,
    below: FocusRequester?,
    focusEnabled: Boolean,
    titleActive: Boolean,
    signal: FocusSignal?,
    onFocused: (String) -> Unit,
    onPoster: (Poster) -> Unit,
    onVerticalMove: (Int, Boolean) -> Boolean = { _, _ -> false },
) {
    val layout = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lastAcceptedAt = remember { LongArray(1) }
    val suppressSnap = remember { booleanArrayOf(false) }
    val insetPx = with(LocalDensity.current) { GtvInset.toPx() }
    val spacingPx = with(LocalDensity.current) { 18.dp.toPx() }
    var focusedPoster by remember { mutableStateOf<Poster?>(null) }
    LaunchedEffect(signal?.nonce) {
        val target = signal?.key ?: return@LaunchedEffect
        val index = row.posters.indexOfFirst { it.id == target }
        if (index < 0) return@LaunchedEffect
        if (requesters[target] == null) layout.animateScrollToItem(index)
        if (index == 0) layout.animateScrollToItem(0)
        focusWhenPlaced(requesters, target)
    }
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else when (event.key) {
                Key.DirectionDown -> onVerticalMove(1, event.nativeKeyEvent.repeatCount > 0)
                Key.DirectionUp -> onVerticalMove(-1, event.nativeKeyEvent.repeatCount > 0)
                else -> false
            }
        },
    ) {
        ShelfTitle(row.title, active = titleActive, packageName = row.packageName)
        LazyRow(
            state = layout,
            modifier = Modifier.fillMaxWidth().focusGroup(),
            contentPadding = PaddingValues(horizontal = GtvInset, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(row.posters, key = { _, poster -> poster.id }) { index, poster ->
                val requester = registeredFocus(requesters, poster.id)
                PosterCard(
                    poster = poster,
                    modifier = Modifier.testTag(poster.id).focusRequester(requester)
                        .shelfEdges(index, row.posters.size, up, below)
                        .then(if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false })
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                (event.key == Key.DirectionLeft || event.key == Key.DirectionRight) &&
                                event.nativeKeyEvent.repeatCount > 0
                            ) {
                                val now = event.nativeKeyEvent.eventTime
                                if (now - lastAcceptedAt[0] >= 90) {
                                    lastAcceptedAt[0] = now
                                    val target = if (event.key == Key.DirectionRight) index + 1 else index - 1
                                    if (target in row.posters.indices) {
                                        val targetKey = row.posters[target].id
                                        suppressSnap[0] = true
                                        val requester = requesters[targetKey]
                                        val focusedNow = requester != null &&
                                            runCatching { requester.requestFocus() }.isSuccess
                                        if (!focusedNow) suppressSnap[0] = false
                                        scope.launch {
                                            val first = layout.layoutInfo.visibleItemsInfo.firstOrNull()
                                            if (first != null) {
                                                val pitch = first.size + spacingPx
                                                val delta = first.offset - insetPx + (target - first.index) * pitch
                                                if (abs(delta) > 1f) {
                                                    layout.animateScrollBy(
                                                        delta,
                                                        tween(80, easing = FastOutSlowInEasing),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                return@onPreviewKeyEvent true
                            }
                            if (event.type != KeyEventType.KeyDown) {
                                false
                            } else if (event.key == Key.DirectionLeft && index == 0) {
                                if (layout.firstVisibleItemIndex != 0 || layout.firstVisibleItemScrollOffset != 0) {
                                    scope.launch { layout.animateScrollToItem(0) }
                                    true
                                } else false
                            } else if (event.key == Key.DirectionRight && index == row.posters.lastIndex) {
                                val info = layout.layoutInfo.visibleItemsInfo.lastOrNull()
                                val aligned = info?.index == index &&
                                    info.offset + info.size <= layout.layoutInfo.viewportEndOffset
                                if (!aligned) {
                                    scope.launch { layout.animateScrollToItem(index) }
                                    true
                                } else false
                            } else {
                                false
                            }
                        },
                    onClick = { onPoster(poster) },
                    onFocused = {
                        focusedPoster = poster
                        onFocused(poster.id)
                        if (suppressSnap[0]) {
                            suppressSnap[0] = false
                        } else if (layout.firstVisibleItemIndex != index || layout.firstVisibleItemScrollOffset != 0) {
                            // GTV keeps the focused card pinned to the left inset.
                            scope.launch { layout.animateScrollToItem(index) }
                        }
                    },
                )
            }
        }
        if (titleActive) {
            val caption = focusedPoster?.let {
                if (it.detail.isNullOrBlank()) it.title else "${it.title} - ${it.detail}"
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(start = GtvInset, end = GtvInset),
            ) {
                if (!caption.isNullOrBlank()) {
                    Text(
                        text = caption,
                        color = Color(0xFFDDE5EE),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeApps(
    apps: List<HomeApp>,
    revision: Map<String, Int>,
    requesters: MutableMap<String, FocusRequester>,
    up: FocusRequester?,
    below: FocusRequester?,
    focusEnabled: Boolean,
    titleActive: Boolean,
    signal: FocusSignal?,
    onFocused: (String) -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenStore: () -> Unit,
    onOpenAdd: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onPinMenu: (ComponentKey) -> Unit,
    onVerticalMove: (Int, Boolean) -> Boolean = { _, _ -> false },
) {
    val layout = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lastAcceptedAt = remember { LongArray(1) }
    val suppressSnap = remember { booleanArrayOf(false) }
    val insetPx = with(LocalDensity.current) { GtvInset.toPx() }
    val spacingPx = with(LocalDensity.current) { 10.dp.toPx() }
    // When pins/suggestions arrive they are prepended to the fixed tiles; LazyRow would
    // otherwise keep the tiles anchored and scroll the row to its end. Reset to the start.
    val headKey = apps.firstOrNull()?.key
    LaunchedEffect(headKey) {
        if (layout.firstVisibleItemIndex != 0 || layout.firstVisibleItemScrollOffset != 0) {
            layout.scrollToItem(0)
        }
    }
    LaunchedEffect(signal?.nonce, signal?.key) {
        val target = signal?.key ?: return@LaunchedEffect
        val index = apps.indexOfFirst { it.key == target }
        if (index < 0) return@LaunchedEffect
        if (requesters[target] == null) layout.animateScrollToItem(index)
        if (index == 0) layout.animateScrollToItem(0)
        focusWhenPlaced(requesters, target)
    }
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else when (event.key) {
                Key.DirectionDown -> onVerticalMove(1, event.nativeKeyEvent.repeatCount > 0)
                Key.DirectionUp -> onVerticalMove(-1, event.nativeKeyEvent.repeatCount > 0)
                else -> false
            }
        },
    ) {
        ShelfTitle(stringResource(R.string.gtv_your_apps), active = titleActive)
        LazyRow(
            state = layout,
            modifier = Modifier.fillMaxWidth().focusGroup(),
            contentPadding = PaddingValues(horizontal = GtvInset, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(apps, key = { _, app -> app.key }) { index, app ->
                val requester = registeredFocus(requesters, app.key)
                val label = app.entry?.label ?: app.title?.let { stringResource(it) }.orEmpty()
                val pinned = app.key.startsWith("pin:") && app.entry != null
                LakeCard(
                    onClick = {
                        when (app.key) {
                            "tile:files" -> onOpenFiles()
                            "tile:store" -> onOpenStore()
                            "tile:add" -> onOpenAdd()
                            "tile:all" -> onOpenAllApps()
                            else -> app.entry?.let(onLaunch)
                        }
                    },
                    onLongClick = if (pinned) ({ app.entry?.let { onPinMenu(it.key) } }) else null,
                    modifier = Modifier.testTag(app.key).width(125.dp).height(68.dp)
                        .focusRequester(requester).shelfEdges(index, apps.size, up, below)
                        .then(if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false })
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                (event.key == Key.DirectionLeft || event.key == Key.DirectionRight) &&
                                event.nativeKeyEvent.repeatCount > 0
                            ) {
                                val now = event.nativeKeyEvent.eventTime
                                if (now - lastAcceptedAt[0] >= 90) {
                                    lastAcceptedAt[0] = now
                                    val target = if (event.key == Key.DirectionRight) index + 1 else index - 1
                                    if (target in apps.indices) {
                                        val targetKey = apps[target].key
                                        suppressSnap[0] = true
                                        val requester = requesters[targetKey]
                                        val focusedNow = requester != null &&
                                            runCatching { requester.requestFocus() }.isSuccess
                                        if (!focusedNow) suppressSnap[0] = false
                                        scope.launch {
                                            val first = layout.layoutInfo.visibleItemsInfo.firstOrNull()
                                            if (first != null) {
                                                val pitch = first.size + spacingPx
                                                val delta = first.offset - insetPx + (target - first.index) * pitch
                                                if (abs(delta) > 1f) {
                                                    layout.animateScrollBy(
                                                        delta,
                                                        tween(80, easing = FastOutSlowInEasing),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                return@onPreviewKeyEvent true
                            }
                            if (event.type != KeyEventType.KeyDown) {
                                false
                            } else if (event.key == Key.DirectionLeft && index == 0) {
                                if (layout.firstVisibleItemIndex != 0 || layout.firstVisibleItemScrollOffset != 0) {
                                    scope.launch { layout.animateScrollToItem(0) }
                                    true
                                } else false
                            } else if (event.key == Key.DirectionRight && index == apps.lastIndex) {
                                val info = layout.layoutInfo.visibleItemsInfo.lastOrNull()
                                val aligned = info?.index == index &&
                                    info.offset + info.size <= layout.layoutInfo.viewportEndOffset
                                if (!aligned) {
                                    scope.launch { layout.animateScrollToItem(index) }
                                    true
                                } else false
                            } else {
                                false
                            }
                        }
                        .semantics { contentDescription = label },
                    shape = RoundedCornerShape(12.dp),
                    focusedScale = 1f,
                    container = Color(0xFF273750),
                    clipContent = false,
                    onFocused = {
                        onFocused(app.key)
                        if (suppressSnap[0]) {
                            suppressSnap[0] = false
                        } else if (layout.firstVisibleItemIndex != index || layout.firstVisibleItemScrollOffset != 0) {
                            scope.launch { layout.animateScrollToItem(index) }
                        }
                    },
                ) {
                    if (app.entry != null) {
                        TvBanner(app.entry, revision[app.entry.packageName] ?: 0)
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(app.icon ?: LakeIcons.AllApps, null, Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfTitle(title: String, active: Boolean, packageName: String? = null) {
    val scale = animateFloatAsState(
        targetValue = if (active) 1.18f else 0.92f,
        animationSpec = tween(160),
        label = "shelfTitleScale",
    )
    val liftPx = with(LocalDensity.current) { 18.dp.toPx() }
    Row(
        modifier = Modifier
            .padding(start = GtvInset, end = GtvInset, bottom = 5.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                transformOrigin = TransformOrigin(0f, 0.5f)
                // GTV lifts the active shelf title while its cards stay in place.
                translationY = -liftPx * ((scale.value - 0.92f) / 0.26f).coerceIn(0f, 1f)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (packageName != null) {
            PublisherIcon(
                packageName,
                Modifier.size(14.dp).graphicsLayer { alpha = if (active) 1f else 0.7f },
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            title,
            color = if (active) Color.White else Color(0xFF8B96A5),
            fontSize = 18.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun Modifier.shelfEdges(
    index: Int,
    count: Int,
    above: FocusRequester?,
    below: FocusRequester? = null,
): Modifier =
    focusProperties {
        if (index == 0) left = FocusRequester.Cancel
        if (index == count - 1) right = FocusRequester.Cancel
        if (above != null) up = above
        if (below != null) down = below
    }
