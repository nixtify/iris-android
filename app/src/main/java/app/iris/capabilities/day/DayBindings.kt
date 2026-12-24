package app.iris.capabilities.day

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `day`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface DayBindings {
    @Binds @IntoSet fun overview(capability: DayOverview): Capability
}
