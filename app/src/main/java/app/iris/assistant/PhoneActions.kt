package app.iris.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.iris.skills.ContactsService
import app.iris.skills.DeviceService
import app.iris.skills.FavoritesService
import java.util.Locale
import org.stypox.dicio.iris.actions.ExtraCommand
import org.stypox.dicio.iris.actions.ExtraKind
import org.stypox.dicio.iris.dialog.Choice
import org.stypox.dicio.iris.dialog.Entity

/**
 * What Iris does on the phone itself: call a contact, navigate, recognise a song, media commands. Each says only what Android reported, and asks back when the choice is not clear (which app, which number).
 */
internal class PhoneActions(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    private val answers: DeviceAnswers,
    private val favorites: FavoritesService,
    private val device: DeviceService,
    private val contacts: ContactsService,
) {
    fun launch(pkg: String?, url: String?): Boolean = when {
        pkg != null -> try { context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false } catch (_: Exception) { false }
        url != null -> try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
        else -> false
    }

    /**
     * "What song is this?": Iris recognises nothing itself. The same question starts the external app Audile (found by its name among the installed apps),
     * which listens and shows the result. More recognition apps may be added later.
     */
    suspend fun songReply(lang: String): Reply {
        val de = lang == "de"
        val installed = favorites.launchableApps().any { it.first.contains("audile", ignoreCase = true) }
        if (!installed) return Reply(
            if (de) "Iris erkennt Lieder nicht selbst. Dafür nutze ich die App Audile, die ist aber auf diesem Handy nicht installiert."
            else "Iris does not recognise songs itself. I use the app Audile for that, but it is not installed on this phone.", ok = false,
        )
        return answers.openApp("Audile", if (de) Locale.GERMAN else Locale.ENGLISH)
    }

    fun navigateReply(dest: String, de: Boolean): Reply {
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(dest))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Reply(listOf(if (de) "Ich suche $dest in deiner Karten-App." else "Looking up $dest in your maps app.", if (de) "Okay, $dest wird auf der Karte geöffnet." else "Okay, opening $dest on the map.").random())
        } catch (e: Exception) {
            Reply(if (de) "Ich habe keine Karten-App gefunden." else "I could not find a maps app.", ok = false)
        }
    }

    /** A command for the player (media keys, a search for music). */
    suspend fun extraReply(kind: ExtraKind, text: String, locale: Locale): Reply {
        log.skill = kind.name.lowercase()
        return Reply(device.run(ExtraCommand(kind, text), locale))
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
        if (found.size == 1) return callEntry(found.first(), de)
        conv.pending = Pending.CallChoose(found)
        conv.offeredContacts = found
        conv.dialog.offer(Choice("contact", found.map { Entity("contact", it.name, mapOf("label" to (it.label ?: ""), "number" to it.number)) }))
        val names = found.mapIndexed { i, e -> "${i + 1}: ${e.name}" + (e.label?.let { " ($it)" } ?: "") }.joinToString(", ")
        val ask = if (de) "Welche Nummer soll ich wählen? $names." else "Which number should I dial? $names."
        return Reply(ask, card = ChatCard.Contacts(found), quiet = true, spoken = ask)
    }

    fun callEntry(e: ChatCard.Contacts.Entry, de: Boolean): Reply {
        conv.pending = null
        val result = contacts.call(e.number)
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
