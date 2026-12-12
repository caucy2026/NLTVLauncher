@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lakefront.tvlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.lakefront.tvlauncher.R
import com.lakefront.tvlauncher.logic.RadioState
import com.lakefront.tvlauncher.logic.SystemStatus
import com.lakefront.tvlauncher.ui.components.LakeCard

internal const val HOME_TAB = "nav:home"
internal const val APPS_TAB = "nav:apps"
internal const val WALLPAPER = "status:wallpaper"
internal const val SETTINGS = "status:settings"
internal const val WIFI = "status:wifi"
internal const val USB = "status:usb"

@Composable
internal fun GtvHeader(
    screen: Screen,
    status: SystemStatus,
    homeTab: FocusRequester,
    appsTab: FocusRequester,
    requesters: MutableMap<String, FocusRequester>,
    onSelectHome: () -> Unit,
    onSelectApps: () -> Unit,
    onEnterContent: () -> Unit,
    onFocus: (String) -> Unit,
    currentFocus: () -> String,
    onWallpaper: () -> Unit,
    onSettings: () -> Unit,
    onWifi: () -> Unit,
    onUsb: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wallpaper = registeredFocus(requesters, WALLPAPER)
    val settings = registeredFocus(requesters, SETTINGS)
    val wifi = registeredFocus(requesters, WIFI)
    val usb = registeredFocus(requesters, USB)
    val firstStatus = if (status.usbMounted) usb else wallpaper
    LaunchedEffect(status.usbMounted, status.wifi) {
        if (!status.usbMounted && currentFocus() == USB) wallpaper.requestFocus()
        if (status.wifi == RadioState.Absent && currentFocus() == WIFI) settings.requestFocus()
    }

    Row(
        modifier = modifier.height(94.dp).padding(horizontal = GtvInset),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.background(Color(0xFF262A2F), shape).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            NavTab(
                HOME_TAB, stringResource(R.string.gtv_home), screen == Screen.Home, homeTab,
                left = FocusRequester.Cancel, right = appsTab,
                onClick = onSelectHome,
                onFocused = { onFocus(HOME_TAB) },
                onDown = onEnterContent,
            )
            NavTab(
                APPS_TAB, stringResource(R.string.apps), screen != Screen.Home, appsTab,
                left = homeTab, right = firstStatus,
                onClick = onSelectApps,
                onFocused = { onFocus(APPS_TAB) },
                onDown = onEnterContent,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (status.usbMounted) {
                StatusControl(
                    USB, LakeIcons.Usb, R.string.cd_usb, usb, appsTab, wallpaper, onUsb, onEnterContent,
                    onFocused = { onFocus(USB) },
                )
            }
            StatusControl(
                WALLPAPER, LakeIcons.Image, R.string.cd_wallpaper, wallpaper, if (status.usbMounted) usb else appsTab,
                settings, onWallpaper, onEnterContent, onFocused = { onFocus(WALLPAPER) },
            )
            StatusControl(
                SETTINGS, LakeIcons.Settings, R.string.cd_settings, settings, wallpaper,
                if (status.wifi == RadioState.Absent) FocusRequester.Cancel else wifi,
                onSettings, onEnterContent, onFocused = { onFocus(SETTINGS) },
            )
            if (status.wifi != RadioState.Absent) {
                StatusControl(
                    WIFI, if (status.wifi == RadioState.Off) LakeIcons.WifiOff else LakeIcons.Wifi,
                    R.string.cd_wifi, wifi, settings, FocusRequester.Cancel, onWifi, onEnterContent,
                    onFocused = { onFocus(WIFI) },
                )
            }
            Text(
                status.time, Modifier.padding(start = 16.dp).widthIn(min = 42.dp),
                color = Color(0xFFF2F6FF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }

}

@Composable
private fun NavTab(
    key: String,
    title: String,
    active: Boolean,
    requester: FocusRequester,
    left: FocusRequester,
    right: FocusRequester,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    onDown: () -> Unit,
) {
    val activeAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(150),
        label = "tabActive",
    )
    LakeCard(
        onClick = onClick,
        modifier = Modifier.testTag(key).focusRequester(requester).focusProperties {
            this.left = left
            this.right = right
            up = FocusRequester.Cancel
        }.directionDown(onDown).semantics { selected = active }.drawBehind {
            val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = Color(0xFF262A2F), cornerRadius = radius)
            val alpha = activeAlpha.value
            if (alpha > 0.01f) {
                drawRoundRect(
                    color = Color(0xFFD3E3F0).copy(alpha = alpha),
                    cornerRadius = radius,
                )
            }
        },
        shape = RoundedCornerShape(50),
        focusedScale = 1f,
        clipContent = false,
        container = Color.Transparent,
        onFocused = onFocused,
        ringPad = 0.dp,
    ) {
        Box(Modifier.height(33.dp).widthIn(min = 62.dp).padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center) {
            Text(title, fontSize = 15.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) Color(0xFF182632) else Color(0xFFF2F6FF), maxLines = 1)
        }
    }
}

@Composable
private fun StatusControl(
    key: String,
    icon: ImageVector,
    description: Int,
    requester: FocusRequester,
    left: FocusRequester,
    right: FocusRequester,
    onClick: () -> Unit,
    onDown: () -> Unit,
    onFocused: () -> Unit,
) {
    LakeCard(
        onClick = onClick,
        modifier = Modifier.testTag(key).size(28.dp).focusRequester(requester).focusProperties {
            this.left = left
            this.right = right
            up = FocusRequester.Cancel
        }.directionDown(onDown),
        shape = RoundedCornerShape(50),
        container = Color.Transparent,
        focusedContainer = Color(0xFF354457),
        focusedScale = 1f,
        clipContent = false,
        onFocused = onFocused,
        ringPad = 0.dp,
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(icon, stringResource(description), Modifier.size(16.dp))
        }
    }
}

private fun Modifier.directionDown(action: () -> Unit): Modifier = onPreviewKeyEvent {
    if (it.key != Key.DirectionDown || it.type != KeyEventType.KeyDown) false
    else {
        if (it.nativeKeyEvent.repeatCount == 0) action()
        true
    }
}
