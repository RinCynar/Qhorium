package rj.qmce.lite.ui.screens

import androidx.compose.runtime.Composable
import rj.qmce.lite.ui.wear.QmceConfirmScreen

@Composable
fun LogoutConfirmationScreen(onConfirm: () -> Unit, onBack: () -> Unit) {
    QmceConfirmScreen(
        title = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.logout_title),
        detail = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.logout_detail),
        confirmLabel = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.logout_confirm),
        destructive = true,
        onConfirm = onConfirm,
        onBack = onBack,
    )
}
