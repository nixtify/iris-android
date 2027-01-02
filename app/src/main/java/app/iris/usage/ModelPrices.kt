package app.iris.usage

import android.content.Context
import androidx.core.content.edit
import app.iris.agent.DefaultModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.OpenRouterModel

/** The list prices of the models in use, as their provider's catalog named them last. They count where an answer does not name its price. */
internal object ModelPrices {
    private const val FRESH_MS = 24 * 60 * 60_000L
    private const val AGAIN_MS = 10 * 60_000L
    private const val PATIENCE_MS = 6_000L
    @Volatile private var askedAt = 0L

    private fun prefs(context: Context) = context.getSharedPreferences("iris-prices", Context.MODE_PRIVATE)
    private fun key(provider: CloudProviderId, model: String) = "${provider.name} $model"
    private fun saved(context: Context, provider: CloudProviderId, model: String) = prefs(context).getString(key(provider, model), null)?.split(' ')

    fun learn(context: Context, provider: CloudProviderId, model: String, price: ModelPrice, now: Long = System.currentTimeMillis()) =
        prefs(context).edit { putString(key(provider, model), "$now ${price.input} ${price.output} ${price.cached ?: ""}") }

    fun learn(context: Context, model: OpenRouterModel) {
        fun perMillion(price: String) = price.toDoubleOrNull()?.times(1_000_000)
        learn(context, CloudProviderId.OPENROUTER, model.id, ModelPrice(perMillion(model.promptPrice) ?: return, perMillion(model.completionPrice) ?: return))
    }

    fun of(context: Context, provider: CloudProviderId, model: String): ModelPrice? = saved(context, provider, model)?.let {
        ModelPrice(it.getOrNull(1)?.toDoubleOrNull() ?: return null, it.getOrNull(2)?.toDoubleOrNull() ?: return null, it.getOrNull(3)?.toDoubleOrNull())
    }

    /** Venice's price for [model] as of today: its catalog is read again when the saved one is older than a day. That sends the key and no request of the user's. */
    suspend fun current(context: Context, provider: CloudProviderId, model: String): ModelPrice? {
        val now = System.currentTimeMillis()
        val since = saved(context, provider, model)?.firstOrNull()?.toLongOrNull()
        if (provider == CloudProviderId.VENICE && (since == null || now - since !in 0..FRESH_MS) && now - askedAt !in 0..AGAIN_MS) {
            askedAt = now
            try { withTimeoutOrNull(PATIENCE_MS) { DefaultModel.catalog(context) }?.let { DefaultModel.learn(context, it) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { } // no connection: the price known before, if there is one
        }
        return of(context, provider, model)
    }

    internal fun resetForTests(context: Context) { askedAt = 0L; prefs(context).edit(commit = true) { clear() } }
}
