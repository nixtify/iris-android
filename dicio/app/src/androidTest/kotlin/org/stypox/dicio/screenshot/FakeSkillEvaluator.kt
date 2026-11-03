package org.stypox.dicio.screenshot

import kotlinx.coroutines.flow.MutableStateFlow
import org.dicio.skill.skill.Permission
import org.stypox.dicio.eval.SkillEvaluator
import org.stypox.dicio.io.input.InputEvent
import org.stypox.dicio.ui.home.InteractionLog

class FakeSkillEvaluator : SkillEvaluator {
    override val state: MutableStateFlow<InteractionLog> = MutableStateFlow(
        InteractionLog(
            interactions = listOf(),
            pendingQuestion = null,
        )
    )

    override var permissionRequester: suspend (List<Permission>) -> Boolean = { true }

    // Iris: screenshot fixtures expose no real Android tools or cloud actions.
    override fun lumoConfiguration() = org.stypox.dicio.iris.lumo.LumoConfiguration("en", emptyList())

    override fun processInputEvent(event: InputEvent) {
    }
}
