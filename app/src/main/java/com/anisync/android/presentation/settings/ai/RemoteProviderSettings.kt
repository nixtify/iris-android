package com.anisync.android.presentation.settings.ai

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.settings.*
import com.anisync.android.presentation.settings.components.*
import org.stypox.dicio.iris.provider.CloudCatalog

@Composable
fun RemoteProviderSettings(state:AiProviderUiState,viewModel:AiProviderViewModel) {
    val service=CloudCatalog.find(state.provider) ?: return
    val context=LocalContext.current
    var keyDialog by remember(state.provider) { mutableStateOf(false) }
    var modelDialog by remember(state.provider) { mutableStateOf(false) }
    var models by remember(state.provider) { mutableStateOf(false) }
    var key by remember(state.provider) { mutableStateOf("") }
    var model by remember(state.provider,state.remoteModel) { mutableStateOf(state.remoteModel) }
    SettingsSectionLabel(providerName(state.provider))
    SettingsGroup {
        if(service.keyRequired) SettingsItem(icon=Icons.Outlined.Key,title=stringResource(R.string.ai_key_label),subtitle=stringResource(if(state.remoteKeySet) R.string.ai_key_saved else R.string.ai_key_missing),onClick={keyDialog=true},trailingContent={
            if(state.remoteKeySet) IconButton(onClick=viewModel::clearRemoteKey) { Icon(Icons.Outlined.Delete,stringResource(R.string.ai_key_remove)) }
        })
        SettingsItem(icon=Icons.Outlined.Memory,title=stringResource(R.string.ai_model),subtitle=state.remoteModel.ifBlank { stringResource(R.string.ai_model_none) },onClick={modelDialog=true})
        SettingsItem(icon=Icons.Outlined.CloudDownload,title=stringResource(R.string.cloud_load_models),subtitle=stringResource(R.string.cloud_load_models_detail),enabled=state.enabled && state.consent && (!service.keyRequired || state.remoteKeySet) && !state.remoteBusy,onClick={models=true;viewModel.loadRemoteModels()})
        if(service.keyUrl.isNotBlank()) SettingsItem(icon=Icons.Outlined.OpenInNew,title=stringResource(R.string.cloud_get_key),subtitle=java.net.URI(service.keyUrl).host,onClick={
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(service.keyUrl))) }
        })
        if(state.remoteBusy) SettingsBlock { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if(state.remoteError) SettingsBlock { Text(stringResource(R.string.cloud_settings_error),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
    }
    if(keyDialog) IrisDialog(title=stringResource(R.string.ai_key_label),confirmLabel=stringResource(R.string.ai_key_save),cancelLabel=stringResource(android.R.string.cancel),confirmEnabled=key.isNotBlank(),onConfirm={if(viewModel.saveRemote(state.remoteModel,key.trim())) { key="";keyDialog=false }},onDismiss={key="";keyDialog=false}) {
        IrisTextField(key,{key=it},stringResource(R.string.ai_key_label),secret=true,isError=state.remoteError)
        if(state.remoteError) Text(stringResource(R.string.cloud_settings_error),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
    }
    if(modelDialog) IrisDialog(title=stringResource(R.string.ai_model),confirmLabel=stringResource(R.string.ai_key_save),cancelLabel=stringResource(android.R.string.cancel),confirmEnabled=model.isNotBlank() && model.length<=200,onConfirm={if(viewModel.saveRemote(model)) modelDialog=false},onDismiss={modelDialog=false}) {
        IrisTextField(model,{model=it},stringResource(R.string.cloud_model_id),isError=state.remoteError)
        if(state.remoteError) Text(stringResource(R.string.cloud_settings_error),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.cloud_model_id_detail),style=MaterialTheme.typography.bodySmall)
    }
    if(models && !state.remoteBusy) {
        if(state.remoteModels.isNotEmpty()) ChoiceSheet(stringResource(R.string.ai_model),state.remoteModels.map { it.id to it.name },state.remoteModel,{viewModel.saveRemote(it)},{models=false})
        else IrisDialog(title=stringResource(R.string.ai_model),confirmLabel=stringResource(android.R.string.ok),cancelLabel=stringResource(android.R.string.cancel),confirmEnabled=true,onConfirm={models=false},onDismiss={models=false}) { Text(stringResource(if(state.remoteError) R.string.ai_models_failed else R.string.ai_models_empty)) }
    }
}
