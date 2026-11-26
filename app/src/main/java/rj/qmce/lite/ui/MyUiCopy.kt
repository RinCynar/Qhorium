package rj.qmce.lite.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import rj.qmce.lite.R

object MyUiCopy {
    @Composable fun profileTitle() = stringResource(R.string.my_profile_title)
    @Composable fun accountId(uin: String) = stringResource(R.string.my_account_id, uin)
    @Composable fun noSignature() = stringResource(R.string.my_signature_empty)
    @Composable fun editAvatar() = stringResource(R.string.my_edit_avatar)
    @Composable fun editNickname() = stringResource(R.string.my_edit_nickname)
    @Composable fun editSignature() = stringResource(R.string.my_edit_signature)
    @Composable fun enterNicknameHint() = stringResource(R.string.my_nickname_hint)
    @Composable fun enterSignatureHint() = stringResource(R.string.my_signature_hint)
    @Composable fun selectFromGallery() = stringResource(R.string.my_select_gallery)
    @Composable fun save() = stringResource(R.string.common_save)
    @Composable fun cancel() = stringResource(R.string.common_cancel)
    @Composable fun accountManagementTitle() = stringResource(R.string.my_account_management)
    @Composable fun accountManagementSubtitle(count: Int) = stringResource(R.string.my_saved_accounts, count)
    @Composable fun currentBadge() = stringResource(R.string.my_current)
    @Composable fun switchAccount() = stringResource(R.string.my_switch_account)
    @Composable fun addAccount() = stringResource(R.string.my_add_account)
    @Composable fun addAccountSubtitle() = stringResource(R.string.my_add_account_summary)
    @Composable fun removeAccount() = stringResource(R.string.common_delete)
    @Composable fun settingsTitle() = stringResource(R.string.settings_title)
    @Composable fun settingsSubtitle() = stringResource(R.string.my_settings_summary)
    @Composable fun refreshProfile() = stringResource(R.string.my_refresh_profile)
    @Composable fun forceExit() = stringResource(R.string.my_force_exit)
    @Composable fun logout() = stringResource(R.string.my_logout)

    fun statusUpdating(context: Context) = context.getString(R.string.my_status_updating)
    fun statusUpdateSuccess(context: Context) = context.getString(R.string.my_status_updated)
    fun statusUpdateFailed(context: Context) = context.getString(R.string.my_status_update_failed)
    fun statusNickBlank(context: Context) = context.getString(R.string.my_status_nickname_required)
    fun statusServiceUnavailable(context: Context) = context.getString(R.string.my_status_service_unavailable)
    fun statusInvalidAvatarFile(context: Context) = context.getString(R.string.my_status_avatar_invalid)

    @Composable fun statusUpdateSuccess() = stringResource(R.string.my_status_updated)
    @Composable fun statusUpdateFailed() = stringResource(R.string.my_status_update_failed)
    @Composable fun statusSwitchSuccess() = stringResource(R.string.my_status_switch_success)
    @Composable fun statusSwitchFailed() = stringResource(R.string.my_status_switch_failed)
    @Composable fun statusSessionNotReady() = stringResource(R.string.login_session_not_ready)
    @Composable fun statusLoginFailed() = stringResource(R.string.my_status_login_failed)
}
