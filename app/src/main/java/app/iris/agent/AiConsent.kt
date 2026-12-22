package app.iris.agent

import android.content.Context
import android.content.SharedPreferences
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.stypox.dicio.iris.lumo.LumoPreferences
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences
import org.stypox.dicio.iris.provider.VeniceClient

/**
 * The user's yes to sending requests to an online AI, kept per provider: agreeing to one says nothing about another. The question
 * ([app.iris.ui.OnlineConsentDialog]) names the provider and what is sent. For a server of the user's own it names the address, so the
 * yes counts for that address.
 *
 * Earlier versions kept one yes for every provider, given to a text that promised that appointments and contacts stay
 * on the phone. It allows nothing any more; it only makes Iris ask once anew ([renewal]).
 */
object AiConsent {
    /** What a provider was allowed to get. The assistant is sent the conversation and what belongs to it, the research AI the bare question. */
    enum class Use { ASSISTANT, RESEARCH }

    private const val AGREED = "consent-providers"
    /** The yes of earlier versions. */
    private const val EARLIER = "or-consent"
    /** In front of a receiver that may only get knowledge questions. */
    private const val RESEARCH = "research "

    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("iris-cloud", Context.MODE_PRIVATE)

    /** Who the yes is for, as it is kept. Null for a server without an address yet: nobody can agree to that. */
    private fun receiver(context: Context, provider: CloudProviderId): String? =
        if (provider == CloudProviderId.CUSTOM) ownServer(context)?.let { "${provider.name} $it" } else provider.name

    /** The address of the user's own server as the question names it: the host, its port and an unencrypted connection when they are not the usual ones. */
    fun ownServer(context: Context): String? = IrisCloudPreferences.customUrl(context).trim().toHttpUrlOrNull()
        ?.newBuilder("/")?.username("")?.password("")?.build()?.toString()?.removePrefix("https://")?.removeSuffix("/")

    /**
     * Whether requests may go to [provider] (the chosen one). Asked again for every request, so taking it back works at once. The assistant's
     * yes covers research with the same provider, which gets less; it is not the other way round.
     */
    fun given(context: Context, provider: CloudProviderId = IrisCloudPreferences.provider(context), use: Use = Use.ASSISTANT): Boolean {
        val receiver = receiver(context, provider) ?: return false
        val agreed = prefs(context).getStringSet(AGREED, emptySet()).orEmpty()
        return receiver in agreed || use == Use.RESEARCH && RESEARCH + receiver in agreed
    }

    fun give(context: Context, provider: CloudProviderId, use: Use = Use.ASSISTANT) {
        val receiver = receiver(context, provider) ?: return
        val agreed = prefs(context).getStringSet(AGREED, emptySet()).orEmpty() + if (use == Use.RESEARCH) RESEARCH + receiver else receiver
        prefs(context).edit().putStringSet(AGREED, agreed).apply { if (use == Use.ASSISTANT) remove(EARLIER) }.apply()
    }

    /** The yes to the question about the assistant [provider], which also names the research AI chosen at the time. */
    fun giveWithResearch(context: Context, provider: CloudProviderId) {
        give(context, provider)
        IrisCloudPreferences.researchProvider(context)?.let { give(context, it, Use.RESEARCH) }
    }

    /**
     * Whether a knowledge question may go to the research AI [provider]. It needs a yes of its own, and the assistant's as well: without that
     * one the settings show the whole online AI as switched off.
     */
    fun givenForResearch(context: Context, provider: CloudProviderId): Boolean = given(context) && given(context, provider, Use.RESEARCH)

    /** Takes back every yes, the one of earlier versions included. */
    fun withdraw(context: Context) {
        VeniceClient.cancelActive()
        prefs(context).edit().remove(AGREED).remove(EARLIER).apply()
    }

    /** The provider to ask about once more, because the user uses the online AI with a yes of an earlier version; null when there is nothing to ask. */
    fun renewal(context: Context): CloudProviderId? =
        IrisCloudPreferences.provider(context).takeIf {
            LumoPreferences.isEnabled(context) && prefs(context).getBoolean(EARLIER, false) && receiver(context, it) != null && !given(context, it)
        }
}
