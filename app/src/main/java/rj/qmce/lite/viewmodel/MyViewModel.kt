package rj.qmce.lite.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tencent.qphone.base.util.BaseApplication
import com.tencent.qqnt.kernel.api.IProfileService
import com.tencent.qqnt.kernel.nativeinterface.IKernelProfileService
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback
import com.tencent.qqnt.kernel.nativeinterface.UserSimpleInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import rj.qmce.lite.QmceApplication
import rj.qmce.lite.R
import rj.qmce.lite.data.LoginPrefs
import rj.qmce.lite.kernel.KernelBridge
import rj.qmce.lite.ui.MyUiCopy
import java.io.File

class MyViewModel : ViewModel() {
    companion object {
        private const val TAG = "QMCE-My"
    }

    data class Profile(
        val uin: String,
        val nickname: String,
        val signature: String,
        val avatarPath: String,
        val avatarUrls: List<String>,
        val isLoggedIn: Boolean,
        val refreshing: Boolean = false,
    )

    private val _profile = MutableStateFlow(Profile("", "QQ用户", "", "", emptyList(), false))
    val profile: StateFlow<Profile> = _profile.asStateFlow()

    private val _operationStatus = MutableStateFlow("")
    val operationStatus: StateFlow<String> = _operationStatus.asStateFlow()

    private val _savedAccounts = MutableStateFlow<List<LoginPrefs.SavedAccount>>(emptyList())
    val savedAccounts: StateFlow<List<LoginPrefs.SavedAccount>> = _savedAccounts.asStateFlow()

    fun load(uin: String, forceRefresh: Boolean = false) {
        if (uin.isBlank()) return
        if (!forceRefresh && _profile.value.uin == uin && _profile.value.avatarUrls.isNotEmpty()) return
        _profile.value = _profile.value.copy(
            uin = uin,
            nickname = _profile.value.nickname.takeUnless { it == "QQ用户" } ?: uin,
            avatarUrls = avatarUrls(uin),
            isLoggedIn = QmceApplication.ensureRuntime()?.isLogin() == true,
            refreshing = true,
        )
        refreshSavedAccounts(BaseApplication.getContext())
        viewModelScope.launch(Dispatchers.IO) {
            val selfProfileService = KernelBridge.getSelfProfileService()
            val localNickname = selfProfileService?.getCurrentAccountNickName(uin).orEmpty()
            val localAvatarPath = selfProfileService?.getCurrentAccountAvatarPath(uin).orEmpty()
            val profileService = KernelBridge.getKernelService()?.getProfileService()
            val uid = profileService
                ?.getUidByUin("QMCE-My", arrayListOf(uin.toLongOrNull() ?: 0L))
                ?.values
                ?.firstOrNull()
                .orEmpty()
            val info = profileService?.getCoreAndBaseInfo("QMCE-My", arrayListOf(uid))?.get(uid)
            applyProfile(uin, localNickname, localAvatarPath, info)

            if (forceRefresh && profileService != null) {
                runCatching {
                    profileService.getUserSimpleInfo(
                        true,
                        arrayListOf(uid.ifBlank { uin }),
                        object : IOperateCallback {
                            override fun onResult(code: Int, errMsg: String?) {
                                Log.d(TAG, "profile refresh: code=$code, errMsg=$errMsg")
                            }
                        },
                    )
                }.onFailure { error -> Log.w(TAG, "profile refresh request failed", error) }
                Thread.sleep(700)
                val refreshed =
                    profileService.getCoreAndBaseInfo("QMCE-My", arrayListOf(uid))?.get(uid)
                applyProfile(
                    uin = uin,
                    localNickname = selfProfileService?.getCurrentAccountNickName(uin).orEmpty(),
                    localAvatarPath = selfProfileService?.getCurrentAccountAvatarPath(uin)
                        .orEmpty(),
                    info = refreshed ?: info,
                )
            }
        }
    }

    fun refreshSavedAccounts(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = LoginPrefs.getSavedAccounts(context)
            _savedAccounts.value = list
        }
    }

    fun updateNickname(
        uin: String,
        newNick: String,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val trimmed = newNick.trim()
        if (trimmed.isBlank()) {
            _operationStatus.value = MyUiCopy.statusNickBlank(BaseApplication.getContext())
            onComplete(false, "Blank")
            return
        }
        _operationStatus.value = MyUiCopy.statusUpdating(BaseApplication.getContext())
        viewModelScope.launch(Dispatchers.IO) {
            val profileService = KernelBridge.getKernelService()?.getProfileService()
            val nativeProfile = getNativeProfileService(profileService)
            if (nativeProfile == null) {
                _operationStatus.value = MyUiCopy.statusServiceUnavailable(BaseApplication.getContext())
                onComplete(false, "Service unavailable")
                return@launch
            }
            nativeProfile.setNickName(trimmed, object : IOperateCallback {
                override fun onResult(code: Int, errMsg: String?) {
                    Log.d(TAG, "setNickName result: code=$code errMsg=$errMsg")
                    if (code == 0) {
                        val uid = profileService?.getUidByUin("QMCE-My", arrayListOf(uin.toLongOrNull() ?: 0L))
                            ?.values?.firstOrNull().orEmpty()
                        KernelBridge.getSelfProfileService()?.saveSelfNameAndAvatarPath(
                            uid.ifBlank { uin },
                            trimmed,
                            _profile.value.avatarPath,
                        )
                        LoginPrefs.updateAccountProfile(BaseApplication.getContext(), uin, nickname = trimmed)
                        _profile.value = _profile.value.copy(nickname = trimmed)
                        _operationStatus.value = MyUiCopy.statusUpdateSuccess(BaseApplication.getContext())
                        refreshSavedAccounts(BaseApplication.getContext())
                        onComplete(true, null)
                    } else {
                        _operationStatus.value = "${MyUiCopy.statusUpdateFailed(BaseApplication.getContext())} ($code)"
                        onComplete(false, errMsg ?: "code=$code")
                    }
                }
            })
        }
    }

    fun updateSignature(
        uin: String,
        newSig: String,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val trimmed = newSig.trim()
        _operationStatus.value = MyUiCopy.statusUpdating(BaseApplication.getContext())
        viewModelScope.launch(Dispatchers.IO) {
            val profileService = KernelBridge.getKernelService()?.getProfileService()
            val nativeProfile = getNativeProfileService(profileService)
            if (nativeProfile == null) {
                _operationStatus.value = MyUiCopy.statusServiceUnavailable(BaseApplication.getContext())
                onComplete(false, "Service unavailable")
                return@launch
            }
            nativeProfile.setLongNick(trimmed, object : IOperateCallback {
                override fun onResult(code: Int, errMsg: String?) {
                    Log.d(TAG, "setLongNick result: code=$code errMsg=$errMsg")
                    if (code == 0) {
                        _profile.value = _profile.value.copy(signature = trimmed)
                        _operationStatus.value = MyUiCopy.statusUpdateSuccess(BaseApplication.getContext())
                        onComplete(true, null)
                    } else {
                        _operationStatus.value = "${MyUiCopy.statusUpdateFailed(BaseApplication.getContext())} ($code)"
                        onComplete(false, errMsg ?: "code=$code")
                    }
                }
            })
        }
    }

    fun updateAvatar(
        uin: String,
        localPath: String,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val file = File(localPath)
        if (!file.exists() || file.length() <= 0L) {
            _operationStatus.value = MyUiCopy.statusInvalidAvatarFile(BaseApplication.getContext())
            onComplete(false, "Invalid file")
            return
        }
        _operationStatus.value = MyUiCopy.statusUpdating(BaseApplication.getContext())
        viewModelScope.launch(Dispatchers.IO) {
            val profileService = KernelBridge.getKernelService()?.getProfileService()
            val nativeProfile = getNativeProfileService(profileService)
            if (nativeProfile == null) {
                _operationStatus.value = MyUiCopy.statusServiceUnavailable(BaseApplication.getContext())
                onComplete(false, "Service unavailable")
                return@launch
            }
            nativeProfile.setHeader(localPath, object : IOperateCallback {
                override fun onResult(code: Int, errMsg: String?) {
                    Log.d(TAG, "setHeader result: code=$code errMsg=$errMsg")
                    if (code == 0) {
                        val uid = profileService?.getUidByUin("QMCE-My", arrayListOf(uin.toLongOrNull() ?: 0L))
                            ?.values?.firstOrNull().orEmpty()
                        KernelBridge.getSelfProfileService()?.saveSelfNameAndAvatarPath(
                            uid.ifBlank { uin },
                            _profile.value.nickname,
                            localPath,
                        )
                        LoginPrefs.updateAccountProfile(BaseApplication.getContext(), uin, avatarPath = localPath)
                        _profile.value = _profile.value.copy(avatarPath = localPath)
                        _operationStatus.value = MyUiCopy.statusUpdateSuccess(BaseApplication.getContext())
                        refreshSavedAccounts(BaseApplication.getContext())
                        onComplete(true, null)
                    } else {
                        _operationStatus.value = "${MyUiCopy.statusUpdateFailed(BaseApplication.getContext())} ($code)"
                        onComplete(false, errMsg ?: "code=$code")
                    }
                }
            })
        }
    }

    private fun getNativeProfileService(profileService: IProfileService?): IKernelProfileService? {
        if (profileService == null) return null
        return runCatching {
            (profileService.javaClass.getMethod("getService").invoke(profileService) as? IKernelProfileService)
        }.getOrNull() ?: (profileService as? com.tencent.qqnt.kernel.api.impl.ProfileService)?.service
    }

    fun removeSavedAccount(context: Context, targetUin: String) {
        viewModelScope.launch(Dispatchers.IO) {
            LoginPrefs.removeAccount(context, targetUin)
            refreshSavedAccounts(context)
        }
    }

    fun syncMessages(chatListVm: ChatListViewModel) {
        _operationStatus.value = BaseApplication.getContext().getString(R.string.data_sync_messages)
        chatListVm.refreshContacts()
        _operationStatus.value = BaseApplication.getContext().getString(R.string.data_sync_messages_summary)
    }

    fun clearOperationStatus() {
        _operationStatus.value = ""
    }

    private fun applyProfile(
        uin: String,
        localNickname: String,
        localAvatarPath: String,
        info: UserSimpleInfo?,
    ) {
        val profileNickname = info?.coreInfo?.nick.orEmpty()
        val signature = info?.baseInfo?.longNick.orEmpty()
        val effectiveNick = localNickname.ifBlank { profileNickname }.ifBlank { uin }
        val effectiveAvatar = localAvatarPath.removePrefix("file://").takeIf { File(it).isFile }.orEmpty()
        _profile.value = Profile(
            uin = uin,
            nickname = effectiveNick,
            signature = signature,
            avatarPath = effectiveAvatar,
            avatarUrls = avatarUrls(uin),
            isLoggedIn = QmceApplication.ensureRuntime()?.isLogin() == true,
            refreshing = false,
        )
        LoginPrefs.updateAccountProfile(
            BaseApplication.getContext(),
            uin,
            nickname = effectiveNick,
            avatarPath = effectiveAvatar,
        )
        refreshSavedAccounts(BaseApplication.getContext())
    }

    private fun avatarUrls(uin: String): List<String> = listOf(
        "https://q1.qlogo.cn/g?b=qq&nk=$uin&s=100",
        "https://q2.qlogo.cn/headimg_dl?dst_uin=$uin&spec=100",
        "https://qlogo2.store.qq.com/qzone/$uin/$uin/100",
    )
}
