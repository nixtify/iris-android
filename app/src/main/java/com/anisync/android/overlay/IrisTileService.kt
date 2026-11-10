package com.anisync.android.overlay

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/**
 * Quick Settings tile that opens the Iris overlay above whatever app is on screen. It works without being the phone's
 * digital assistant, as a second way in next to the assistant gesture. Nothing runs in the background.
 */
class IrisTileService : TileService() {
    override fun onClick() {
        super.onClick()
        app.iris.log.IrisLog.i("Assistant", "overlay tile tapped")
        val intent = Intent(this, OverlayActivity::class.java)
            .putExtra(OverlayActivity.EXTRA_LISTEN, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            launchLegacy(intent)
        }
    }

    // The PendingIntent overload is API 34+. This path is only used on Android 28–33.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun launchLegacy(intent: Intent) { startActivityAndCollapse(intent) }
}
