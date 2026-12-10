package com.lakefront.tvlauncher.debug

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.media.tv.TvContract
import android.os.Bundle
import android.util.Log

/**
 * Debug-only: writes the listing patterns the mapper has to handle, so the result can be eyeballed
 * on a real screen. Start with `-e mode cleanup` to remove them again.
 *
 *     adb shell am start -n com.lakefront.tvlauncher/com.lakefront.tvlauncher.debug.TvListingsWriterActivity
 *     adb shell am start -n com.lakefront.tvlauncher/com.lakefront.tvlauncher.debug.TvListingsWriterActivity -e mode cleanup
 */
class TvListingsWriterActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent?.getStringExtra("mode")
        try {
            when (mode) {
                "cleanup" -> cleanup()
                "gtv" -> {
                    cleanup()
                    seedChannel("QA upper shelf", 100f, cardCount = 24)
                    seedChannel("QA lower shelf", 0f, cardCount = 24)
                }
                else -> seed()
            }
        } catch (error: Throwable) {
            Log.e(TAG, "listing write failed", error)
        }
        finish()
    }

    private fun seed() {
        val resolver = contentResolver
        val intentUri = "intent:#Intent;component=com.lakefront.tvlauncher/.MainActivity;end"

        // Promotion row: the pattern that must never show up as continue watching.
        val promo = resolver.insert(
            TvContract.WatchNextPrograms.CONTENT_URI,
            ContentValues().apply {
                put(TvContract.WatchNextPrograms.COLUMN_TITLE, "PROMO_TYPE2_should_not_show")
                put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.WatchNextPrograms.TYPE_MOVIE)
                put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, 2)
                put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, intentUri)
            },
        )
        // Watchlist row: belongs on its own row, not in continue watching.
        val watchlist = resolver.insert(
            TvContract.WatchNextPrograms.CONTENT_URI,
            ContentValues().apply {
                put(TvContract.WatchNextPrograms.COLUMN_TITLE, "WATCHLIST_type3_should_not_show")
                put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.WatchNextPrograms.TYPE_MOVIE)
                put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, 3)
                put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, 300_000L)
                put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, 1_800_000L)
                put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, intentUri)
            },
        )
        // Real progress.
        val real = resolver.insert(
            TvContract.WatchNextPrograms.CONTENT_URI,
            ContentValues().apply {
                put(TvContract.WatchNextPrograms.COLUMN_TITLE, "REAL_CONTINUE_should_show")
                put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.WatchNextPrograms.TYPE_MOVIE)
                put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, 0)
                put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, 600_000L)
                put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, 1_800_000L)
                put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, intentUri)
            },
        )
        Log.i(TAG, "watch next seeded: promo=$promo watchlist=$watchlist real=$real")

        // Two preview channels: the weighted one must come first even though its name sorts last.
        seedChannel("Zeta Weighted Channel", weight = 50f)
        seedChannel("Alpha Unweighted Channel", weight = 0f)
    }

    private fun seedChannel(name: String, weight: Float, cardCount: Int = 1) {
        val resolver = contentResolver
        val intentUri = "intent:#Intent;component=com.lakefront.tvlauncher/.MainActivity;S.channel=$name;end"

        val channelUri = resolver.insert(
            TvContract.Channels.CONTENT_URI,
            ContentValues().apply {
                put(TvContract.Channels.COLUMN_DISPLAY_NAME, name)
                put(TvContract.Channels.COLUMN_TYPE, TvContract.Channels.TYPE_PREVIEW)
                // Deliberately not browsable: Google TV still shows these.
                put(TvContract.Channels.COLUMN_SEARCHABLE, 1)
            },
        ) ?: return
        val channelId = ContentUris.parseId(channelUri)
        repeat(cardCount) { index ->
            resolver.insert(
                TvContract.PreviewPrograms.CONTENT_URI,
                ContentValues().apply {
                    put(TvContract.PreviewPrograms.COLUMN_CHANNEL_ID, channelId)
                    put(TvContract.PreviewPrograms.COLUMN_TITLE, if (cardCount == 1) "$name item" else "$name ${index + 1}")
                    put(TvContract.PreviewPrograms.COLUMN_TYPE, TvContract.PreviewPrograms.TYPE_MOVIE)
                    put(TvContract.PreviewPrograms.COLUMN_INTENT_URI, intentUri.replace(";end", ";S.fixture=$index;end"))
                    put(TvContract.PreviewPrograms.COLUMN_BROWSABLE, 1)
                    if (cardCount > 1) {
                        put(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI, "android.resource://$packageName/${com.lakefront.tvlauncher.R.drawable.gtv_store_hero}")
                    }
                    if (weight > 0f) put(TvContract.PreviewPrograms.COLUMN_WEIGHT, weight.toInt())
                },
            )
        }
        Log.i(TAG, "channel seeded: $name id=$channelId weight=$weight")
    }

    private fun cleanup() {
        val resolver = contentResolver
        // Our own rows only: the provider scopes deletes to the calling package.
        resolver.delete(TvContract.WatchNextPrograms.CONTENT_URI, null, null)
        resolver.delete(TvContract.PreviewPrograms.CONTENT_URI, null, null)
        resolver.delete(TvContract.Channels.CONTENT_URI, null, null)
        Log.i(TAG, "listing probe rows removed")
    }

    private companion object {
        const val TAG = "LakeTv"
    }
}
