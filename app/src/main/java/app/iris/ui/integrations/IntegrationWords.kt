package app.iris.ui.integrations

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.iris.integrations.CheckFault
import app.iris.integrations.Integration
import app.iris.integrations.IntegrationTool
import app.iris.integrations.Kept
import app.iris.integrations.Listed
import app.iris.integrations.ServerAddress
import app.iris.integrations.TokenState
import app.iris.integrations.Use
import com.anisync.android.R
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Where the requests go, as the user should read it: this phone, or the name of the other computer. */
@Composable
internal fun place(integration: Integration): String {
    val host = integration.url.toHttpUrlOrNull()?.host.orEmpty()
    return if (host == ServerAddress.LOOPBACK) stringResource(R.string.integrations_on_this_phone) else host
}

/** How the integration stands, in one line. */
@Composable
internal fun standing(listed: Listed, checking: Boolean): String {
    val it = listed.integration
    return when {
        checking -> stringResource(R.string.integrations_checking)
        !it.on -> stringResource(R.string.integrations_off)
        listed.token == TokenState.LOST -> stringResource(R.string.integrations_token_lost_short)
        it.fault != null -> stringResource(faultTitle(it.fault))
        it.checkedAt == null -> stringResource(R.string.integrations_unchecked)
        else -> stringResource(R.string.integrations_ready, it.tools.count { tool -> tool.use != Use.OFF }, it.tools.size)
    }
}

@StringRes
internal fun faultTitle(fault: CheckFault): Int = when (fault) {
    CheckFault.UNREACHABLE -> R.string.integrations_fault_unreachable
    CheckFault.UNAUTHORIZED -> R.string.integrations_fault_token
    CheckFault.NOT_FOUND, CheckFault.NOT_MCP, CheckFault.ADDRESS -> R.string.integrations_fault_address
    CheckFault.VERSION -> R.string.integrations_fault_version
    CheckFault.TOO_BIG, CheckFault.PROTOCOL, CheckFault.SERVER, CheckFault.STOPPED, CheckFault.OTHER -> R.string.integrations_fault_other
    CheckFault.BUSY -> R.string.integrations_fault_busy
}

/** What the user can do about it. */
@StringRes
internal fun faultHelp(fault: CheckFault): Int = when (fault) {
    CheckFault.UNREACHABLE -> R.string.integrations_help_unreachable
    CheckFault.UNAUTHORIZED -> R.string.integrations_help_token
    CheckFault.NOT_FOUND, CheckFault.NOT_MCP, CheckFault.ADDRESS -> R.string.integrations_help_address
    CheckFault.VERSION -> R.string.integrations_help_version
    CheckFault.TOO_BIG, CheckFault.PROTOCOL, CheckFault.SERVER, CheckFault.STOPPED, CheckFault.OTHER -> R.string.integrations_help_other
    CheckFault.BUSY -> R.string.integrations_help_busy
}

/** What is wrong with what was typed; null when nothing is. */
@StringRes
internal fun keptFault(kept: Kept?): Int? = when (kept) {
    null, is Kept.Done -> null
    is Kept.BadAddress -> when (kept.fault) {
        ServerAddress.Fault.NO_ADDRESS -> R.string.integrations_bad_address
        ServerAddress.Fault.NOT_ENCRYPTED -> R.string.integrations_bad_http
        ServerAddress.Fault.EXTRAS -> R.string.integrations_bad_extras
    }
    Kept.BadToken -> R.string.integrations_bad_token
    Kept.Twice -> R.string.integrations_twice
    Kept.NotWritten -> R.string.integrations_not_written
}

@Composable
internal fun useWord(tool: IntegrationTool): String = stringResource(
    when {
        tool.use == Use.OFF -> R.string.integrations_use_off
        tool.changed -> R.string.integrations_use_changed
        tool.use == Use.FREE -> R.string.integrations_use_free
        else -> R.string.integrations_use_ask
    },
)

/** "Just now", "5 minutes ago". */
@Composable
internal fun ago(at: Long): String {
    val now = System.currentTimeMillis()
    return if (now - at < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.integrations_just_now) else DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
}
