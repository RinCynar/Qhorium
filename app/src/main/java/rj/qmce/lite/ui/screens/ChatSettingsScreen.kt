package rj.qmce.lite.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import rj.qmce.lite.R
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.tencent.qqnt.kernel.nativeinterface.RecentContactInfo
import rj.qmce.lite.ui.wear.QmceListHeader
import rj.qmce.lite.viewmodel.GroupManagementState
import rj.qmce.lite.viewmodel.ChatSettingsViewModel

@Composable
fun ChatSettingsScreen(
    contact: RecentContactInfo,
    peerUid: String,
    peerUin: Long,
    displayName: String,
    vm: ChatSettingsViewModel,
    groupManagementState: GroupManagementState? = null,
    onOpenGroupManagement: (() -> Unit)? = null,
    onBack: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val isGroup = contact.chatType == 2
    LaunchedEffect(contact, peerUid, peerUin, displayName) {
        vm.load(contact, peerUin, peerUid, displayName)
    }

    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "settings-header") {
                QmceListHeader(
                    text = if (isGroup) stringResource(R.string.chat_settings_title_group) else stringResource(R.string.chat_settings_title_c2c),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            item(key = "settings-top") {
                Button(
                    onClick = vm::togglePinned,
                    enabled = !state.busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = if (state.pinned) {
                        ButtonDefaults.filledVariantButtonColors()
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                    secondaryLabel = { Text(stringResource(R.string.chat_settings_pin_desc)) },
                ) { Text(if (state.pinned) stringResource(R.string.chat_settings_pinned) else stringResource(R.string.chat_settings_pin)) }
            }
            item(key = "settings-muted") {
                Button(
                    onClick = vm::toggleMuted,
                    enabled = !state.busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = if (state.muted) {
                        ButtonDefaults.filledVariantButtonColors()
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = { Icon(Icons.Default.NotificationsOff, contentDescription = null) },
                    secondaryLabel = { Text(stringResource(R.string.chat_settings_mute_desc)) },
                ) { Text(if (state.muted) stringResource(R.string.chat_settings_muted) else stringResource(R.string.chat_settings_mute)) }
            }
            if (isGroup && groupManagementState?.groupCode == peerUin &&
                groupManagementState.canManage && onOpenGroupManagement != null
            ) {
                item(key = "settings-group-management") {
                    Button(
                        onClick = onOpenGroupManagement,
                        enabled = !state.busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                        icon = { Icon(Icons.Default.NotificationsOff, contentDescription = null) },
                        secondaryLabel = { Text(stringResource(R.string.chat_settings_group_admin_desc)) },
                    ) { Text(stringResource(R.string.chat_settings_group_admin)) }
                }
            }
            if (state.busy) {
                item(key = "settings-busy") {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(8.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            (state.errorRes != null || state.error != null).takeIf { it }?.let {
                item(key = "settings-error") {
                    val message = state.errorRes?.let { stringResource(it) } ?: state.error.orEmpty()
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                    )
                }
            }
        }
    }
}
