package com.lakefront.tvlauncher.ui.components

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.lakefront.tvlauncher.logic.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Separate from the square icon cache. Cache only a small number of fitted bitmaps. */
private object BannerCache {
    sealed interface Result {
        data object Missing : Result
        data class Art(val image: ImageBitmap) : Result
    }

    private val entries = object : LruCache<String, Result>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Result) = when (value) {
            Result.Missing -> 256
            is Result.Art -> value.image.width * value.image.height * 4
        }
    }
    private var generation = 0

    @Synchronized fun peek(key: String): Result? = entries.get(key)

    @Synchronized fun invalidate(packageName: String) {
        generation++
        entries.snapshot().keys.filter { it.startsWith("$packageName/") }.forEach { entries.remove(it) }
    }

    fun load(context: Context, app: AppEntry, key: String): Result {
        val epoch = synchronized(this) { entries.get(key)?.let { return it }; generation }
        val pm = context.packageManager
        val component = ComponentName(app.packageName, app.activityName)
        val radiusPx = context.resources.displayMetrics.density * 12f
        val art = runCatching { pm.getActivityBanner(component) }.getOrNull()?.asBanner(radiusPx)
            ?: runCatching { pm.getApplicationBanner(app.packageName) }.getOrNull()?.asBanner(radiusPx)
        val result = if (art == null) Result.Missing else Result.Art(art)
        synchronized(this) { if (epoch == generation) entries.put(key, result) }
        return result
    }
}

internal fun invalidateTvBanners(packageName: String) = BannerCache.invalidate(packageName)

@Composable
internal fun TvBanner(app: AppEntry, revision: Int, fallbackArt: @Composable (() -> Unit)? = null) {
    val context = LocalContext.current.applicationContext
    val key = "${app.id}#$revision"
    var result by remember(key) { mutableStateOf(BannerCache.peek(key)) }
    LaunchedEffect(key) {
        if (result == null) result = withContext(Dispatchers.IO) { BannerCache.load(context, app, key) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF273750)), contentAlignment = Alignment.Center) {
        when (val current = result) {
            is BannerCache.Result.Art -> Image(
                current.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
            )
            BannerCache.Result.Missing -> {
                if (fallbackArt != null) fallbackArt()
                else AppIconImage(
                    app.packageName, app.activityName,
                    Modifier.fillMaxHeight(0.68f).then(Modifier.bannerSquare()),
                )
            }
            null -> Unit // No square icon decode when the app has a real TV banner.
        }
    }
}

private fun Drawable.asBanner(radiusPx: Float): ImageBitmap? = runCatching {
    val w = intrinsicWidth
    val h = intrinsicHeight
    if (h <= 0 || w <= 0 || w.toFloat() / h !in 1.25f..5f) return null
    val scale = minOf(1f, 384f / w, 192f / h)
    val bitmap = Bitmap.createBitmap(
        (w * scale).roundToInt().coerceAtLeast(1),
        (h * scale).roundToInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bitmap)
    val path = Path().apply {
        addRoundRect(
            0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(),
            radiusPx, radiusPx, Path.Direction.CW,
        )
    }
    canvas.clipPath(path)
    val drawable = constantState?.newDrawable()?.mutate() ?: this
    drawable.setBounds(0, 0, bitmap.width, bitmap.height)
    drawable.draw(canvas)
    bitmap.asImageBitmap()
}.getOrNull()

private fun Modifier.bannerSquare(): Modifier = aspectRatio(1f, matchHeightConstraintsFirst = true)
