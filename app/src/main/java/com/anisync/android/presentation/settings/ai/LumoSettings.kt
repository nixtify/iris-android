package com.anisync.android.presentation.settings.ai

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.presentation.settings.*
import org.stypox.dicio.iris.lumo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun LumoSettings(state:AiProviderUiState,viewModel:AiProviderViewModel,onSignIn:()->Unit) {
    val connection by LumoSession.connection.collectAsStateWithLifecycle()
    val conversation by LumoSession.conversationInfo.collectAsStateWithLifecycle()
    val phase by LumoSession.phase.collectAsStateWithLifecycle()
    val scope=rememberCoroutineScope()
    var action by remember { mutableStateOf(false) }
    var message by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableIntStateOf(0) }
    val idle=!action && !state.lumoApplying && phase==LumoPhase.IDLE
    val active=state.enabled && state.consent
    val presetLabels=listOf(stringResource(R.string.cloud_preset_fast),stringResource(R.string.cloud_preset_balanced),stringResource(R.string.cloud_preset_thinking))
    val modelLabels=listOf(stringResource(R.string.cloud_lumo_lite),stringResource(R.string.cloud_lumo_max),stringResource(R.string.cloud_lumo_apertus),stringResource(R.string.cloud_lumo_preview))
    val responseLabels=listOf(stringResource(R.string.cloud_response_fast),stringResource(R.string.cloud_response_thinking))
    fun run(work:suspend ()->Unit) {
        if(action || state.lumoApplying || phase!=LumoPhase.IDLE) return
        action=true;message=0
        scope.launch { try { work() } catch(e:CancellationException) { throw e } catch(_:Exception) { message=R.string.cloud_session_failed } finally { action=false } }
    }
    SettingsSectionLabel(stringResource(R.string.ai_section_lumo))
    SettingsGroup {
        SettingsItem(icon=Icons.Outlined.AutoAwesome,title=stringResource(R.string.lumo_status),subtitle=stringResource(when {
            !active -> R.string.lumo_status_off
            connection.error!=null -> R.string.cloud_session_failed
            connection.pageReady -> R.string.lumo_status_ready
            else -> R.string.lumo_status_waiting
        }),onClick={},enabled=false)
        SettingsItem(icon=Icons.Outlined.Tune,title=stringResource(R.string.cloud_preset),subtitle=LumoOptions.preset(state.lumoModel,state.lumoResponse).takeIf { it>=0 }?.let { presetLabels[it] } ?: stringResource(R.string.cloud_preset_custom),enabled=idle,onClick={sheet=1})
        SettingsItem(icon=Icons.Outlined.Memory,title=stringResource(R.string.ai_model),subtitle=LumoOptions.models.indexOf(state.lumoModel).takeIf { it>=0 }?.let { modelLabels[it] },enabled=idle,onClick={sheet=2})
        SettingsItem(icon=Icons.Outlined.Psychology,title=stringResource(R.string.cloud_response),subtitle=responseLabels[if(state.lumoResponse=="thinking") 1 else 0],enabled=idle,onClick={sheet=3})
        SettingsBlock {
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if(state.lumoApplying || action || phase!=LumoPhase.IDLE) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(when { LumoOptions.confirmed(state.lumoModel,state.lumoResponse,connection.pageReady,connection.controls) -> R.string.cloud_choice_applied; state.lumoApplied!=null || conversation.restorePending -> R.string.cloud_choice_pending; else -> R.string.cloud_choice_detail }),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    SettingsSectionLabel(stringResource(R.string.cloud_lumo_web))
    SettingsGroup {
        SettingsItem(icon=Icons.Outlined.OpenInNew,title=stringResource(R.string.cloud_show_webview),subtitle=stringResource(R.string.cloud_show_webview_detail),enabled=active && idle,onClick=onSignIn)
        SettingsItem(title=stringResource(R.string.lumo_sign_in),enabled=active && idle,onClick={LumoSession.openLogin();onSignIn()})
        SettingsItem(title=stringResource(R.string.lumo_test),enabled=active && idle,onClick={run { message=if(LumoSession.test()) R.string.lumo_test_ok else R.string.lumo_test_failed }})
        SettingsItem(title=stringResource(R.string.lumo_new_chat),enabled=active && idle,onClick={run { LumoSession.newConversation() }})
        SettingsItem(title=stringResource(R.string.lumo_reload),enabled=active && idle,onClick={LumoSession.reload()})
        SwitchSettingsItem(icon=Icons.Outlined.PrivacyTip,title=stringResource(R.string.cloud_guest_cleanup),subtitle=stringResource(R.string.cloud_guest_cleanup_detail),checked=state.lumoCleanup,onCheckedChange=viewModel::setLumoCleanup)
        SettingsItem(title=stringResource(R.string.lumo_clear),subtitle=stringResource(R.string.cloud_clear_detail),enabled=idle,onClick={run { LumoSession.clearLocalWebData() }})
        if(message!=0) SettingsBlock { Text(stringResource(message),style=MaterialTheme.typography.bodySmall) }
    }
    when(sheet) {
        1 -> ChoiceSheet(stringResource(R.string.cloud_preset),presetLabels.mapIndexed { i,label->i.toString() to label },LumoOptions.preset(state.lumoModel,state.lumoResponse).toString(),{val c=LumoOptions.presets[it.toInt()];viewModel.setLumoChoice(c.model,c.response)},{sheet=0})
        2 -> ChoiceSheet(stringResource(R.string.ai_model),LumoOptions.models.zip(modelLabels).filter { it.first in LumoOptions.selectableModels },state.lumoModel,{viewModel.setLumoChoice(model=it)},{sheet=0})
        3 -> ChoiceSheet(stringResource(R.string.cloud_response),LumoOptions.responses.zip(responseLabels),state.lumoResponse,{viewModel.setLumoChoice(response=it)},{sheet=0})
    }
}
