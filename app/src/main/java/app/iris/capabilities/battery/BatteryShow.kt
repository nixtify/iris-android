package app.iris.capabilities.battery

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.skills.DeviceService
import app.iris.skills.localized
import com.anisync.android.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.json.JSONObject

/**
 * How full the battery is. `time_left` is an ISO 8601 duration (`PT3H20M`): until full while the phone charges, otherwise a rough
 * estimate until empty; it is missing when Android gives no basis for one.
 */
internal class BatteryShow @Inject constructor(@ApplicationContext private val context: Context) : Capability {
    override val action = "battery.show"

    override suspend fun run(args: HostArgs): HostResult {
        val device = DeviceService(context)
        val (percent, charging) = device.batteryStatus() ?: return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        val data = JSONObject().put("percent", percent).put("charging", charging)
        device.batteryTimeLeft()?.let { data.put("time_left", it.toIsoString()) }
        val detail = if (charging) context.localized(args.locale).getString(R.string.agent_charging) else null
        return HostResult.Ok(data, listOf(ChatCard.Status(StatusKind.BATTERY, "$percent %", detail, percent / 100f)))
    }
}
