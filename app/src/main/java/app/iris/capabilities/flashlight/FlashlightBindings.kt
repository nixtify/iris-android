package app.iris.capabilities.flashlight

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `flashlight`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface FlashlightBindings {
    @Binds @IntoSet fun set(capability: FlashlightSet): Capability
}
