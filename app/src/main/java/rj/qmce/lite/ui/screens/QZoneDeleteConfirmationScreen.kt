package rj.qmce.lite.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import rj.qmce.lite.R
import androidx.wear.compose.material3.ButtonDefaults
import rj.qmce.lite.ui.wear.QmceConfirmScreen
import rj.qmce.lite.viewmodel.QZoneViewModel

@Composable
fun QZoneDeleteConfirmationScreen(
    deleteState: QZoneViewModel.DeleteState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onDeleted: () -> Unit,
) {
    val processing = deleteState is QZoneViewModel.DeleteState.Submitting ||
        deleteState is QZoneViewModel.DeleteState.Refreshing
    val confirmed = deleteState is QZoneViewModel.DeleteState.Confirmed
    val buttonLabel = when (deleteState) {
        QZoneViewModel.DeleteState.Idle,
        QZoneViewModel.DeleteState.Submitting,
        QZoneViewModel.DeleteState.Refreshing -> stringResource(R.string.qzone_delete_post)
        QZoneViewModel.DeleteState.Confirmed -> stringResource(R.string.qzone_done)
        QZoneViewModel.DeleteState.Unconfirmed -> stringResource(R.string.qzone_close)
        is QZoneViewModel.DeleteState.Failed -> stringResource(R.string.qzone_retry)
    }
    val onEdgeButtonClick = when (deleteState) {
        QZoneViewModel.DeleteState.Confirmed -> onDeleted
        QZoneViewModel.DeleteState.Unconfirmed -> onDismiss
        else -> onConfirm
    }
    val status = when (deleteState) {
        QZoneViewModel.DeleteState.Idle -> stringResource(R.string.qzone_delete_warning)
        QZoneViewModel.DeleteState.Submitting -> stringResource(R.string.qzone_delete_submitting)
        QZoneViewModel.DeleteState.Refreshing -> stringResource(R.string.qzone_delete_refreshing)
        QZoneViewModel.DeleteState.Confirmed -> stringResource(R.string.qzone_delete_confirmed)
        QZoneViewModel.DeleteState.Unconfirmed -> stringResource(R.string.qzone_delete_unconfirmed)
        is QZoneViewModel.DeleteState.Failed -> stringResource(R.string.qzone_delete_failed, deleteState.message)
    }
    QmceConfirmScreen(
        title = stringResource(R.string.qzone_delete_title),
        detail = status,
        confirmLabel = buttonLabel,
        destructive = true,
        confirmColors = if (confirmed) ButtonDefaults.filledTonalButtonColors() else null,
        confirmEnabled = !processing,
        backEnabled = !processing,
        onConfirm = onEdgeButtonClick,
        onBack = { if (confirmed) onDeleted() else onDismiss() },
    )
}
