package app.iris.capabilities.joke

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `joke`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface JokeBindings {
    @Binds @IntoSet fun tell(capability: JokeTell): Capability
}
