package app.iris.capabilities.settings

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `settings`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface SettingsBindings {
    @Binds @IntoSet fun open(capability: SettingsOpen): Capability
    @Binds @IntoSet fun state(capability: SettingsState): Capability
}
