package app.iris.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.iris.log.IrisLog
import app.iris.skills.AppMatch
import app.iris.skills.ContactsService
import app.iris.skills.DeviceService
import app.iris.skills.FavoritesService
import app.iris.skills.FuzzyTitle
import app.iris.skills.SystemService
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import org.stypox.dicio.iris.actions.ExtraCommand
import org.stypox.dicio.iris.actions.ExtraKind
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.dialog.Choice
import org.stypox.dicio.iris.dialog.Entity

/**
 * What Iris does on the phone itself: open an app, call a contact, navigate, switch the flashlight, media and device
 * commands. Each says only what Android reported, and asks back when the choice is not clear (which app, which number).
 */
internal class PhoneActions(
    private val context: Context,
    private val conv: Conversation,
    private val log: TurnLog,
    /** Short lines said out loud before the final answer exists. */
    private val announce: MutableSharedFlow<String>,
    private val favorites: FavoritesService,
    private val device: DeviceService,
    private val system: SystemService,
    private val contacts: ContactsService,
) {
    fun launch(pkg: String?, url: String?): Boolean = when {
        pkg != null -> try { context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false } catch (_: Exception) { false }
        url != null -> try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
        else -> false
    }

    suspend fun openApp(name: String, de: Boolean): Reply {
        val apps = favorites.launchableApps()
        // 1. what this phone learned in the speech training, 2. sounds alike, 3. the ordinary forgiving match.
        val alias = AppMatch.alias(context, name)
        val exact = apps.filter { it.first.equals(alias ?: name, true) }
        val scored = apps.map { candidate -> candidate to maxOf(FuzzyTitle.score(name, candidate.first), AppMatch.soundScore(name, candidate.first) * .97) }.sortedByDescending { it.second }
        val top = scored.firstOrNull()?.second ?: 0.0
        val candidates = if (exact.isNotEmpty()) exact else scored.filter { it.second >= .62 && top - it.second < .07 }.map { it.first }.take(5)
        if (candidates.isEmpty()) return Reply(if (de) "Eine App wie \"$name\" finde ich nicht." else "I cannot find an app like \"$name\".", ok = false)
        if (candidates.size > 1) {
            conv.pending = Pending.AppChoose(name, candidates)
            val prompt = if (de) "Welche App meinst du?" else "Which app do you mean?"
            return Reply(prompt + " " + candidates.mapIndexed { i, app -> "${i + 1}. ${app.first}" }.joinToString(", "), ok = false,
                card = ChatCard.Apps(candidates.map { ChatCard.Apps.Item(it.first, null, it.second, null) }))
        }
        return openChosenApp(candidates.single().first, candidates.single().second, de)
    }

    suspend fun openChosenApp(best: String, pkg: String, de: Boolean): Reply {
        val said = if (de) listOf("Ich öffne $best.", "Okay, $best.", "Klar, $best kommt.").random() else listOf("Opening $best.", "Okay, $best.", "Sure, $best coming up.").random()
        // Said first: the other app takes the screen (and the voice) the moment it opens.
        announce.tryEmit(said)
        delay(1500)
        val ok = launch(pkg, null)
        IrisLog.d("Assistant", "open app ok=$ok")
        val say = if (!ok) (if (de) "$best ließ sich nicht öffnen." else "$best would not open.") else said
        if (ok) conv.planResume = true
        return Reply(say, ok = ok, card = ChatCard.OpenedApp(best, pkg, null), quiet = true, spoken = if (ok) "" else say)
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
        return openApp("Audile", de)
    }

    fun navigateReply(dest: String, de: Boolean): Reply {
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(dest))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Reply(listOf(if (de) "Ich suche $dest in deiner Karten-App." else "Looking up $dest in your maps app.", if (de) "Okay, $dest wird auf der Karte geöffnet." else "Okay, opening $dest on the map.").random())
        } catch (e: Exception) {
            Reply(if (de) "Ich habe keine Karten-App gefunden." else "I could not find a maps app.", ok = false)
        }
    }

    fun flashlightReply(on: Boolean, lang: String, locale: Locale): Reply {
        val said = system.flashlight(if (on) SystemService.Flashlight.On else SystemService.Flashlight.Off, locale)
        val pack = PersonaDefaults.pack(lang)
        val onOk = pack.responses[Situation.FLASHLIGHT_ON]?.contains(said) == true
        val offOk = pack.responses[Situation.FLASHLIGHT_OFF]?.contains(said) == true
        return if (onOk || offOk) Reply(said, card = ChatCard.Status(if (onOk) StatusKind.FLASHLIGHT_ON else StatusKind.FLASHLIGHT_OFF, said), spoken = said, quiet = true) else Reply(said, ok = false)
    }

    /** A device command (battery, calculator, media, music, ...), with a status card where there is something to show. */
    suspend fun extraReply(kind: ExtraKind, text: String, locale: Locale): Reply {
        val cmd = ExtraCommand(kind, text)
        log.skill = cmd.kind.name.lowercase()
        val said = device.run(cmd, locale)
        val de = locale.language == "de"
        val card: ChatCard? = when (cmd.kind) {
            ExtraKind.BATTERY -> device.batteryStatus()?.let { (pct, charging) ->
                ChatCard.Status(StatusKind.BATTERY, "$pct %", if (charging) (if (de) "lädt" else "charging") else null, pct / 100f)
            }
            ExtraKind.CALCULATE -> device.calculation(cmd.text, locale)?.let { (expr, res) ->
                ChatCard.Status(StatusKind.CALCULATION, res, expr)
            }
            else -> null
        }
        return if (card != null) Reply(said, card = card, spoken = said, quiet = true) else Reply(said)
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
        conv.planResume = true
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
