package rj.qmce.lite.ui.screens

import androidx.compose.runtime.Composable
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.data.reporting.OfficialReportTargetBox
import rj.qmce.lite.ui.wear.QmceConfirmScreen

@Composable
fun SettingsClearChatCacheScreen(onConfirm: () -> Unit, onBack: () -> Unit) {
    OfficialReportTargetBox(
        key = "settings-clear-cache:confirm",
        elementId = OfficialReportBridge.ElementIds.EMPTY,
    ) { reportTarget ->
        QmceConfirmScreen(
            title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.clear_chat_cache_title),
            detail = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.clear_chat_cache_detail),
            confirmLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.clear_chat_cache_confirm),
            destructive = true,
            onConfirm = {
                OfficialReportBridge.reportElementClick(
                    target = reportTarget,
                    elementId = OfficialReportBridge.ElementIds.EMPTY,
                )
                onConfirm()
            },
            onBack = onBack,
        )
    }
}
