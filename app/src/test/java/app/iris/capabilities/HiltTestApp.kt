package app.iris.capabilities

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.anisync.android.DaggerIrisApplication_HiltComponents_SingletonC
import dagger.hilt.android.internal.modules.ApplicationContextModule
import dagger.hilt.internal.GeneratedComponentManager
import org.robolectric.Shadows.shadowOf

/**
 * For tests that reach a capability: a plain application with the objects Hilt builds for the real one, without the real one's start-up.
 * The capabilities are the registered ones, so a missing binding fails here too.
 */
class HiltTestApp : Application(), GeneratedComponentManager<Any> {
    private val component by lazy { DaggerIrisApplication_HiltComponents_SingletonC.builder().applicationContextModule(ApplicationContextModule(this)).build() }
    override fun generatedComponent(): Any = component
}

/** An app with an icon in the launcher, from now on on this phone. */
internal fun Application.install(label: String, pkg: String) {
    val packages = shadowOf(packageManager)
    val main = ComponentName(pkg, "$pkg.Main")
    val info = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label }
    packages.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = info })
    packages.addOrUpdateActivity(ActivityInfo().apply { packageName = pkg; name = main.className; nonLocalizedLabel = label; applicationInfo = info })
    packages.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
}
