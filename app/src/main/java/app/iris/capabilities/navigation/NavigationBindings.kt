package app.iris.capabilities.navigation

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `navigation`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface NavigationBindings {
    @Binds @IntoSet fun start(capability: NavigationStart): Capability
}
