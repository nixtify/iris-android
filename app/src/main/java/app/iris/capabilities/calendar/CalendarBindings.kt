package app.iris.capabilities.calendar

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `calendar`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface CalendarBindings {
    @Binds @IntoSet fun show(capability: CalendarShow): Capability
    @Binds @IntoSet fun next(capability: CalendarNext): Capability
}
