package com.anisync.android.util

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/**
 * Opens the given URL in the system browser. Swallows failures on devices without a browser.
 * (Same helper AniSync ships in its ShareUtils.)
 */
fun Context.launchUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
