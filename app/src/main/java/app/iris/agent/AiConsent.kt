package app.iris.agent

import android.content.Context
import android.content.SharedPreferences
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceClient

/**
 * The user's yes to sending requests to an online AI, kept per provider: agreeing to one says nothing about another. The question
 * ([app.iris.ui.OnlineConsentDialog]) names the provider and what is sent.
 *
 * Earlier versions kept one yes for every provider, given to a text that promised that appointments and contacts stay
 * on the phone. It allows nothing any more; it only makes Iris ask once anew ([renewal]).
 */
object AiConsent {
    private const val AGREED = "consent-providers"
    /** The yes of earlier versions. */
    private const val EARLIER = "or-consent"

    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE)

    /** Whether requests may go to [provider] (the chosen one). Asked again for every request, so taking it back works at once. */
    fun given(context: Context, provider: CloudProviderId = IrisCloudPreferences.provider(context)): Boolean =
        provider.name in prefs(context).getStringSet(AGREED, emptySet()).orEmpty()

    fun give(context: Context, provider: CloudProviderId) {
        val agreed = prefs(context).getStringSet(AGREED, emptySet()).orEmpty() + provider.name
        prefs(context).edit().putStringSet(AGREED, agreed).remove(EARLIER).apply()
    }

    /** Takes back every yes, the one of earlier versions included. */
    fun withdraw(context: Context) {
        VeniceClient.cancelActive()
        prefs(context).edit().remove(AGREED).remove(EARLIER).apply()
    }

    /** The provider to ask about once more, because the user uses the online AI with a yes of an earlier version; null when there is nothing to ask. */
    fun renewal(context: Context): CloudProviderId? =
        IrisCloudPreferences.provider(context).takeIf { LumoPreferences.isEnabled(context) && prefs(context).getBoolean(EARLIER, false) && !given(context, it) }
}
