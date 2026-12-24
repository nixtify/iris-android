package app.iris.capabilities

import android.content.Context
import android.content.Intent

/** Starts [intent] from outside a screen. False when no app takes it or Android refuses. */
internal fun Context.launch(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: RuntimeException) { false }
