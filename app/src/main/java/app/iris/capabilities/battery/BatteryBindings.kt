package app.iris.capabilities.battery

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `battery`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface BatteryBindings {
    @Binds @IntoSet fun show(capability: BatteryShow): Capability
}
