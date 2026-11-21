package rj.qmce.lite.ui.screens

import androidx.compose.runtime.Composable
import rj.qmce.lite.ui.wear.QmceConfirmScreen

@Composable
fun ForceExitConfirmationScreen(
    onConfirm: () -> Unit,
    onBack: () -> Unit,
) {
    QmceConfirmScreen(
        title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.force_exit_title),
        detail = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.force_exit_detail),
        confirmLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.force_exit_confirm),
        destructive = true,
        onConfirm = onConfirm,
        onBack = onBack,
    )
}
