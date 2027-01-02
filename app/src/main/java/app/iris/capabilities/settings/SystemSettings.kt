package app.iris.capabilities.settings

import android.content.Context
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.launch
import app.iris.skills.SystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.device.SystemPanel

/** The panel's name in the contract. */
internal val SystemPanel.id: String get() = name.lowercase(Locale.ROOT)

private fun HostArgs.panel(): SystemPanel? = required("panel").let { id -> SystemPanel.entries.firstOrNull { it.id == id } }

/** Opens a page of Android's settings. An app may not switch these itself, so nothing is said about what is on now. */
internal class SettingsOpen @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "settings.open"
    override val opensApp = true

    override suspend fun run(args: HostArgs): HostResult {
        val opened = args.panel()?.let { context.launch(SystemService(context).panelIntent(it)) } ?: false
        return if (opened) HostResult.Ok(leaves = true) else HostResult.Failed(HostResult.Code.UNAVAILABLE)
    }
}

/** Whether something is on, where Android lets an app read it. */
internal class SettingsState @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "settings.state"
    override val endsWithTurn = true

    override suspend fun run(args: HostArgs): HostResult =
        args.panel()?.let { SystemService(context).readState(it) }?.let { HostResult.Ok(JSONObject().put("on", it)) } ?: HostResult.Failed(HostResult.Code.UNAVAILABLE)
}
