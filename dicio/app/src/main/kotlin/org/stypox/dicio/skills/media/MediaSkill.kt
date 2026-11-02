package org.stypox.dicio.skills.media

import android.media.AudioManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat.getSystemService
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.sentences.Sentences.Media

class MediaSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Media>)
    : StandardRecognizerSkill<Media>(correspondingSkillInfo, data) {

    // Iris: no blind global media-key success; target an actual controllable session.
    override suspend fun generateOutput(ctx: SkillContext, inputData: Media): SkillOutput =
        org.stypox.dicio.iris.actions.MediaSessionActions.perform(ctx,inputData)

    companion object {
        val TAG: String = MediaSkill::class.simpleName!!
    }
}
