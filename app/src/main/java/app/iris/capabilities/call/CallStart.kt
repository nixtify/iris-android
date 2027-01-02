package app.iris.capabilities.call

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.Aim
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.Prepared
import app.iris.capabilities.contactTargets
import app.iris.capabilities.hit
import app.iris.skills.ContactsService
import app.iris.skills.ContactsService.CallResult
import app.iris.skills.localized
import com.anisync.android.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.json.JSONObject

/**
 * Calls the one number that goes by exactly the name in the question the user said yes to. The question gets that name from [prepare];
 * a name that has several numbers is given back with the choices. Numbers never reach the log.
 */
internal class CallStart @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "call.start"
    override val opensApp = true
    private val contacts = ContactsService(context)

    override suspend fun prepare(args: HostArgs): Prepared =
        Prepared.Ready(args = mapOf("contact" to contact(args, asking = true) { return Prepared.Refused(it) }.name))

    override suspend fun run(args: HostArgs): HostResult {
        val (entry, name) = contact(args, asking = false) { return it }
        val result = contacts.call(entry.number)
        if (result == CallResult.FAILED) return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        // without the call permission the dialer opens with the number, and the user still has to press call
        val data = JSONObject().put("contact", name).apply { if (result != CallResult.DIRECT) put("dialer_opened", true) }
        return HostResult.Ok(data, listOf(ChatCard.Contacts(listOf(entry))), leaves = true)
    }

    private suspend inline fun contact(args: HostArgs, asking: Boolean, refuse: (HostResult.Failed) -> Nothing): Aim.Hit<ChatCard.Contacts.Entry> {
        val who = args.required("contact")
        if (!contacts.permitted) refuse(HostResult.Failed(HostResult.Code.DENIED))
        val aim = contactTargets(contacts.entries(), context.localized(args.locale).getString(R.string.agent_contact_no_label)).aim(who) { all ->
            ContactsService.similar(who, all.map { it.value }).mapNotNull { entry -> all.firstOrNull { it.value == entry } }
        }
        return aim.hit(asking, cards = { found -> listOfNotNull(ChatCard.Contacts(found).takeIf { found.size > 1 }) }, refuse = refuse)
    }
}
