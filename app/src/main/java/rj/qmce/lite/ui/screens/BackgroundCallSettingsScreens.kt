package rj.qmce.lite.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import rj.qmce.lite.R
import rj.qmce.lite.notify.QmceMessageRefreshScheduler
import rj.qmce.lite.service.QmceKeepAliveService
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import rj.qmce.lite.ui.wear.SettingsListHeader
import rj.qmce.lite.ui.wear.SettingsSubHeader
import rj.qmce.lite.ui.wear.SettingsSwitch
import rj.qmce.lite.util.QmceDevice
import rj.qmce.lite.viewmodel.SettingsViewModel

@Composable
fun BackgroundSettingsScreen(
    settingsVm: SettingsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val settings by settingsVm.settings.collectAsState()
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val isWear = QmceDevice.isWear(context)
    val showLiveUpdates = isWear && Build.VERSION.SDK_INT >= 37

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "bg-header") {
                SettingsListHeader(
                    text = stringResource(R.string.bg_header),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sec-keepalive") {
                SettingsSubHeader(
                    text = stringResource(R.string.bg_keepalive_header),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "notify-keepalive") {
                SettingsSwitch(
                    checked = settings.keepAlive,
                    onCheckedChange = { enabled ->
                        settingsVm.setKeepAlive(enabled)
                        QmceKeepAliveService.sync(context, loggedIn = true)
                        if (!enabled) QmceKeepAliveService.stop(context)
                        else QmceKeepAliveService.startIfEnabled(context)
                    },
                    label = stringResource(R.string.bg_keepalive_label),
                    secondaryLabel = stringResource(R.string.bg_keepalive_summary),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sec-refresh") {
                SettingsSubHeader(
                    text = stringResource(R.string.bg_refresh_header),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "notify-refresh") {
                Button(
                    onClick = {
                        val next = nextRefreshMode(settings.messageRefreshMode)
                        settingsVm.setMessageRefreshMode(next)
                        QmceMessageRefreshScheduler.onSettingsChanged(context)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ButtonDefaults.minimumVerticalListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    secondaryLabel = {
                        Text(refreshLabel(settings.messageRefreshMode), maxLines = 2)
                    },
                ) {
                    Text(stringResource(R.string.bg_refresh_rate))
                }
            }
            if (isWear) {
                item(key = "sec-wear") {
                    SettingsSubHeader(
                        text = stringResource(R.string.bg_wear_header),
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier.transformedHeight(this, transformationSpec),
                    )
                }
                if (showLiveUpdates) {
                    item(key = "notify-live-updates") {
                        SettingsSwitch(
                            checked = settings.liveUpdates,
                            onCheckedChange = settingsVm::setLiveUpdates,
                            label = stringResource(R.string.bg_live_updates),
                            transformation = SurfaceTransformation(transformationSpec),
                            modifier = Modifier.transformedHeight(this, transformationSpec),
                        )
                    }
                }
                item(key = "notify-voice-bg") {
                    SettingsSwitch(
                        checked = settings.voiceBackground,
                        onCheckedChange = settingsVm::setVoiceBackground,
                        label = stringResource(R.string.bg_voice_bg),
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier.transformedHeight(this, transformationSpec),
                    )
                }
                item(key = "notify-voice-ongoing") {
                    SettingsSwitch(
                        checked = settings.voiceOngoingSurface,
                        onCheckedChange = settingsVm::setVoiceOngoingSurface,
                        label = stringResource(R.string.bg_voice_ongoing),
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier.transformedHeight(this, transformationSpec),
                    )
                }
            }
        }
    }
}

@Composable
internal fun refreshLabel(mode: String): String = when (mode) {
    SettingsViewModel.REFRESH_15S -> stringResource(R.string.bg_refresh_15s)
    SettingsViewModel.REFRESH_30S -> stringResource(R.string.bg_refresh_30s)
    SettingsViewModel.REFRESH_1M -> stringResource(R.string.bg_refresh_1m)
    SettingsViewModel.REFRESH_5M -> stringResource(R.string.bg_refresh_5m)
    else -> stringResource(R.string.bg_refresh_push_only)
}

internal fun nextRefreshMode(mode: String): String = when (mode) {
    SettingsViewModel.REFRESH_PUSH_ONLY -> SettingsViewModel.REFRESH_15S
    SettingsViewModel.REFRESH_15S -> SettingsViewModel.REFRESH_30S
    SettingsViewModel.REFRESH_30S -> SettingsViewModel.REFRESH_1M
    SettingsViewModel.REFRESH_1M -> SettingsViewModel.REFRESH_5M
    else -> SettingsViewModel.REFRESH_PUSH_ONLY
}
