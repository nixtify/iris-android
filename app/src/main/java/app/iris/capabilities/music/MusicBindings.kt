package app.iris.capabilities.music

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `music`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface MusicBindings {
    @Binds @IntoSet fun control(capability: MusicControl): Capability
}
