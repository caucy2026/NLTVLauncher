package com.lakefront.tvlauncher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun registeredFocus(map: MutableMap<String, FocusRequester>, key: String): FocusRequester {
    val requester = remember(key) { FocusRequester() }
    DisposableEffect(map, key, requester) {
        map[key] = requester
        onDispose { if (map[key] === requester) map.remove(key) }
    }
    return requester
}

/** Lazy item registration happens after it is composed, never against a stale focus node. */
internal suspend fun focusWhenPlaced(map: Map<String, FocusRequester>, key: String): Boolean {
    val requester = map[key] ?: withTimeoutOrNull(350) {
        snapshotFlow { map[key] }.filterNotNull().first()
    } ?: return false
    return runCatching { requester.requestFocus(); true }.getOrDefault(false)
}
