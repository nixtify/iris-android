package app.iris.today

import android.content.Context
import app.iris.capabilities.Capabilities
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
internal object TodayBindings {
    /** One for the whole app: it keeps the day, and when the servers were asked last, while screens come and go. */
    @Provides @Singleton
    fun reader(@ApplicationContext context: Context, capabilities: Lazy<Capabilities>, clock: Clock) =
        TodayReader(capabilities::get, AndroidDayPhone(context), clock, CoroutineScope(SupervisorJob() + Dispatchers.Default))
}
