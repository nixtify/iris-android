package app.iris.assistant

/** The system assistant gesture starts listening; opening the preview in Settings does not. */
object AssistantInvocation {
    fun listen(action: String?, requested: Boolean?): Boolean = requested
        ?: (action == "android.intent.action.ASSIST" || action == "android.intent.action.VOICE_COMMAND")
}
