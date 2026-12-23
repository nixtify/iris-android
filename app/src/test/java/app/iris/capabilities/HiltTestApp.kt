package app.iris.capabilities

import android.app.Application
import com.anisync.android.DaggerIrisApplication_HiltComponents_SingletonC
import dagger.hilt.android.internal.modules.ApplicationContextModule
import dagger.hilt.internal.GeneratedComponentManager

/**
 * For tests that reach a capability: a plain application with the objects Hilt builds for the real one, without the real one's start-up.
 * The capabilities are the registered ones, so a missing binding fails here too.
 */
class HiltTestApp : Application(), GeneratedComponentManager<Any> {
    private val component by lazy { DaggerIrisApplication_HiltComponents_SingletonC.builder().applicationContextModule(ApplicationContextModule(this)).build() }
    override fun generatedComponent(): Any = component
}
