package rj.qmce.lite.ui

import java.util.Locale

object MyUiCopy {
    private fun language(): String {
        val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
        return if (lang == "zh" || lang == "ja") lang else "en"
    }

    // Profile card & edit
    fun profileTitle(): String = when (language()) {
        "zh" -> "个人资料"
        "ja" -> "プロフィール"
        else -> "Profile"
    }

    fun accountId(uin: String): String = when (language()) {
        "zh" -> "QQ：$uin"
        "ja" -> "QQ：$uin"
        else -> "QQ: $uin"
    }

    fun noSignature(): String = when (language()) {
        "zh" -> "点击添加个性签名"
        "ja" -> "ステータスメッセージを追加"
        else -> "Add signature"
    }

    fun editAvatar(): String = when (language()) {
        "zh" -> "更换头像"
        "ja" -> "アバター変更"
        else -> "Change Avatar"
    }

    fun editNickname(): String = when (language()) {
        "zh" -> "昵称"
        "ja" -> "ニックネーム"
        else -> "Nickname"
    }

    fun editSignature(): String = when (language()) {
        "zh" -> "个性签名"
        "ja" -> "ステータスメッセージ"
        else -> "Signature"
    }

    fun enterNicknameHint(): String = when (language()) {
        "zh" -> "输入新昵称"
        "ja" -> "新しいニックネーム"
        else -> "Enter new nickname"
    }

    fun enterSignatureHint(): String = when (language()) {
        "zh" -> "输入个性签名"
        "ja" -> "ステータスメッセージを入力"
        else -> "Enter signature"
    }

    fun selectFromGallery(): String = when (language()) {
        "zh" -> "从相册选择图片"
        "ja" -> "ギャラリーから選択"
        else -> "Select from gallery"
    }

    fun save(): String = when (language()) {
        "zh" -> "保存"
        "ja" -> "保存"
        else -> "Save"
    }

    fun cancel(): String = when (language()) {
        "zh" -> "取消"
        "ja" -> "キャンセル"
        else -> "Cancel"
    }

    // Account Management
    fun accountManagementTitle(): String = when (language()) {
        "zh" -> "账号管理"
        "ja" -> "アカウント管理"
        else -> "Account Management"
    }

    fun accountManagementSubtitle(count: Int): String = when (language()) {
        "zh" -> "已保存 $count 个账号"
        "ja" -> "保存済み $count 件"
        else -> "$count saved accounts"
    }

    fun currentBadge(): String = when (language()) {
        "zh" -> "当前"
        "ja" -> "現在"
        else -> "Current"
    }

    fun switchAccount(): String = when (language()) {
        "zh" -> "切换"
        "ja" -> "切替"
        else -> "Switch"
    }

    fun addAccount(): String = when (language()) {
        "zh" -> "添加账号"
        "ja" -> "アカウント追加"
        else -> "Add Account"
    }

    fun addAccountSubtitle(): String = when (language()) {
        "zh" -> "扫码登录其他账号"
        "ja" -> "QRコードで追加ログイン"
        else -> "Scan QR code to add account"
    }

    fun removeAccount(): String = when (language()) {
        "zh" -> "移除"
        "ja" -> "削除"
        else -> "Remove"
    }

    // Settings
    fun settingsTitle(): String = when (language()) {
        "zh" -> "设置"
        "ja" -> "設定"
        else -> "Settings"
    }

    fun settingsSubtitle(): String = when (language()) {
        "zh" -> "显示、交互、同步与存储管理"
        "ja" -> "表示、操作、同期、ストレージ管理"
        else -> "Display, interaction, sync and storage"
    }

    // Bottom icon buttons
    fun refreshProfile(): String = when (language()) {
        "zh" -> "刷新资料"
        "ja" -> "プロフィール更新"
        else -> "Refresh Profile"
    }

    fun forceExit(): String = when (language()) {
        "zh" -> "强制退出"
        "ja" -> "強制終了"
        else -> "Force Exit"
    }

    fun logout(): String = when (language()) {
        "zh" -> "退出登录"
        "ja" -> "ログアウト"
        else -> "Log Out"
    }

    // Status messages
    fun statusUpdating(): String = when (language()) {
        "zh" -> "正在更新…"
        "ja" -> "更新中…"
        else -> "Updating…"
    }

    fun statusUpdateSuccess(): String = when (language()) {
        "zh" -> "修改成功"
        "ja" -> "変更しました"
        else -> "Updated successfully"
    }

    fun statusUpdateFailed(): String = when (language()) {
        "zh" -> "修改失败"
        "ja" -> "変更に失敗しました"
        else -> "Update failed"
    }

    fun statusSwitching(): String = when (language()) {
        "zh" -> "正在切换账号…"
        "ja" -> "アカウント切替中…"
        else -> "Switching account…"
    }

    fun statusSwitchSuccess(): String = when (language()) {
        "zh" -> "切换成功"
        "ja" -> "切替しました"
        else -> "Switched successfully"
    }

    fun statusSwitchFailed(): String = when (language()) {
        "zh" -> "切换失败，请重试"
        "ja" -> "切替に失敗しました"
        else -> "Switch failed, please retry"
    }

    fun statusLoginFailed(): String = when (language()) {
        "zh" -> "登录失败，请重试"
        "ja" -> "ログインに失敗しました"
        else -> "Login failed, please retry"
    }

    fun statusSessionNotReady(): String = when (language()) {
        "zh" -> "会话未就绪，请重试"
        "ja" -> "セッションが準備できていません"
        else -> "Session not ready, please retry"
    }

    fun statusNickBlank(): String = when (language()) {
        "zh" -> "昵称不能为空"
        "ja" -> "ニックネームを入力してください"
        else -> "Nickname cannot be blank"
    }

    fun statusServiceUnavailable(): String = when (language()) {
        "zh" -> "服务未就绪"
        "ja" -> "サービス未準備"
        else -> "Service unavailable"
    }

    fun statusInvalidAvatarFile(): String = when (language()) {
        "zh" -> "无效的图片文件"
        "ja" -> "無効な画像ファイル"
        else -> "Invalid image file"
    }
}
