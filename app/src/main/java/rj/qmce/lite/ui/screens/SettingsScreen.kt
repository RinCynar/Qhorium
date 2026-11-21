package rj.qmce.lite.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.Slider
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.data.reporting.OfficialReportTargetBox
import rj.qmce.lite.ui.wear.QmceConfirmScreen
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import rj.qmce.lite.ui.wear.SettingsListHeader
import rj.qmce.lite.ui.wear.SettingsNavButton
import rj.qmce.lite.ui.wear.SettingsSubHeader
import rj.qmce.lite.ui.wear.SettingsSwitch
import rj.qmce.lite.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    onOpenAppearance: () -> Unit,
    onOpenInteraction: () -> Unit = onOpenAppearance,
    onOpenNotifications: () -> Unit,
    onOpenBackground: () -> Unit = onOpenAppearance,
    onOpenData: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "settings-header") {
                SettingsListHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_title),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "settings-appearance") {
                SettingsHubEntry(
                    title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_appearance),
                    subtitle = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_appearance_summary),
                    icon = Icons.Default.Settings,
                    reportName = "appearance",
                    onClick = onOpenAppearance,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "settings-notifications") {
                SettingsHubEntry(
                    title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_notifications),
                    subtitle = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_notifications_summary),
                    icon = Icons.Default.Notifications,
                    reportName = "notifications",
                    onClick = onOpenNotifications,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "settings-data") {
                SettingsHubEntry(
                    title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_data),
                    subtitle = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_data_summary),
                    icon = Icons.Default.DeleteSweep,
                    reportName = "data",
                    onClick = onOpenData,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "settings-about") {
                SettingsHubEntry(
                    title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_about),
                    subtitle = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_about_summary),
                    icon = Icons.Default.Info,
                    reportName = "about",
                    onClick = onOpenAbout,
                    transformationSpec = transformationSpec,
                )
            }
        }
    }
}

@Composable
private fun androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope.SettingsHubEntry(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    reportName: String,
    onClick: () -> Unit,
    transformationSpec: androidx.wear.compose.material3.lazy.TransformationSpec,
) {
    val params = mapOf("function_name" to reportName)
    OfficialReportTargetBox(
        key = "settings:$reportName",
        modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, transformationSpec),
        elementId = OfficialReportBridge.ElementIds.FEATURE_ENTRY,
        params = params,
        reportImpression = true,
    ) { reportTarget ->
        SettingsNavButton(
            icon = icon,
            title = title,
            subtitle = subtitle,
            onClick = {
                OfficialReportBridge.reportElementClick(
                    target = reportTarget,
                    elementId = OfficialReportBridge.ElementIds.FEATURE_ENTRY,
                    params = params,
                )
                onClick()
            },
            transformation = SurfaceTransformation(transformationSpec),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun AppearanceSettingsScreen(
    settingsVm: SettingsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val settings by settingsVm.settings.collectAsState()
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.activity.ComponentActivity
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "appearance-header") {
                SettingsListHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_appearance),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-language-system") {
                RadioButton(
                    selected = settings.appLanguage == SettingsViewModel.LANGUAGE_SYSTEM,
                    onSelect = { settingsVm.setAppLanguage(SettingsViewModel.LANGUAGE_SYSTEM); activity?.recreate() },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec),
                    label = { Text(androidx.compose.ui.platform.LocalContext.current.getString(rj.qmce.lite.R.string.language_system)) },
                )
            }
            item(key = "appearance-language-zh") {
                RadioButton(
                    selected = settings.appLanguage == "zh-CN",
                    onSelect = { settingsVm.setAppLanguage("zh-CN"); activity?.recreate() },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec),
                    label = { Text(androidx.compose.ui.platform.LocalContext.current.getString(rj.qmce.lite.R.string.language_chinese)) },
                )
            }
            item(key = "appearance-language-en") {
                RadioButton(
                    selected = settings.appLanguage == "en",
                    onSelect = { settingsVm.setAppLanguage("en"); activity?.recreate() },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec),
                    label = { Text(androidx.compose.ui.platform.LocalContext.current.getString(rj.qmce.lite.R.string.language_english)) },
                )
            }
            item(key = "appearance-language-ja") {
                RadioButton(
                    selected = settings.appLanguage == "ja",
                    onSelect = { settingsVm.setAppLanguage("ja"); activity?.recreate() },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec),
                    label = { Text(androidx.compose.ui.platform.LocalContext.current.getString(rj.qmce.lite.R.string.language_japanese)) },
                )
            }
            item(key = "appearance-theme") {
                RadioButton(
                    selected = settings.darkTheme,
                    onSelect = { settingsVm.setDarkTheme(true) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    label = {
                        Text(
                            androidx.compose.ui.platform.LocalContext.current.getString(
                                rj.qmce.lite.R.string.settings_theme_dark,
                            ),
                        )
                    },
                )
            }
            item(key = "appearance-theme-light") {
                RadioButton(
                    selected = !settings.darkTheme,
                    onSelect = { settingsVm.setDarkTheme(false) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    label = {
                        Text(
                            androidx.compose.ui.platform.LocalContext.current.getString(
                                rj.qmce.lite.R.string.settings_theme_light,
                            ),
                        )
                    },
                )
            }
            item(key = "sec-status") {
                SettingsSubHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_status_bar),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-time") {
                SettingsSwitch(
                    checked = settings.showTimeText,
                    onCheckedChange = settingsVm::setShowTimeText,
                    label = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_top_time),
                    secondaryLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_top_time_summary),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-online") {
                SettingsSwitch(
                    checked = settings.showOnlineStatus,
                    onCheckedChange = settingsVm::setShowOnlineStatus,
                    enabled = settings.showTimeText,
                    label = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_top_online),
                    secondaryLabel = if (settings.showTimeText) {
                        androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_online_with_time)
                    } else {
                        androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_enable_time_first)
                    },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sec-scale") {
                SettingsSubHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_scaling),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-auto-scale") {
                SettingsSwitch(
                    checked = settings.autoScale,
                    onCheckedChange = settingsVm::setAutoScale,
                    label = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_auto_scale),
                    secondaryLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_auto_scale_summary),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-manual-scale") {
                AppearanceSliderBlock(
                    title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_manual_scale),
                    valueLabel = String.format(java.util.Locale.US, "%.2fx", settings.manualScale),
                    hint = if (settings.autoScale) {
                        androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_manual_scale_disabled)
                    } else {
                        androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_manual_scale_summary)
                    },
                    value = settings.manualScale,
                    onValueChange = settingsVm::setManualScale,
                    enabled = !settings.autoScale,
                    steps = 24,
                    valueRange = 0.75f..2.20f,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "appearance-font-scale") {
                AppearanceSliderBlock(
                    title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_font_size),
                    valueLabel = String.format(java.util.Locale.US, "%.2fx", settings.fontScale),
                    hint = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_font_size_summary),
                    value = settings.fontScale,
                    onValueChange = settingsVm::setFontScale,
                    enabled = true,
                    steps = 10,
                    valueRange = 0.85f..1.40f,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "sec-safe") {
                SettingsSubHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_safe_area),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-edge-safe") {
                SettingsSwitch(
                    checked = settings.edgeSafeAreaEnabled,
                    onCheckedChange = settingsVm::setEdgeSafeAreaEnabled,
                    label = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_edge_safe_area),
                    secondaryLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_edge_safe_area_summary),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-edge-scale") {
                AppearanceSliderBlock(
                    title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_safe_area_scale),
                    valueLabel = String.format(
                        java.util.Locale.US,
                        androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_official_scale_format),
                        settings.edgeSafeAreaScale,
                    ),
                    hint = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_safe_area_scale_summary),
                    value = settings.edgeSafeAreaScale,
                    onValueChange = settingsVm::setEdgeSafeAreaScale,
                    enabled = settings.edgeSafeAreaEnabled,
                    steps = 24,
                    valueRange = 0.25f..1.5f,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "sec-nav") {
                SettingsSubHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_interface_navigation),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-page-indicator") {
                SettingsSwitch(
                    checked = settings.showPageIndicator,
                    onCheckedChange = settingsVm::setShowPageIndicator,
                    label = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_page_indicator),
                    secondaryLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_page_indicator_summary),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
        }
    }
}

@Composable
private fun androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope.AppearanceSliderBlock(
    title: String,
    valueLabel: String,
    hint: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    enabled: Boolean,
    steps: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    transformationSpec: androidx.wear.compose.material3.lazy.TransformationSpec,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, transformationSpec)
            .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(8.dp))
            Text(
                valueLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            hint,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            steps = steps,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun InteractionSettingsScreen(
    settingsVm: SettingsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val settings by settingsVm.settings.collectAsState()
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "interaction-header") {
                SettingsListHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_interaction),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sec-nav") {
                SettingsSubHeader(
                    text = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_navigation),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "interaction-page-indicator") {
                SettingsSwitch(
                    checked = settings.showPageIndicator,
                    onCheckedChange = settingsVm::setShowPageIndicator,
                    label = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_page_indicator),
                    secondaryLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_navigation_summary),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "interaction-fullscreen-dialogs") {
                SettingsSwitch(
                    checked = settings.fullscreenDialogs,
                    onCheckedChange = settingsVm::setFullscreenDialogs,
                    label = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_fullscreen_tasks),
                    secondaryLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.settings_fullscreen_tasks_summary),
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
        }
    }
}
