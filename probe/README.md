# Session probe (diagnostic only, never shipped)

A throwaway APK that publishes a media session under a package name a TV launcher may treat as a
known player, so we can observe what that launcher does with third-party sessions.

It exists because of one question: why did Google TV's launcher (`com.google.android.apps.tv.launcherx`)
show a "continue watching" card only once? Answer, established with this probe plus logcat: the
launcher asks Google Play services (`com.google.android.gms/.chimera.GmsApiService`, action
`com.google.android.gms.mdisync.service.START` — MDI Sync) for account-level watch progress. It is
not the local TvProvider (empty) and not plain media-session reading: sessions published from our
own package *and* from a package named `com.netflix.ninja` were both ignored.

## Usage

```bash
./gradlew :probe:assembleDebug
adb install -r probe/build/outputs/apk/debug/probe-debug.apk
adb shell am start -n com.netflix.ninja/com.lakefront.probe.ProbeActivity   # starts the session
adb shell dumpsys media_session | grep NinjaProbeSession
adb shell am force-stop com.google.android.apps.tv.launcherx                # then look at the home screen
adb uninstall com.netflix.ninja
```

The activity only exists to start the service from the foreground; a freshly installed app is not
allowed to start services in the background.

## Warning

`applicationId` is deliberately someone else's package name. Install it on test hardware only, and
uninstall it afterwards. Nothing in `:app` depends on this module.
