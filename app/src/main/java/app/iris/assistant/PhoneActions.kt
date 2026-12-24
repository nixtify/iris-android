package app.iris.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.iris.core.CoreBridge
import app.iris.skills.ContactsService
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale
import org.stypox.dicio.iris.dialog.Choice
import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.dialog.PickTalk

/**
 * Calling a contact without the model, and opening what a card offers. A call starts without a question only when the one number found has
 * the name that was said. When the name is merely similar, or several numbers fit, the user is asked, and the call goes to the number that
 * was offered, not through a name again. Says only what Android reported.
 */
internal class PhoneActions(
    private val context: Context,
    private val conv: Conversation,
    private val contacts: ContactsService,
) {
    fun launch(pkg: String?, url: String?): Boolean = when {
        pkg != null -> try { context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false } catch (_: Exception) { false }
        url != null -> try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
        else -> false
    }

    suspend fun callRequest(who: String, de: Boolean): Reply {
        if (!contacts.permitted) {
            return Reply(
                if (de) "Zum Anrufen brauche ich Zugriff auf deine Kontakte. Du kannst ihn in den Einstellungen unter Fähigkeiten erlauben."
                else "To call someone I need access to your contacts. You can allow it in Settings, Skills.",
                ok = false,
            )
        }
        val found = contacts.find(who)
        if (found.isEmpty()) {
            return Reply(
                listOf(
                    if (de) "Ich habe niemanden gefunden, der wie \"$who\" heißt." else "I could not find anyone named \"$who\".",
                    if (de) "Zu \"$who\" finde ich keinen Kontakt." else "There is no contact like \"$who\".",
                ).random(),
                ok = false,
            )
        }
        val only = found.singleOrNull()
        return if (only != null && PickTalk.says(who, option(only))) callEntry(only, de) else ask(found, de)
    }

    /**
     * The [answer] to the question which of [entries] to call. When it leaves several, or has a word that is not from the one it leaves,
     * these are asked about. A yes is an answer when there is one entry. Null: it names none of them.
     */
    suspend fun choose(entries: List<ChatCard.Contacts.Entry>, answer: String, de: Boolean): Reply? {
        val read = PickTalk.read(answer, entries.map(::option))
        val left = read.left.map { entries[it] }
        return when {
            left.isEmpty() -> entries.singleOrNull()?.takeIf { PickTalk.agrees(answer, option(it)) }?.let { callEntry(it, de) }
            left.size == 1 && read.sure -> callEntry(left.single(), de)
            else -> ask(left, de)
        }
    }

    private fun ask(entries: List<ChatCard.Contacts.Entry>, de: Boolean): Reply {
        conv.pending = Pending.CallChoose(entries)
        conv.offeredContacts = entries
        // a yes or no is an answer to this question alone; a list can still be picked from later
        if (entries.size == 1) conv.dialog.clearChoice() else conv.dialog.offer(Choice("contact", entries.map(::option)))
        val ask = question(entries, de)
        // the card of one contact looks as if the call were on its way, so the question has to stand above it
        return Reply(ask, card = ChatCard.Contacts(entries), quiet = entries.size > 1, spoken = ask)
    }

    fun question(entries: List<ChatCard.Contacts.Entry>, de: Boolean): String {
        fun named(e: ChatCard.Contacts.Entry) = e.name + (e.label?.let { " ($it)" } ?: "")
        entries.singleOrNull()?.let { return context.localized(if (de) Locale.GERMAN else Locale.ENGLISH).getString(R.string.agent_ask_call, named(it)) }
        val names = entries.mapIndexed { i, e -> "${i + 1}: ${named(e)}" }.joinToString(", ")
        return if (de) "Welche Nummer soll ich wählen? $names." else "Which number should I dial? $names."
    }

    fun option(e: ChatCard.Contacts.Entry) = Entity("contact", e.name, mapOf("label" to e.label.orEmpty(), "number" to e.number))

    suspend fun callEntry(e: ChatCard.Contacts.Entry, de: Boolean): Reply {
        conv.pending = null
        val result = contacts.call(e.number)
        if (result != ContactsService.CallResult.FAILED) CoreBridge.actedElsewhere("call.start", "contact" to e.name)
        val say = when (result) {
            ContactsService.CallResult.FAILED -> if (de) "Die Telefon-App hat sich nicht öffnen lassen." else "I could not open the phone app."
            ContactsService.CallResult.DIRECT -> if (de) listOf("Ich rufe ${e.name} an.", "${e.name} wird angerufen.").random() else listOf("Calling ${e.name}.", "Dialling ${e.name} now.").random()
            // No call permission: the dialer opens with the number; the settings offer direct calling.
            ContactsService.CallResult.DIALER_ERROR -> if (de) "Der direkte Anruf hat nicht geklappt. Ich öffne die Telefon-App mit ${e.name}, du musst noch auf Anrufen drücken."
                else "The direct call did not work. Opening the phone app with ${e.name}: you still have to press call."
            ContactsService.CallResult.DIALER -> if (de) "Ich öffne die Telefon-App mit ${e.name}. Du musst noch auf Anrufen drücken. Direktes Anrufen kannst du unter Einstellungen, Fähigkeiten erlauben."
                else "Opening the phone app with ${e.name}. You still have to press call. You can allow direct calling under Settings, Skills."
        }
        return Reply(say, ok = result != ContactsService.CallResult.FAILED, card = ChatCard.Contacts(listOf(e)), quiet = true, spoken = say)
    }
}
