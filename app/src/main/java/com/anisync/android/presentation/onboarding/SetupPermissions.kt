package com.anisync.android.presentation.onboarding

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionGroupItem

/** A permission as a page of setup sees it: [ask] shows Android's question, or its settings when Android does not ask any more. */
internal class PermissionAsk(val granted: Boolean, val refused: Boolean, val ask: () -> Unit)

/** [settings]: where the permission is given when Android no longer asks; by default the page of the app. */
@Composable
internal fun rememberPermissionAsk(vararg permissions: String, settings: Intent? = null, onChange: () -> Unit = {}): PermissionAsk {
    val context = LocalContext.current
    val activity = LocalActivity.current
    fun given() = permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    var granted by remember { mutableStateOf(given()) }
    // Android tells a "don't ask again" only after a question. Then the next tap opens the settings, never the answer itself.
    var refused by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = given()
        refused = !granted && permissions.none { activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        onChange()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = given() }
    return PermissionAsk(granted, refused && !granted) {
        if (refused) context.open(settings ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        else launcher.launch(arrayOf(*permissions))
    }
}

/** One permission and what it is for; without it the row asks for it. */
@Composable
internal fun PermissionCard(icon: ImageVector, title: String, desc: String, granted: Boolean, modifier: Modifier = Modifier, refused: Boolean = false, onAllow: () -> Unit) {
    OrionGroupItem(0, 1, modifier, selected = granted, onClick = if (granted) null else onAllow) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(if (refused) stringResource(R.string.setup_refused) else desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (granted) Icons.Filled.CheckCircle else Icons.Outlined.AddCircle, stringResource(if (granted) R.string.onb_perm_granted else R.string.onb_perm_allow), Modifier.size(24.dp))
        }
    }
}

/** Whether the system gesture opens Iris. */
internal fun isAssistant(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    else Settings.Secure.getString(context.contentResolver, "assistant")?.substringBefore('/') == context.packageName

/** The system's page "Digital assistant app": pick Iris there. (The role-request dialog gave no result on several phones.) */
internal fun openAssistantChoice(context: Context) {
    listOf(Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS).firstOrNull { context.open(Intent(it)) }
}

/** False when no page answers to [page]. */
internal fun Context.open(page: Intent): Boolean = runCatching { startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
