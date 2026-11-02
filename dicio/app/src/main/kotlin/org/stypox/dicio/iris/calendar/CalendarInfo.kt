package org.stypox.dicio.iris.calendar

import android.Manifest
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.*
import org.stypox.dicio.R

object CalendarInfo : SkillInfo("calendar") {
    override fun name(context: Context) = if(context.resources.configuration.locales[0].language=="en") "Calendar" else "Kalender"
    override fun sentenceExample(context: Context) = if(context.resources.configuration.locales[0].language=="en") "Do I have appointments tomorrow?" else "Habe ich morgen Termine?"
    override val neededPermissions = listOf(Permission.NormalPermission(R.string.iris_calendar_read,Manifest.permission.READ_CALENDAR))
    @Composable override fun icon() = rememberVectorPainter(Icons.Default.Event)
    override fun build(ctx: SkillContext): Skill<*> = CalendarSkill()
}
internal object CalendarWriteInfo : SkillInfo("calendar-write") {
    override fun name(context: Context)=CalendarInfo.name(context)
    override fun sentenceExample(context: Context)=CalendarInfo.sentenceExample(context)
    override val neededPermissions=listOf(Permission.NormalPermission(R.string.iris_calendar_write,Manifest.permission.WRITE_CALENDAR))
    @Composable override fun icon()=CalendarInfo.icon()
    override fun build(ctx: SkillContext): Skill<*>?=null
}

internal object CalendarCancelInfo : SkillInfo("calendar-cancel") {
    override fun name(context: Context)=CalendarInfo.name(context)
    override fun sentenceExample(context: Context)=CalendarInfo.sentenceExample(context)
    @Composable override fun icon()=CalendarInfo.icon()
    override fun build(ctx: SkillContext): Skill<*>?=null
}
