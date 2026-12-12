package com.lakefront.tvlauncher.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import coil.size.Size
import coil.transform.Transformation

/**
 * Bakes rounded corners into the decoded bitmap.
 *
 * Clipping a rounded shape every frame forces HWUI to use a stencil/offscreen
 * path per card. On Mali-G31 that costs ~5-10ms of GPU time while scrolling.
 * Rounding the bitmap once keeps the per-frame cost of a card at a plain draw.
 */
internal class RoundedCornersTransformation(private val radiusPx: Float) : Transformation {
    override val cacheKey: String = "rounded-corners-$radiusPx"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val output = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawRoundRect(
            0f,
            0f,
            input.width.toFloat(),
            input.height.toFloat(),
            radiusPx,
            radiusPx,
            paint,
        )
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(input, 0f, 0f, paint)
        return output
    }
}

internal fun roundBitmapCorners(bitmap: Bitmap, radiusPx: Float): Bitmap {
    val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawRoundRect(
        0f,
        0f,
        bitmap.width.toFloat(),
        bitmap.height.toFloat(),
        radiusPx,
        radiusPx,
        paint,
    )
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(bitmap, 0f, 0f, paint)
    return output
}
