package org.stypox.dicio.iris.actions

import android.content.Context
import androidx.compose.runtime.Composable
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillInfo
import org.stypox.dicio.skills.media.MediaInfo

/** App handover needs no notification permission; active-session controls still do. */
internal object MusicHandoverInfo : SkillInfo("media-play-request") {
    override fun name(context: Context)=MediaInfo.name(context)
    override fun sentenceExample(context: Context)=MediaInfo.sentenceExample(context)
    @Composable override fun icon()=MediaInfo.icon()
    override fun build(ctx: SkillContext): Skill<*>?=null
}
