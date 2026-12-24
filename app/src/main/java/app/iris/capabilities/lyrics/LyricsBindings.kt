package app.iris.capabilities.lyrics

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `lyrics`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface LyricsBindings {
    @Binds @IntoSet fun show(capability: LyricsShow): Capability
}
