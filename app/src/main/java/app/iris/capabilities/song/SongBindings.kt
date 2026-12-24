package app.iris.capabilities.song

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `song`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface SongBindings {
    @Binds @IntoSet fun recognize(capability: SongRecognize): Capability
}
