package com.lakefront.tvlauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lakefront.tvlauncher.logic.Poster

@Composable
fun PosterCard(
    poster: Poster,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    cardWidth: Dp = 195.dp,
    cardHeight: Dp = 110.dp,
    restScale: Float = 1f,
    instantFocus: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    LakeCard(
        onClick = onClick,
        onFocused = onFocused,
        modifier = modifier.width(cardWidth),
        shape = shape,
        focusedScale = 1f,
        restScale = restScale,
        container = if (poster.artUri != null) Color.Transparent else PlaceholderArt,
        focusedContainer = if (poster.artUri != null) Color.Transparent else PlaceholderArt,
        clipContent = false,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight),
        ) {
            val art = poster.artUri
            if (art != null) {
                val context = LocalContext.current
                val density = LocalDensity.current
                val widthPx = with(density) { 210.dp.roundToPx() }
                val heightPx = with(density) { 120.dp.roundToPx() }
                val radiusPx = with(density) { 12.dp.toPx() }
                val request = remember(context, art, widthPx, heightPx, radiusPx) {
                    ImageRequest.Builder(context)
                        .data(art)
                        .size(widthPx, heightPx)
                        .transformations(RoundedCornersTransformation(radiusPx))
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

@Composable
fun PosterPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(195.dp)
            .height(110.dp)
            .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
    )
}
