package app.iris.assistant

import app.iris.agent.AgentResult
import app.iris.agent.host.HostTurn
import com.anisync.android.R

/** What an action has done, in the app's own words ("Timer set"), where Iris does not say it herself: after a stop, and beside a proposal. */
internal object DoneWords {
    private const val MAX_LINES = 5

    /**
     * The notice of a turn that was stopped. Lookups do not count. "Nothing was changed" stands there only when it is certain: an action
     * that did not say what came of it is named as one that may be done.
     */
    fun stopped(result: AgentResult.Done, turn: HostTurn): ChatCard.Stopped {
        val changes = result.actions.filter { it.mayHaveChanged }.sortedByDescending { it.ok }
        val shown = changes.take(MAX_LINES).groupBy({ it.ok }) { turn.string(of(it.id)) }
        val done = shown[true].orEmpty(); val maybe = shown[false].orEmpty().map { turn.string(R.string.stopped_maybe, it) }
        val title = when { changes.isEmpty() -> R.string.stopped_nothing; done.isEmpty() -> R.string.stopped_only_maybe; else -> R.string.stopped_done }
        return ChatCard.Stopped(turn.string(title), done, maybe, (changes.size - MAX_LINES).takeIf { it > 0 }?.let { turn.string(R.string.stopped_more, it) })
    }

    fun knows(action: String): Boolean = of(action) != R.string.done_other

    /** The words for [action], for one without any a plain "done something". */
    fun of(action: String): Int = when (action) {
        "alarm.set" -> R.string.done_alarm_set
        "alarm.dismiss" -> R.string.done_alarm_dismiss
        "anime.progress" -> R.string.done_anime_progress
        "anime.status" -> R.string.done_anime_status
        "anime.refresh" -> R.string.done_anime_refresh
        "app.open" -> R.string.done_app_open
        "calendar.event" -> R.string.done_calendar_event
        "call.start" -> R.string.done_call_start
        "device.volume" -> R.string.done_device_volume
        "device.brightness" -> R.string.done_device_brightness
        "device.sound_mode" -> R.string.done_device_sound_mode
        "device.dnd" -> R.string.done_device_dnd
        "entry.undo" -> R.string.done_entry_undo
        "favorite.run" -> R.string.done_favorite_run
        "flashlight.set" -> R.string.done_flashlight_set
        "list.create" -> R.string.done_list_create
        "list.update" -> R.string.done_list_change
        "list.delete" -> R.string.done_list_delete
        "list.add_section" -> R.string.done_section_create
        "list.rename_section", "list.move_section" -> R.string.done_section_change
        "list.delete_section" -> R.string.done_section_delete
        "list.add" -> R.string.done_list_add
        "list.check" -> R.string.done_list_check
        "list.update_item" -> R.string.done_item_change
        "list.move_item" -> R.string.done_item_move
        "list.delete_items" -> R.string.done_list_remove
        "memory.remember" -> R.string.done_memory_remember
        "memory.forget" -> R.string.done_memory_forget
        "music.control" -> R.string.done_music_control
        "navigation.start" -> R.string.done_navigation_start
        "note.create" -> R.string.done_note_create
        "note.append", "note.edit", "note.rewrite", "note.rename", "note.tag", "note.pin" -> R.string.done_note_change
        "note.move", "note.reorder" -> R.string.done_note_move
        "note.delete" -> R.string.done_note_delete
        "note.merge" -> R.string.done_note_merge
        "note.create_folder" -> R.string.done_folder_create
        "note.rename_folder", "note.move_folder", "note.sort_folder" -> R.string.done_folder_change
        "note.delete_folder" -> R.string.done_folder_delete
        "tag.rename" -> R.string.done_tag_rename
        "tag.delete" -> R.string.done_tag_delete
        "notification.reply" -> R.string.done_notification_reply
        "reminder.create" -> R.string.done_reminder_create
        "reminder.delete" -> R.string.done_reminder_delete
        "reminder.move", "reminder.snooze" -> R.string.done_reminder_move
        "reminder.rename" -> R.string.done_reminder_rename
        "reminder.clear" -> R.string.done_reminder_clear
        "search.web" -> R.string.done_search_web
        "settings.open" -> R.string.done_settings_open
        "song.recognize" -> R.string.done_song_recognize
        "stopwatch.start" -> R.string.done_stopwatch_start
        "stopwatch.stop" -> R.string.done_stopwatch_stop
        "stopwatch.reset" -> R.string.done_stopwatch_reset
        "task.create" -> R.string.done_task_create
        "timer.set", "timer.sequence" -> R.string.done_timer_set
        "timer.cancel" -> R.string.done_timer_cancel
        "timer.skip", "timer.pause", "timer.resume", "timer.extend" -> R.string.done_timer_change
        else -> R.string.done_other
    }
}
