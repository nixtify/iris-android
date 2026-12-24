package app.iris.capabilities.school

import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.hhmm
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.SchoolSchedule
import app.iris.skills.UntisService
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.untis.UntisExam

/** The homework due in the coming days, with its subject; done or not is what the school's server says. */
internal class SchoolHomework @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.homework"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val from = LocalDate.now(clock); val to = from.plusDays(args.int("days", 7).toLong())
        val found = client.homework(session, from, to).filter { h -> (h.dueDate == null || h.dueDate in from..to) && matches(h.subject, args.text("subject")) }
        return found(JSONObject().put("homework", found.json {
            JSONObject().known("due", it.dueDate?.toString()).put("subject", untis.displaySubject(it.subject))
                .put("text", it.text.replace(SPACES, " ").take(MAX_TEXT)).put("done", it.completed)
        }), untis.homeworkCard(found, args.locale))
    }

    private companion object { val SPACES = Regex("\\s+") }
}

/** The exams of the coming days. */
internal class SchoolExams @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.exams"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val from = LocalDate.now(clock); val to = from.plusDays(args.int("days", 30).toLong())
        val found = client.exams(session, from, to).filter { it.date in from..to && matches(it.about, args.text("subject")) }
            .sortedWith(compareBy<UntisExam> { it.date }.thenBy { it.start ?: LocalTime.MIN })
        return found(JSONObject().put("exams", found.json {
            JSONObject().put("date", it.date.toString()).known("start", it.start?.hhmm()).known("end", it.end?.hhmm())
                .put("subject", untis.displaySubject(it.about)).put("kind", it.name).put("room", SchoolSchedule.rooms(it.rooms))
        }), untis.examsCard(found, args.locale))
    }
}

/** The newest messages of the school's inbox. */
internal class SchoolMessages @Inject constructor(untis: UntisService) : SchoolLookup(untis) {
    override val action = "school.messages"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val found = client.messages(session).take(MAX_MESSAGES)
        return found(JSONObject().put("messages", found.json {
            JSONObject().put("subject", it.subject).put("text", it.preview.take(MAX_TEXT)).put("unread", it.unread)
                .said("from", it.sender).said("sent", it.sent?.toLocalDate()?.toString())
        }),
            untis.messagesCard(found, args.locale))
    }

    private companion object { const val MAX_MESSAGES = 10 }
}
