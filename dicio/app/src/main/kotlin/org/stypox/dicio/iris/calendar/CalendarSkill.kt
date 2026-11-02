package org.stypox.dicio.iris.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.*
import org.stypox.dicio.iris.actions.StructuredOutput
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.nlu.*
import org.stypox.dicio.iris.nlu.Period
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.atomic.AtomicBoolean

data class CalendarInput(val request: RoutedIntent, val raw: String)
private class CalendarQuestion(situation: Situation, slots: Map<String,String> = emptyMap(), val next: List<Skill<*>>) : StructuredOutput(situation,slots) {
    override fun getInteractionPlan(ctx: SkillContext) = InteractionPlan.ReplaceSubInteraction(reopenMicrophone=true,nextSkills=next)
}

class CalendarSkill : Skill<CalendarInput?>(CalendarInfo,Specificity.HIGH) {
    override fun score(ctx: SkillContext,input: String): Pair<Score,CalendarInput?> {
        val r=IntentRouter.route(input,ctx.locale.language)?.takeIf { it.kind in setOf(IntentKind.CALENDAR_QUERY,IntentKind.CALENDAR_CREATE) }
        return (if(r==null)AlwaysWorstScore else AlwaysBestScore) to r?.let { CalendarInput(it,input) }
    }
    override suspend fun generateOutput(ctx: SkillContext,inputData: CalendarInput?): SkillOutput {
        val input=requireNotNull(inputData)
        return if(input.request.kind==IntentKind.CALENDAR_QUERY) query(ctx,input.request) else advance(ctx,CalendarDraft.parse(input.raw,LocalDate.now()))
    }
    private fun error(ctx: SkillContext,de: String,en: String)=StructuredOutput(Situation.ERROR,mapOf("reason" to if(ctx.locale.language=="en")en else de))
    private suspend fun query(ctx: SkillContext,r: RoutedIntent): SkillOutput = try {
        val day=r.date?.date ?: LocalDate.now();val days=if(r.date?.period==Period.WEEK)7 else 1
        val store=CalendarStore(ctx.android)
        val calendars=withContext(Dispatchers.IO) { store.calendars() }
        if(calendars.isEmpty()) error(ctx,"Es ist kein lesbarer, eingeblendeter Kalender vorhanden.","No readable visible calendar is available.")
        else {
            val events=withContext(Dispatchers.IO) { store.events(day,days,calendars) }
            val en=ctx.locale.language=="en"
            val date=day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(ctx.locale)) + if(days>1) { if(en)" and the following six days" else " und die folgenden sechs Tage" } else ""
            val details=if(events.isEmpty()) {
                if(en)"No appointments are reported in your visible calendars. This does not guarantee availability." else "In deinen eingeblendeten Kalendern sind keine Termine gemeldet. Das ist keine Zusicherung freier Zeit."
            } else events.take(25).joinToString("; ") { e ->
                val title=e.title.ifBlank { if(en)"Untitled" else "Ohne Titel" }
                if(e.allDay) "$title (${if(en)"all day" else "ganztägig"})"
                else "$title: ${Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(ctx.locale))} – ${Instant.ofEpochMilli(e.end).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(ctx.locale))}"
            } + if(events.size>25) { if(en)". More appointments are available in your calendar." else ". Weitere Termine stehen in deinem Kalender." } else ""
            StructuredOutput(Situation.CALENDAR_AGENDA,mapOf("date" to date,"events" to details))
        }
    } catch (_: Exception) { error(ctx,"Die Kalenderdaten konnten nicht gelesen werden. Bitte Zugriff und Kalenderanbieter prüfen.","Calendar data could not be read. Please check access and the calendar provider.") }

    private suspend fun advance(ctx: SkillContext,draft: CalendarDraft): SkillOutput {
        if(draft.invalid) return error(ctx,"Datum, Uhrzeit oder Dauer sind nicht eindeutig gültig. Der Termin wurde nicht gespeichert.","The date, time or duration is not unambiguously valid. The appointment was not saved.")
        val situation=when { draft.date==null -> Situation.CALENDAR_ASK_DATE;draft.time==null -> Situation.ASK_TIME;draft.title==null -> Situation.CALENDAR_ASK_TITLE;else -> null }
        if(situation!=null) {
            val next=object : Skill<CalendarDraft?>(CalendarInfo,Specificity.HIGH) {
                override fun score(ctx: SkillContext,input: String): Pair<Score,CalendarDraft?> {
                    val n=Normalizer.normalize(input)
                    val parsed=CalendarDraft.parse(input,LocalDate.now())
                    val updated=when {
                        draft.date==null -> DateExtractor.extract(n,LocalDate.now()).takeUnless { it.invalid }?.slot?.date?.let { draft.copy(date=it,time=draft.time ?: parsed.time,title=draft.title ?: parsed.title) }
                        draft.time==null -> TimeExtractor.extract(n).takeUnless { it.invalid || it.ambiguous }?.time?.let { draft.copy(time=it,title=draft.title ?: parsed.title) }
                        else -> (parsed.title ?: input.trim()).takeIf { it.isNotBlank() && it.length<=120 && DialogReply.confirmation(it)==null }?.let { draft.copy(title=it) }
                    }
                    return (if(updated==null)AlwaysWorstScore else AlwaysBestScore) to updated
                }
                override suspend fun generateOutput(ctx: SkillContext,inputData: CalendarDraft?)=advance(ctx,requireNotNull(inputData))
            }
            return CalendarQuestion(situation,next=listOf(next))
        }
        val zone=ZoneId.systemDefault()
        val start=org.stypox.dicio.iris.alarm.AlarmPlan.resolve(requireNotNull(draft.date),requireNotNull(draft.time),ZonedDateTime.now(zone))
            ?: return error(ctx,"Diese Startzeit liegt in der Vergangenheit oder ist durch die Zeitumstellung nicht eindeutig.","That start time is in the past or ambiguous because of a clock change.")
        val calendars=try { withContext(Dispatchers.IO) { CalendarStore(ctx.android).calendars().filter { it.writable } } }
            catch (_: Exception) { return error(ctx,"Die Kalender konnten nicht gelesen werden.","Calendars could not be read.") }
        if(calendars.isEmpty()) return error(ctx,"Es ist kein beschreibbarer, eingeblendeter Kalender vorhanden.","No writable visible calendar is available.")
        if(calendars.size==1) return confirmation(ctx,draft,calendars.single(),start,zone)
        val choices=calendars.mapIndexed { i,c -> "${i+1}: ${c.name}" }.joinToString(". ")
        val choose=object : Skill<Int?>(CalendarInfo,Specificity.HIGH) {
            override fun score(ctx: SkillContext,input: String): Pair<Score,Int?> {
                val i=DialogReply.ordinal(input)?.takeIf { it in 1..calendars.size }
                return (if(i==null)AlwaysWorstScore else AlwaysBestScore) to i
            }
            override suspend fun generateOutput(ctx: SkillContext,inputData: Int?)=confirmation(ctx,draft,calendars[requireNotNull(inputData)-1],start,zone)
        }
        return CalendarQuestion(Situation.CALENDAR_CHOOSE,mapOf("choices" to choices),listOf(choose))
    }
    private fun confirmation(ctx: SkillContext,draft: CalendarDraft,calendar: DeviceCalendar,start: Instant,zone: ZoneId): SkillOutput {
        val consumed=AtomicBoolean(false)
        val yes=object : Skill<Boolean>(CalendarWriteInfo,Specificity.HIGH) {
            override fun score(ctx: SkillContext,input: String)=(if(DialogReply.confirmation(input)==true)AlwaysBestScore else AlwaysWorstScore) to true
            override suspend fun generateOutput(ctx: SkillContext,inputData: Boolean): SkillOutput {
                if(!consumed.compareAndSet(false,true)) return error(ctx,"Diese Bestätigung wurde bereits verarbeitet.","This confirmation has already been processed.")
                if(ZoneId.systemDefault()!=zone || !start.isAfter(Instant.now())) return error(ctx,"Die Startzeit hat sich geändert oder ist vergangen. Bitte den Termin neu bestätigen.","The start time has changed or passed. Please confirm a new draft.")
                val verified=try { withContext(Dispatchers.IO) { CalendarStore(ctx.android).insert(draft,calendar,start) } } catch (_: Exception) { false }
                return if(verified) StructuredOutput(Situation.CALENDAR_CREATED,mapOf("title" to requireNotNull(draft.title),"date" to draft.date!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(ctx.locale)),"time" to draft.time.toString(),"calendar" to calendar.name))
                    else StructuredOutput(Situation.CALENDAR_UNCONFIRMED,mapOf("title" to requireNotNull(draft.title)))
            }
        }
        val no=object : Skill<Boolean>(CalendarCancelInfo,Specificity.HIGH) {
            override fun score(ctx: SkillContext,input: String)=(if(DialogReply.confirmation(input)==false)AlwaysBestScore else AlwaysWorstScore) to false
            override suspend fun generateOutput(ctx: SkillContext,inputData: Boolean): SkillOutput { consumed.set(true);return StructuredOutput(Situation.DIALOG_CANCELLED) }
        }
        return CalendarQuestion(Situation.CALENDAR_CONFIRM,mapOf("title" to requireNotNull(draft.title),"date" to draft.date!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(ctx.locale)),
            "time" to draft.time.toString(),"end" to start.plusSeconds(draft.minutes*60).atZone(zone).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(ctx.locale)),"calendar" to calendar.name),listOf(yes,no))
    }
}
