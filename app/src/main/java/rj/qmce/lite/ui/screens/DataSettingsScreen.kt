package rj.qmce.lite.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import mqq.app.AppRuntime
import rj.qmce.lite.R
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import rj.qmce.lite.ui.wear.SettingsInfoButton
import rj.qmce.lite.ui.wear.SettingsListHeader
import rj.qmce.lite.ui.wear.SettingsNavButton
import rj.qmce.lite.ui.wear.SettingsSubHeader
import rj.qmce.lite.viewmodel.ChatListViewModel
import rj.qmce.lite.viewmodel.ContactsViewModel
import rj.qmce.lite.viewmodel.MyViewModel
import rj.qmce.lite.viewmodel.QZoneViewModel
import rj.qmce.lite.viewmodel.StorageViewModel
import rj.qmce.lite.viewmodel.formatBytes

@Composable
fun DataSettingsScreen(
    runtime: AppRuntime?,
    chatListVm: ChatListViewModel,
    contactsVm: ContactsViewModel,
    qZoneVm: QZoneViewModel,
    myVm: MyViewModel,
    storageVm: StorageViewModel,
    onOpenClearCache: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val operationStatus by myVm.operationStatus.collectAsState()
    val cacheState by storageVm.state.collectAsState()
    LaunchedEffect(Unit) { storageVm.refreshCacheSizes() }
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val kernelBytes = cacheState.kernelCacheBytes
    val appBytes = cacheState.appCacheBytes
    val totalBytes = cacheState.totalCacheBytes
    val kernelLabel = when {
        cacheState.scanning -> stringResource(R.string.data_scanning)
        kernelBytes != null -> formatBytes(kernelBytes)
        else -> stringResource(R.string.data_unavailable)
    }
    val appLabel = when {
        cacheState.scanning -> stringResource(R.string.data_scanning)
        appBytes != null -> formatBytes(appBytes)
        else -> stringResource(R.string.data_unavailable)
    }
    val totalLabel = when {
        cacheState.scanning -> stringResource(R.string.data_scanning)
        totalBytes != null -> formatBytes(totalBytes)
        else -> stringResource(R.string.data_unavailable)
    }
    val clearSubtitle = when {
        cacheState.clearing -> stringResource(R.string.data_clearing)
        cacheState.scanning -> stringResource(R.string.data_calculating_size)
        totalBytes != null -> stringResource(R.string.data_clear_subtitle_with_size, totalLabel)
        else -> stringResource(R.string.data_clear_subtitle_default)
    }

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "data-header") {
                SettingsListHeader(
                    text = stringResource(R.string.settings_data),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sec-sync") {
                SettingsSubHeader(
                    text = stringResource(R.string.data_sync_header),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sync-messages") {
                SettingsNavButton(
                    icon = Icons.Default.Sync,
                    title = stringResource(R.string.data_sync_messages),
                    subtitle = stringResource(R.string.data_sync_messages_summary),
                    onClick = { myVm.syncMessages(chatListVm) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sync-contacts") {
                SettingsNavButton(
                    icon = Icons.Default.Refresh,
                    title = stringResource(R.string.data_refresh_contacts),
                    subtitle = stringResource(R.string.data_refresh_contacts_summary),
                    onClick = { contactsVm.loadBuddies(runtime, forceRefresh = true) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sync-qzone") {
                SettingsNavButton(
                    icon = Icons.Default.Cached,
                    title = stringResource(R.string.data_refresh_qzone),
                    subtitle = stringResource(R.string.data_refresh_qzone_summary),
                    onClick = { qZoneVm.loadFeeds(forceRefresh = true) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            if (operationStatus.isNotBlank()) {
                item(key = "sync-status") {
                    Text(
                        operationStatus,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            item(key = "sec-storage") {
                SettingsSubHeader(
                    text = stringResource(R.string.data_storage_header),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "storage-kernel-cache") {
                SettingsInfoButton(
                    title = stringResource(R.string.data_kernel_cache),
                    subtitle = kernelLabel,
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "storage-app-cache") {
                SettingsInfoButton(
                    title = stringResource(R.string.data_app_temp),
                    subtitle = appLabel,
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "storage-total-cache") {
                SettingsInfoButton(
                    title = stringResource(R.string.data_total_cache),
                    subtitle = totalLabel,
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            if (cacheState.statusMessage.isNotBlank()) {
                item(key = "storage-status") {
                    Text(
                        cacheState.statusMessage,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            item(key = "storage-clear-cache") {
                SettingsNavButton(
                    icon = Icons.Default.DeleteSweep,
                    title = stringResource(R.string.data_clear_chat_cache),
                    subtitle = clearSubtitle,
                    onClick = {
                        if (!cacheState.clearing && !cacheState.scanning) {
                            onOpenClearCache()
                        }
                    },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
        }
    }
}
