package app.iris.capabilities.call

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `call`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface CallBindings {
    @Binds @IntoSet fun start(capability: CallStart): Capability
}
