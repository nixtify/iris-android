package org.stypox.dicio.iris.music

import org.stypox.dicio.iris.nlu.nluRegex as musicRegex

import android.Manifest
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.*
import org.stypox.dicio.R
import org.stypox.dicio.iris.actions.StructuredOutput
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.dialogue.DialogReply
import java.util.concurrent.atomic.AtomicBoolean

object MusicPrefs {
    fun allowed(context: Context)=context.getSharedPreferences("iris-capabilities",0).getBoolean("shazam-allowed",false)
    fun allow(context: Context,value: Boolean) { context.getSharedPreferences("iris-capabilities",0).edit().putBoolean("shazam-allowed",value).apply() }
}
object MusicInfo : SkillInfo("music-recognition") {
    override fun name(context: Context)=if(context.resources.configuration.locales[0].language=="en") "Identify music · Shazam" else "Musik erkennen · Shazam"
    override fun sentenceExample(context: Context)=if(context.resources.configuration.locales[0].language=="en") "What song is this?" else "Welches Lied ist das?"
    override val neededPermissions=listOf(Permission.NormalPermission(R.string.iris_music_microphone,Manifest.permission.RECORD_AUDIO))
    @Composable override fun icon()=rememberVectorPainter(Icons.Default.MusicNote)
    override val renderSettings: (@Composable () -> Unit) = { org.stypox.dicio.iris.ui.IrisMusicSettings() }
    override fun build(ctx: SkillContext): Skill<*> = MusicSkill()
}
object MusicCommands {
    fun matches(text: String,language: String): Boolean {
        if(language !in setOf("de","en"))return false
        val t=DialogReply.normalize(text)
        if (t.length>300) return false
        if (t in setOf("erkenne musik","erkenne das lied","erkenne den song","welches lied ist das","was ist das für ein lied","was ist das für ein song","shazam","starte musikerkennung","identify music","identify this song","what song is this","recognize this song","recognise this song")) return true
        if (musicRegex("^(?:starte|start|benutze|use) shazam$").matches(t)) return true
        val subject=musicRegex("\\b(?:lied|song|musik|stück|stueck|track|music|tune)\\b").containsMatchIn(t)
        if (!subject) return false
        if (musicRegex("\\b(?:aktuell|aktuelle|aktuellen|gerade|currently|playing)\\b").containsMatchIn(t)) return false
        return musicRegex("^(?:erkenne|erkenn|identifiziere|recognize|recognise|identify|find out|finde heraus|rausfinden|herausfinden)\\b").containsMatchIn(t) ||
            musicRegex("^(?:wie heißt|wie heisst|was ist|welches lied|welcher song|what song|what is|what s)\\b").containsMatchIn(t) &&
            musicRegex("\\b(?:das|dieses|dieser|hier|this|that)\\b").containsMatchIn(t)
    }
}
class MusicSkill : Skill<Boolean>(MusicInfo,Specificity.HIGH) {
    override fun score(ctx: SkillContext,input: String)=(if(MusicCommands.matches(input,ctx.locale.language))AlwaysBestScore else AlwaysWorstScore) to true
    override suspend fun generateOutput(ctx: SkillContext,inputData: Boolean): SkillOutput {
        if(!MusicPrefs.allowed(ctx.android)) {
            val answered=AtomicBoolean(false)
            val consent=object : Skill<Boolean?>(MusicInfo,Specificity.HIGH) {
                override fun score(ctx: SkillContext,input: String): Pair<Score,Boolean?> {
                    val answer=DialogReply.confirmation(input)
                    return (if(answer==null)AlwaysWorstScore else AlwaysBestScore) to answer
                }
                override suspend fun generateOutput(ctx: SkillContext,inputData: Boolean?): SkillOutput {
                    if(!answered.compareAndSet(false,true) || inputData!=true)return StructuredOutput(Situation.DIALOG_CANCELLED)
                    MusicPrefs.allow(ctx.android,true)
                    return runRecognition(ctx)
                }
            }
            return object : StructuredOutput(Situation.MUSIC_CONSENT) {
                override fun getInteractionPlan(ctx: SkillContext)=InteractionPlan.ReplaceSubInteraction(reopenMicrophone=true,nextSkills=listOf(consent))
            }
        }
        return runRecognition(ctx)
    }
    private suspend fun runRecognition(ctx: SkillContext): SkillOutput = when(val result=MusicRecognition.recognize()) {
        is MusicResult.Found -> MusicResultOutput(result.track)
        MusicResult.NoMatch -> StructuredOutput(Situation.MUSIC_NO_MATCH)
        MusicResult.Cancelled -> StructuredOutput(Situation.DIALOG_CANCELLED)
        is MusicResult.Failed -> StructuredOutput(Situation.MUSIC_FAILED,mapOf("reason" to failureText(result.reason,ctx.locale.language=="en")))
    }
    private fun failureText(reason: MusicFailure,en: Boolean)=when(reason) {
        MusicFailure.MICROPHONE -> if(en)"The microphone could not record the sample." else "Die Mikrofonaufnahme konnte nicht erstellt werden."
        MusicFailure.NATIVE -> if(en)"The native fingerprint module could not process the sample." else "Das native Fingerabdruckmodul konnte die Aufnahme nicht verarbeiten."
        MusicFailure.NETWORK -> if(en)"Shazam could not be reached or rejected the request." else "Shazam war nicht erreichbar oder hat die Anfrage abgelehnt."
        MusicFailure.RATE_LIMIT -> if(en)"Shazam has temporarily limited requests." else "Shazam begrenzt die Anfragen vorübergehend."
        MusicFailure.RESPONSE -> if(en)"Shazam returned no usable recognition response." else "Shazam hat keine nutzbare Erkennungsantwort geliefert."
        MusicFailure.NOT_VISIBLE -> if(en)"Recognition only runs while Iris is visible." else "Die Erkennung läuft nur bei sichtbarer Iris-App."
    }
}
