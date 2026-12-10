@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lakefront.tvlauncher.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    onPoster: (Poster) -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenStore: () -> Unit,
    onOpenAdd: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onPinMenu: (ComponentKey) -> Unit,
    onHomeFocus: (String) -> Unit,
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
    val columns = rememberLazyListState()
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
    val focusSection = if (isMissingContent) GtvLayout.HOME_APPS else matchedSection
    LaunchedEffect(appFocus?.nonce, focusSection) {
        if (focusSection != null && requesters[appFocus?.key] == null) {
            val index = sections.indexOf(focusSection)
            if (index >= 0 && columns.layoutInfo.visibleItemsInfo.none { it.key == focusSection }) {
                columns.scrollToItem(index)
            }
        }
    }

    if (posters.isEmpty()) {
        Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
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
            HomeApps(apps, state.bannerRevision, requesters, activeTab, appFocus, onHomeFocus,
                onOpenAllApps, onOpenFiles, onOpenStore, onOpenAdd, onLaunch, onPinMenu)
            androidx.compose.foundation.layout.Spacer(Modifier.height(28.dp))
        }
        return
    }

    LazyColumn(
        state = columns,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        items(sections, key = { it }, contentType = { if (it == GtvLayout.HOME_APPS) "apps" else "posters" }) { section ->
            val up = if (section == sections.first()) activeTab else null
            if (section == GtvLayout.HOME_APPS) {
                HomeApps(apps, state.bannerRevision, requesters, up, appFocus, onHomeFocus,
                    onOpenAllApps, onOpenFiles, onOpenStore, onOpenAdd, onLaunch, onPinMenu)
            } else {
                val row = posters.first { it.id == section }
                PublisherRow(row, requesters, up, focusSignal, onHomeFocus, onPoster)
            }
        }
    }
}

@Composable
private fun PublisherRow(
    row: PosterRow,
    requesters: MutableMap<String, FocusRequester>,
    up: FocusRequester?,
    signal: FocusSignal?,
    onFocused: (String) -> Unit,
    onPoster: (Poster) -> Unit,
) {
    val layout = rememberLazyListState()
    LaunchedEffect(signal?.nonce) {
        val target = signal?.key ?: return@LaunchedEffect
        val index = row.posters.indexOfFirst { it.id == target }
        if (index < 0) return@LaunchedEffect
        if (requesters[target] == null) layout.scrollToItem(index)
        focusWhenPlaced(requesters, target)
    }
    Column(Modifier.fillMaxWidth()) {
        ShelfTitle(row.title)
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
                    modifier = Modifier.testTag(poster.id).focusRequester(requester).shelfEdges(index, row.posters.size, up),
                    onClick = { onPoster(poster) },
                    onFocused = { onFocused(poster.id) },
                    instantFocus = true,
                )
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
    signal: FocusSignal?,
    onFocused: (String) -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenStore: () -> Unit,
    onOpenAdd: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onPinMenu: (ComponentKey) -> Unit,
) {
    val layout = rememberLazyListState()
    LaunchedEffect(signal?.nonce, signal?.key) {
        val target = signal?.key ?: return@LaunchedEffect
        val index = apps.indexOfFirst { it.key == target }
        if (index < 0) return@LaunchedEffect
        if (requesters[target] == null) layout.scrollToItem(index)
        focusWhenPlaced(requesters, target)
    }
    Column(Modifier.fillMaxWidth()) {
        ShelfTitle(stringResource(R.string.gtv_your_apps))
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
                        .focusRequester(requester).shelfEdges(index, apps.size, up)
                        .semantics { contentDescription = label },
                    shape = RoundedCornerShape(12.dp),
                    focusedScale = 1f,
                    container = Color(0xFF273750),
                    onFocused = { onFocused(app.key) },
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
private fun ShelfTitle(title: String) {
    Text(
        title,
        Modifier.padding(start = GtvInset, end = GtvInset, bottom = 5.dp),
        color = Color(0xFFD0D8E2), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

private fun Modifier.shelfEdges(index: Int, count: Int, above: FocusRequester?): Modifier =
    focusProperties {
        if (index == 0) left = FocusRequester.Cancel
        if (index == count - 1) right = FocusRequester.Cancel
        if (above != null) up = above
    }
