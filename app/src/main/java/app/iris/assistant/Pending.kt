package app.iris.assistant

import app.iris.capabilities.app.InstalledApp
import app.iris.skills.OnlineService
import app.iris.skills.TrackerContract
import java.time.Instant
import java.time.ZoneId
import org.stypox.dicio.iris.calendar.CalendarDraft
import org.stypox.dicio.iris.calendar.DeviceCalendar
import org.stypox.dicio.iris.dialog.Frame
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.shortcuts.UserAction

/** What Iris asked the user back, until it is answered or the user says something else. */
internal sealed interface Pending {
    data class Slot(val intent: RoutedIntent) : Pending
    /** A function was chosen but one detail is missing; the next sentence is that detail. */
    data class Fill(val frame: Frame, val slot: String) : Pending
    data class Draft(val draft: CalendarDraft) : Pending
    data class Choose(val draft: CalendarDraft, val calendars: List<DeviceCalendar>, val start: Instant) : Pending
    data class RunAction(val action: UserAction) : Pending
    /** Asked once before the first lookup with [service]; a yes is remembered for that service only. [rerun] is the original sentence. */
    data class Online(val rerun: String, val service: OnlineService) : Pending
    /** The network could not decide between two functions; the next sentence picks one ("the first", "Timer", "yes"). */
    data class Choose2(val first: String, val second: String, val text: String) : Pending
    /** An anime list change waits for the user's yes; nothing is sent before. */
    data class ConfirmAction(val action: TrackerContract.Action, val title: String) : Pending
    data class AppChoose(val heard: String, val apps: List<InstalledApp>) : Pending
    data class CallChoose(val entries: List<ChatCard.Contacts.Entry>) : Pending
    data class Confirm(val draft: CalendarDraft, val calendar: DeviceCalendar, val start: Instant, val zone: ZoneId) : Pending
    /** The model wants to do something that needs the user's yes; the core holds its turn meanwhile. [service] gets the request's data and is allowed by the same yes. [told]: so many actions of the turn were already answered for with the question. */
    data class AgentConfirm(val question: String, val lang: String, val service: OnlineService?, val told: Int = 0) : Pending
    /** The online AI proposed clean titles / lists; nothing changes before the user's yes. */
    data class Organize(val changes: List<EntryOrganizer.Change>) : Pending
}
