package app.iris.capabilities

import android.content.Context
import android.content.Intent
import app.iris.work.AppSight

/** Starts [intent] from outside a screen. False when no app takes it, Android refuses, or Iris is out of sight: Android would ignore it then and not say so. */
internal fun Context.launch(intent: Intent): Boolean = try {
    AppSight.mayOpen() && true.also { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); AppSight.opened() }
} catch (_: RuntimeException) { false }
