package app.iris.voice

/** One utterance. Manual send stops capture, waits for the final decode and can submit at most once. */
class VoiceTurnCapture {
    private var partial=""
    private var finalText:String?=null
    private var forcedPartial:String?=null
    private var forceRequested=false
    private var closed=false
    private fun usable(text:String)=text.trim().takeUnless { it.isEmpty() || it=="…" || it=="..." }

    @Synchronized fun recordPartial(text:String) { if(!closed && !forceRequested) partial=usable(text).orEmpty() }
    @Synchronized fun recordFinal(text:String) { if(!closed) usable(text)?.let { finalText=it } }
    @Synchronized fun requestForceSend():Boolean {
        if(closed || forceRequested || finalText!=null) return false
        forceRequested=true;forcedPartial=usable(partial)
        return true
    }
    @Synchronized fun hasForcedFallback()=forceRequested && forcedPartial!=null && !closed
    @Synchronized fun cancel() { closed=true;partial="";finalText=null;forcedPartial=null }
    @Synchronized fun finish():String? {
        if(closed) return null
        closed=true
        // Some engines end without a final event after tap-stop: use only the words visible at the tap.
        return finalText ?: forcedPartial
    }
}
