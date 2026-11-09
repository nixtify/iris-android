package org.stypox.dicio.iris.provider

import org.stypox.dicio.iris.lumo.LumoCapability

/** Cloud can rephrase a request; the unchanged local Brain must independently agree before confirmation. */
object CloudActionPolicy {
    val labels=setOf("weather","time","date","alarm_set","alarm_next","alarm_list","timer_set","timer_query","timer_cancel","calendar_query","calendar_create","school_timetable","school_next_lesson","school_room","school_exams","school_homework","school_cancelled","school_messages","battery","calculator","open_app","call","navigation","tasks_list","tasks_create","music_play","music_pause","music_next","music_previous","flashlight_on","flashlight_off")
    val capabilities=labels.map { LumoCapability(it,it.replace('_',' '),"") }
    fun accepts(proposed:String,inferred:String,confidence:Float):Boolean = proposed in labels && proposed==inferred && confidence.isFinite() && confidence>=0.7f
    fun confirmable(created:Long,now:Long,proposalRevision:Long,currentRevision:Long) = fresh(created,now) && proposalRevision==currentRevision
    fun fresh(created:Long,now:Long):Boolean = created>=0 && now>=created && now-created<=300_000
}
