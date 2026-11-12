package com.anisync.android.presentation.settings.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.settings.SettingsItem

/** The app's existing bottom-sheet/list pattern, scrollable even with large fonts or a long model catalogue. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceSheet(title:String, choices:List<Pair<String,String>>, selected:String, onSelect:(String)->Unit, onDismiss:()->Unit) {
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        LazyColumn(Modifier.fillMaxWidth().testTag("choice-sheet"),contentPadding=PaddingValues(12.dp)) {
            item { Text(title,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.padding(12.dp)) }
            items(choices,key={it.first}) { (id,label) ->
                SettingsItem(title=label,onClick={ onSelect(id);onDismiss() },trailingContent={ if(id==selected) Icon(Icons.Filled.CheckCircle,null,tint=MaterialTheme.colorScheme.primary) })
            }
        }
    }
}
