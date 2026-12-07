package com.lakefront.probe

import android.app.Service
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.IBinder
import android.util.Log

/**
 * Publishes a media session from a package name that a TV launcher may treat as a known player.
 * Start it with:
 *     adb shell am startservice -n com.netflix.ninja/com.lakefront.probe.ProbeSessionService
 */
class ProbeSessionService : Service() {
    private var session: MediaSession? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (session == null) {
            val session = MediaSession(this, "NinjaProbeSession")
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "周杰伦 - 怎么就听不腻的30首叙事曲串烧")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "NETFLIX-STYLE PROBE")
                    .putString(
                        MediaMetadata.METADATA_KEY_ART_URI,
                        Uri.parse("https://picsum.photos/id/1025/640/360").toString(),
                    )
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 1_800_000L)
                    .build(),
            )
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)
                    .setState(PlaybackState.STATE_PLAYING, 600_000L, 1f)
                    .build(),
            )
            session.isActive = true
            this.session = session
            Log.i("LakeProbe", "probe session active as com.netflix.ninja")
        }
        return START_STICKY
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
