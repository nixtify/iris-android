package app.iris.capabilities

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowCameraCharacteristics

/** An app with an icon in the launcher, from now on on this phone. */
internal fun Application.install(label: String, pkg: String) {
    val packages = shadowOf(packageManager)
    val main = ComponentName(pkg, "$pkg.Main")
    val info = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label }
    packages.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = info })
    packages.addOrUpdateActivity(ActivityInfo().apply { packageName = pkg; name = main.className; nonLocalizedLabel = label; applicationInfo = info })
    packages.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
}

/** From now on Android reports this charge. */
internal fun Context.battery(level: Int, status: Int) = sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED)
    .putExtra(BatteryManager.EXTRA_LEVEL, level).putExtra(BatteryManager.EXTRA_SCALE, 100).putExtra(BatteryManager.EXTRA_STATUS, status))

/** The present drain empties the battery in this many hours. */
internal fun Context.drain(hours: Double) = shadowOf(getSystemService(BatteryManager::class.java)).run {
    setLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW, -400_000L)
    setLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER, (400_000 * hours).toLong())
}

/** Android expects a full battery in this many minutes. */
internal fun Context.charge(minutes: Long) = shadowOf(getSystemService(BatteryManager::class.java)).setChargeTimeRemaining(minutes * 60_000)

/** This phone has a camera with a flashlight. */
internal fun Context.flashlight() {
    val camera = ShadowCameraCharacteristics.newCameraCharacteristics()
    shadowOf(camera).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true)
    shadowOf(getSystemService(CameraManager::class.java)).addCamera("0", camera)
}
