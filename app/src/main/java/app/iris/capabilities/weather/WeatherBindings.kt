package app.iris.capabilities.weather

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `weather`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface WeatherBindings {
    @Binds @IntoSet fun show(capability: WeatherShow): Capability
    @Binds @IntoSet fun forecast(capability: WeatherForecast): Capability
    @Binds @IntoSet fun hourly(capability: WeatherHourly): Capability
}
