package org.stypox.dicio.iris

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.stypox.dicio.iris.agent.PersonaPack
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.core.IrisPrefs
import org.stypox.dicio.iris.core.PersonaStore
import javax.inject.Inject
import javax.inject.Singleton

/** Holds Iris settings, imported personalities and the alarm actions (no AI model involved). */
@Singleton
class IrisAssistant @Inject constructor(@ApplicationContext private val context: Context) {
    val prefs = IrisPrefs(context)
    val personas = PersonaStore(context)
    val alarms = AlarmActions(context)

    /** The imported personality in use, or null for the built-in style. */
    fun activePack(): PersonaPack? = personas.find(prefs.personaPackId)
}
