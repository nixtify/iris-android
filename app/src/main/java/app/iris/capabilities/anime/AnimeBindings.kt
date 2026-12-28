package app.iris.capabilities.anime

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `anime`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface AnimeBindings {
    @Binds @IntoSet fun airing(capability: AnimeAiring): Capability
    @Binds @IntoSet fun next(capability: AnimeNext): Capability
    @Binds @IntoSet fun behind(capability: AnimeBehind): Capability
    @Binds @IntoSet fun changes(capability: AnimeChanges): Capability
    @Binds @IntoSet fun info(capability: AnimeInfo): Capability
    @Binds @IntoSet fun progress(capability: AnimeProgress): Capability
    @Binds @IntoSet fun status(capability: AnimeStatus): Capability
    @Binds @IntoSet fun refresh(capability: AnimeRefresh): Capability
}
