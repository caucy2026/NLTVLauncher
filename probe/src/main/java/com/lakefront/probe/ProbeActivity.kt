package com.lakefront.probe

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Starts [ProbeSessionService] from the foreground, because a freshly installed app may not start
 * services in the background. Launch with:
 *     adb shell am start -n com.netflix.ninja/com.lakefront.probe.ProbeActivity
 */
class ProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startService(Intent(this, ProbeSessionService::class.java))
        finish()
    }
}
