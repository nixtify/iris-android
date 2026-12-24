package app.iris.capabilities

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** The phone's clock in the zone the phone is in now: capabilities live as long as the app, and the user may travel meanwhile. */
internal object PhoneClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun instant(): Instant = Instant.now()
    override fun withZone(zone: ZoneId): Clock = system(zone)
}

/** Capabilities ask this clock, so that a test can say what time it is. */
@Module
@InstallIn(SingletonComponent::class)
internal object ClockBindings {
    @Provides fun clock(): Clock = PhoneClock
}
