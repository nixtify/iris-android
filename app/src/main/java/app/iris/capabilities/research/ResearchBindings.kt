package app.iris.capabilities.research

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capability of the core's module `research`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface ResearchBindings {
    @Binds @IntoSet fun ask(capability: ResearchAsk): Capability
}
