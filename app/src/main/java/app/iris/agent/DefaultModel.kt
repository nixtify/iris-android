package app.iris.agent

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceClient
import org.stypox.dicio.iris.provider.VeniceModel

/**
 * The model Iris uses at Venice until the user picks one. It counts only while Venice's catalog lists it: otherwise there is no model and
 * the user chooses, Iris never takes another one by herself. Reading the catalog sends the key and no request of the user's.
 */
object DefaultModel {
    /** How long a catalog that could not be read, or did not help, is left alone. */
    private const val AGAIN_MS = 10 * 60_000L
    private const val PATIENCE_MS = 6_000L

    @VisibleForTesting internal var catalogForTests: (suspend (String) -> List<VeniceModel>)? = null
    @Volatile private var askedAt = 0L

    /** The key to ask Venice with, or null when Venice may not be asked: the online AI is off, there is no yes to Venice, or no key. */
    private fun key(context: Context): String? =
        if (LumoPreferences.isEnabled(context) && AiConsent.given(context, CloudProviderId.VENICE, AiConsent.Use.RESEARCH)) IrisCloudPreferences.veniceKey(context) else null

    /** Venice's catalog, or null when Venice may not be asked. */
    suspend fun catalog(context: Context): List<VeniceModel>? = key(context)?.let { (catalogForTests ?: VeniceClient::models)(it) }

    /** Keeps what a fresh catalog says about the models in use, and whether it lists the default. */
    fun learn(context: Context, models: List<VeniceModel>) {
        if (models.isEmpty()) return
        IrisCloudPreferences.setVeniceDefault(context, models.firstOrNull { it.id == VeniceClient.DEFAULT_MODEL })
        val used = setOf(IrisCloudPreferences.veniceModel(context), IrisCloudPreferences.researchModel(context))
        models.filter { it.id in used }.forEach { runCatching { IrisCloudPreferences.rememberVeniceModel(context, it) } }
    }

    /** Before a request: when only the model is missing at Venice, looks once whether the default is there. */
    suspend fun lookUp(context: Context) {
        if (IrisCloudPreferences.provider(context) != CloudProviderId.VENICE || IrisCloudPreferences.veniceModel(context).isNotBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (key(context) == null || askedAt != 0L && now - askedAt < AGAIN_MS) return
        askedAt = now
        try { withTimeoutOrNull(PATIENCE_MS) { catalog(context) }?.let { learn(context, it) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { } // no connection or a wrong key: the settings say so when the user looks there
    }

    @VisibleForTesting internal fun resetForTests() { catalogForTests = null; askedAt = 0L }
}
