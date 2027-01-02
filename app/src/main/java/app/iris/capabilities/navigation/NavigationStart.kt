package app.iris.capabilities.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Shows a place in the user's maps app, which plans the way. */
internal class NavigationStart @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "navigation.start"
    override val opensApp = true

    override suspend fun run(args: HostArgs): HostResult {
        val map = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(args.required("place"))))
        return if (context.launch(map)) HostResult.Ok(leaves = true) else HostResult.Failed(HostResult.Code.UNAVAILABLE)
    }
}
