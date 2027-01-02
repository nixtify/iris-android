package app.iris.capabilities.app

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.json.JSONObject

/** Opens an app. A name that fits several is given back with the choices, and the next call with one of them opens it. */
internal class AppOpen @Inject constructor(@ApplicationContext private val context: Context, private val apps: InstalledApps) : Capability {
    override val action = "app.open"
    override val opensApp = true

    override suspend fun run(args: HostArgs): HostResult {
        val found = apps.find(args.required("app"))
        if (found.isEmpty()) return HostResult.Failed(HostResult.Code.NOT_FOUND)
        val app = found.singleOrNull() ?: return HostResult.Failed(HostResult.Code.AMBIGUOUS, found.map { it.choice }, cards = listOf(found.chooser()))
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
        if (intent == null || !context.launch(intent)) return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        return HostResult.Ok(JSONObject().put("app", app.label), listOf(ChatCard.OpenedApp(app.label, app.packageName, null)), leaves = true)
    }
}
