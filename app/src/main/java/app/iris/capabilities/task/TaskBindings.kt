package app.iris.capabilities.task

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `task`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface TaskBindings {
    @Binds @IntoSet fun show(capability: TaskShow): Capability
}
