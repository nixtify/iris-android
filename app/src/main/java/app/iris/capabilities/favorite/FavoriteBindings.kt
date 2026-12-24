package app.iris.capabilities.favorite

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `favorite`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface FavoriteBindings {
    @Binds @IntoSet fun list(capability: FavoriteList): Capability
    @Binds @IntoSet fun run(capability: FavoriteRun): Capability
}
