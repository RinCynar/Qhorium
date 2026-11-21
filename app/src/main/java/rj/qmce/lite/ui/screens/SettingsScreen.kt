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
                    text = "设置",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "settings-appearance") {
                SettingsHubEntry(
                    title = "外观与显示",
                    subtitle = "时间、缩放、分页与安全区",
                    icon = Icons.Default.Settings,
                    reportName = "外观与显示",
                    onClick = onOpenAppearance,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "settings-notifications") {
                SettingsHubEntry(
                    title = "消息通知",
                    subtitle = "私聊、群聊与系统通知",
                    icon = Icons.Default.Notifications,
                    reportName = "消息通知",
                    onClick = onOpenNotifications,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "settings-data") {
                SettingsHubEntry(
                    title = "存储与数据",
                    subtitle = "空间占用统计与缓存清理",
                    icon = Icons.Default.DeleteSweep,
                    reportName = "存储与数据",
                    onClick = onOpenData,
                    transformationSpec = transformationSpec,
                )
            }
            item(key = "settings-about") {
                SettingsHubEntry(
                    title = "关于应用",
                    subtitle = "版本与架构信息",
                    icon = Icons.Default.Info,
                    reportName = "关于应用",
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
                    text = "外观",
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
                    text = "状态栏",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-time") {
                SettingsSwitch(
                    checked = settings.showTimeText,
                    onCheckedChange = settingsVm::setShowTimeText,
                    label = "顶部时间",
                    secondaryLabel = "在屏幕顶部显示当前时间",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-online") {
                SettingsSwitch(
                    checked = settings.showOnlineStatus,
                    onCheckedChange = settingsVm::setShowOnlineStatus,
                    enabled = settings.showTimeText,
                    label = "顶部在线状态",
                    secondaryLabel = if (settings.showTimeText) {
                        "与时间一起显示在线状态"
                    } else {
                        "需先开启顶部时间"
                    },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sec-scale") {
                SettingsSubHeader(
                    text = "缩放",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-auto-scale") {
                SettingsSwitch(
                    checked = settings.autoScale,
                    onCheckedChange = settingsVm::setAutoScale,
                    label = "自动缩放",
                    secondaryLabel = "按屏幕宽度自动填充界面密度",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-manual-scale") {
                AppearanceSliderBlock(
                    title = "手动缩放",
                    valueLabel = String.format(java.util.Locale.US, "%.2fx", settings.manualScale),
                    hint = if (settings.autoScale) {
                        "关闭自动缩放后可手动调整"
                    } else {
                        "调整界面缩放倍率（最大 2.2×）"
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
                    title = "字体大小",
                    valueLabel = String.format(java.util.Locale.US, "%.2fx", settings.fontScale),
                    hint = "独立于界面缩放调整文字大小",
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
                    text = "安全区",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-edge-safe") {
                SettingsSwitch(
                    checked = settings.edgeSafeAreaEnabled,
                    onCheckedChange = settingsVm::setEdgeSafeAreaEnabled,
                    label = "边缘安全区",
                    secondaryLabel = "圆屏边缘留白，防止内容贴边裁切",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-edge-scale") {
                AppearanceSliderBlock(
                    title = "安全区强度",
                    valueLabel = String.format(
                        java.util.Locale.US,
                        "官方 ×%.2f",
                        settings.edgeSafeAreaScale,
                    ),
                    hint = "相对 Wear 官方边距比例调节",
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
                    text = "界面与导航",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "appearance-page-indicator") {
                SettingsSwitch(
                    checked = settings.showPageIndicator,
                    onCheckedChange = settingsVm::setShowPageIndicator,
                    label = "分页指示器",
                    secondaryLabel = "显示四屏主页导航点",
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
                    text = "操作",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "sec-nav") {
                SettingsSubHeader(
                    text = "导航",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "interaction-page-indicator") {
                SettingsSwitch(
                    checked = settings.showPageIndicator,
                    onCheckedChange = settingsVm::setShowPageIndicator,
                    label = "分页指示器",
                    secondaryLabel = "显示会话、联系人、空间和我的位置",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
            item(key = "interaction-fullscreen-dialogs") {
                SettingsSwitch(
                    checked = settings.fullscreenDialogs,
                    onCheckedChange = settingsVm::setFullscreenDialogs,
                    label = "全屏任务页面",
                    secondaryLabel = "确认和输入任务使用完整圆屏舞台",
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                )
            }
        }
    }
}
