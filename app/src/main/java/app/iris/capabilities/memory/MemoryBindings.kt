package app.iris.capabilities.memory

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `memory`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface MemoryBindings {
    @Binds @IntoSet fun remember(capability: MemoryRemember): Capability
    @Binds @IntoSet fun recall(capability: MemoryRecall): Capability
    @Binds @IntoSet fun forget(capability: MemoryForget): Capability
}
