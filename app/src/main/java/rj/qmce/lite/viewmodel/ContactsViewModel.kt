package rj.qmce.lite.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tencent.qqnt.kernel.api.IBuddyService
import com.tencent.qqnt.kernel.api.IGroupService
import com.tencent.qqnt.kernel.nativeinterface.BuddyCategory
import com.tencent.qqnt.kernel.nativeinterface.BuddyListCategory
import com.tencent.qqnt.kernel.nativeinterface.BuddyListReqType
import com.tencent.qqnt.kernel.nativeinterface.BuddyReqInfo
import com.tencent.qqnt.kernel.nativeinterface.BuddySetting
import com.tencent.qqnt.kernel.nativeinterface.BuddyVerify
import com.tencent.qqnt.kernel.nativeinterface.BulletinFeedsDownloadInfo
import com.tencent.qqnt.kernel.nativeinterface.DataSource
import com.tencent.qqnt.kernel.nativeinterface.DelBuddyResult
import com.tencent.qqnt.kernel.nativeinterface.DoubtBuddyReqListRsp
import com.tencent.qqnt.kernel.nativeinterface.FirstGroupBulletinInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupAllInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupArkInviteStateInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupBulletin
import com.tencent.qqnt.kernel.nativeinterface.GroupBulletinListResult
import com.tencent.qqnt.kernel.nativeinterface.GroupDetailInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupExtInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupExtListUpdateType
import com.tencent.qqnt.kernel.nativeinterface.GroupListUpdateType
import com.tencent.qqnt.kernel.nativeinterface.GroupMemberInfoListId
import com.tencent.qqnt.kernel.nativeinterface.GroupMemberLevelInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupMemberListChangeInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupMsgMaskInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyMsg
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyTemplateItem
import com.tencent.qqnt.kernel.nativeinterface.GroupSimpleInfo
import com.tencent.qqnt.kernel.nativeinterface.GroupStatisticInfo
import com.tencent.qqnt.kernel.nativeinterface.IBuddyListCallback
import com.tencent.qqnt.kernel.nativeinterface.IKernelBuddyListener
import com.tencent.qqnt.kernel.nativeinterface.IKernelGroupListener
import com.tencent.qqnt.kernel.nativeinterface.IKernelProfileService
import com.tencent.qqnt.kernel.nativeinterface.JoinGroupNotifyMsg
import com.tencent.qqnt.kernel.nativeinterface.MemberInfo
import com.tencent.qqnt.kernel.nativeinterface.RemindGroupBulletinMsg
import com.tencent.qqnt.kernel.nativeinterface.StatusInfo
import com.tencent.qqnt.watch.contact.api.IContactRuntimeService
import com.tencent.qphone.base.util.BaseApplication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Collator
import java.util.Locale
import mqq.app.AppRuntime
import rj.qmce.lite.QmceApplication
import rj.qmce.lite.R
import rj.qmce.lite.data.cache.SwrSnapshotManager
import rj.qmce.lite.kernel.KernelBridge
import rj.qmce.lite.kernel.SdkCompat
import java.util.concurrent.atomic.AtomicInteger

class ContactsViewModel : ViewModel() {

    companion object {
        private const val TAG = "QMCE-Contacts"
        private const val GROUP_LIST_TIMEOUT_MS = 12_000L
    }

    data class UiBuddy(
        val uid: String,
        val uin: Long,
        val nick: String,
        val remark: String,
        val avatarPath: String,
        val avatarUrls: List<String>,
        val categoryId: Int,
        val categoryName: String,
        val isOnline: Boolean = false,
    ) {
        /** C2C: remark > nick > uid > uin */
        fun displayName(): String =
            remark.takeIf { it.isNotBlank() }
                ?: nick.takeIf { it.isNotBlank() }
                ?: uid.takeIf { it.isNotBlank() }
                ?: uin.takeIf { it > 0L }?.toString()
                ?: "QQ用户"
    }

    data class UiCategory(
        val id: Int,
        val name: String,
        val sortId: Int,
        val onlineCount: Int,
        val buddies: List<UiBuddy>,
    )

    data class UiGroup(
        val groupCode: Long,
        val groupName: String,
        val memberCount: Int,
        val avatarUrl: String,
    )

    private val _scrollToTargetEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val scrollToTargetEvent: SharedFlow<String> = _scrollToTargetEvent.asSharedFlow()

    fun requestScrollToTarget(targetKey: String) {
        _scrollToTargetEvent.tryEmit(targetKey)
    }

    private val _categories = MutableStateFlow<List<UiCategory>>(emptyList())
    val categories: StateFlow<List<UiCategory>> = _categories

    private val _groups = MutableStateFlow<List<UiGroup>>(emptyList())
    val groups: StateFlow<List<UiGroup>> = _groups

    private val _groupsLoading = MutableStateFlow(false)
    val groupsLoading: StateFlow<Boolean> = _groupsLoading

    private val _groupsError = MutableStateFlow<String?>(null)
    val groupsError: StateFlow<String?> = _groupsError

    private val _statusText = MutableStateFlow("")
    val statusText: StateFlow<String> = _statusText

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    @Volatile
    private var loaded = false
    private val loadGeneration = AtomicInteger()
    private val loadLock = Any()
    private var retryJob: Job? = null
    private var rawCategories: List<UiCategory> = emptyList()
    private var sortMode: String = SettingsViewModel.DEFAULT_CONTACTS_SORT_MODE

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var accountUin: String = ""

    fun attachAccount(context: Context, uin: String) {
        this.appContext = context.applicationContext
        this.accountUin = uin
        if (uin.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                if (_categories.value.isEmpty() && _groups.value.isEmpty()) {
                    val (savedCats, savedGroups) = SwrSnapshotManager.loadContactsSnapshot(context, uin)
                    if (savedCats.isNotEmpty() || savedGroups.isNotEmpty()) {
                        if (_categories.value.isEmpty()) {
                            rawCategories = savedCats
                            _categories.value = applySort(savedCats, sortMode)
                        }
                        if (_groups.value.isEmpty()) {
                            _groups.value = savedGroups
                        }
                        Log.d(TAG, "ContactsViewModel: SWR snapshot loaded instantly (${savedCats.size} cats, ${savedGroups.size} groups)")
                    }
                }
            }
        }
    }

    private fun persistContactsSnapshot() {
        val uin = accountUin
        val ctx = appContext
        val cats = rawCategories
        val grps = _groups.value
        if (uin.isNotBlank() && ctx != null && (cats.isNotEmpty() || grps.isNotEmpty())) {
            viewModelScope.launch(Dispatchers.IO) {
                SwrSnapshotManager.saveContactsSnapshot(ctx, uin, cats, grps)
            }
        }
    }

    private val groupListenerLock = Any()
    private var groupListenerService: IGroupService? = null
    private var groupListenerRegistered = false
    private var pendingGroupList: CompletableDeferred<List<UiGroup>>? = null

    private val groupListener = object : IKernelGroupListener {
        override fun onGroupListUpdate(type: GroupListUpdateType, groups: ArrayList<GroupSimpleInfo>) {
            pendingGroupList?.takeIf { !it.isCompleted }?.complete(mapGroups(groups))
        }

        override fun onGroupBulletinChange(groupCode: Long, bulletin: GroupBulletin) = Unit
        override fun onGroupDetailInfoChange(detail: GroupDetailInfo) = Unit
        override fun onGetGroupBulletinListResult(
            groupCode: Long,
            errorMessage: String,
            result: GroupBulletinListResult,
        ) = Unit

        override fun onGroupAdd(groupCode: Long) = Unit
        override fun onGroupAllInfoChange(info: GroupAllInfo) = Unit
        override fun onGroupArkInviteStateResult(groupCode: Long, info: GroupArkInviteStateInfo) = Unit
        override fun onGroupBulletinRemindNotify(groupCode: Long, info: RemindGroupBulletinMsg) = Unit
        override fun onGroupBulletinRichMediaDownloadComplete(info: BulletinFeedsDownloadInfo) = Unit
        override fun onGroupBulletinRichMediaProgressUpdate(info: BulletinFeedsDownloadInfo) = Unit
        override fun onGroupConfMemberChange(groupCode: Long, memberUids: ArrayList<String>) = Unit
        override fun onGroupExtListUpdate(type: GroupExtListUpdateType, infos: ArrayList<GroupExtInfo>) = Unit
        override fun onGroupFirstBulletinNotify(info: FirstGroupBulletinInfo) = Unit
        override fun onGroupNotifiesUnreadCountUpdated(
            isGroup: Boolean,
            groupCode: Long,
            count: Int,
        ) = Unit

        override fun onGroupNotifiesUpdated(
            isGroup: Boolean,
            notifies: ArrayList<GroupNotifyMsg>,
        ) = Unit

        override fun onGroupEssenceListChange(groupCode: Long) = Unit
        override fun onGroupListInited(inited: Boolean) = Unit
        override fun onGroupMemberLevelInfoChange(
            groupCode: Long,
            info: GroupMemberLevelInfo?,
        ) = Unit

        override fun onGroupNotifiesUnreadCountUpdatedV2(
            isGroup: Boolean,
            groupCode: Long,
            p2: Int,
            p3: Int,
            p4: Int,
            p5: Int,
        ) = Unit

        override fun onGroupNotifiesUpdatedV2(
            isGroup: Boolean,
            groupCode: Long,
            notifies: ArrayList<GroupNotifyMsg>?,
            templates: ArrayList<GroupNotifyTemplateItem>?,
        ) = Unit

        override fun onGroupSingleScreenNotifies(
            isGroup: Boolean,
            groupCode: Long,
            notifies: ArrayList<GroupNotifyMsg>,
        ) = Unit

        override fun onGroupSingleScreenNotifiesV2(
            isGroup: Boolean,
            groupCode: Long,
            p2: Long,
            p3: Boolean,
            p4: Int,
            notifies: ArrayList<GroupNotifyMsg>?,
            templates: ArrayList<GroupNotifyTemplateItem>?,
        ) = Unit

        override fun onGroupStatisticInfoChange(groupCode: Long, info: GroupStatisticInfo) = Unit
        override fun onGroupsMsgMaskResult(infos: ArrayList<GroupMsgMaskInfo>) = Unit
        override fun onJoinGroupNoVerifyFlag(groupCode: Long, first: Boolean, second: Boolean) = Unit
        override fun onJoinGroupNotify(info: JoinGroupNotifyMsg) = Unit
        override fun onMemberInfoChange(
            groupCode: Long,
            source: DataSource,
            members: HashMap<String, MemberInfo>,
        ) = Unit

        override fun onMemberListChange(info: GroupMemberListChangeInfo) = Unit
        override fun onSearchMemberChange(
            first: String,
            second: String,
            ids: ArrayList<GroupMemberInfoListId>,
            members: HashMap<String, MemberInfo>,
        ) = Unit

        override fun onShutUpMemberListChanged(
            groupCode: Long,
            members: ArrayList<MemberInfo>,
        ) = Unit
    }

    private val buddyListenerLock = Any()
    private var buddyListenerService: IBuddyService? = null
    private var buddyListenerRegistered = false
    private var backgroundSyncJob: Job? = null

    private val buddyListener = object : IKernelBuddyListener {
        override fun onBuddyListChangedV2(changed: Boolean) {
            Log.d(TAG, "onBuddyListChangedV2: changed=$changed")
            if (changed) {
                buddyListenerService?.let { svc ->
                    svc.getBuddyListV2("", false, BuddyListReqType.KNOMAL, object : IBuddyListCallback {
                        override fun onResult(code: Int, errMsg: String?, list: ArrayList<BuddyListCategory>?) {
                            if (code == 0 && !list.isNullOrEmpty()) {
                                onBuddyCategories(list, svc, QmceApplication.ensureRuntime(), forceRefresh = false, fromPush = true)
                            }
                        }
                    })
                }
            }
        }

        override fun onBuddyListChange(categories: ArrayList<BuddyCategory>) {
            Log.d(TAG, "onBuddyListChange: categories=${categories.size}")
            buddyListenerService?.let { svc ->
                svc.getBuddyListV2("", false, BuddyListReqType.KNOMAL, object : IBuddyListCallback {
                    override fun onResult(code: Int, errMsg: String?, list: ArrayList<BuddyListCategory>?) {
                        if (code == 0 && !list.isNullOrEmpty()) {
                            onBuddyCategories(list, svc, QmceApplication.ensureRuntime(), forceRefresh = false, fromPush = true)
                        }
                    }
                })
            }
        }

        override fun onNickUpdated(uid: String, nick: String) {
            if (uid.isBlank() || nick.isBlank()) return
            updateBuddyNick(uid, nick)
        }

        override fun onBuddyRemarkUpdated(uid: String, remark: String) {
            if (uid.isBlank()) return
            updateBuddyRemark(uid, remark)
        }

        override fun onAvatarUrlUpdated(uid: String) = Unit
        override fun onAddBuddyNeedVerify(verify: BuddyVerify) = Unit
        override fun onAddMeSettingChanged(type: Int, settings: HashMap<String, String>) = Unit
        override fun onBlockChanged(blockMap: HashMap<String, Boolean>) = Unit
        override fun onBuddyDeleted(uid: String) = Unit
        override fun onBuddyReqChange(info: BuddyReqInfo) = Unit
        override fun onBuddyReqUnreadCntChange(count: Int) = Unit
        override fun onCheckBuddySettingResult(setting: BuddySetting) = Unit
        override fun onDelBatchBuddyInfos(results: ArrayList<DelBuddyResult>) = Unit
        override fun onDoubtBuddyReqChange(info: DoubtBuddyReqListRsp) = Unit
        override fun onDoubtBuddyReqUnreadNumChange(count: Int) = Unit
        override fun onSmartInfos(uid: String, smartInfo: String, type: Int) = Unit
        override fun onSpacePermissionInfos(infos: HashMap<Long, Int>) = Unit
    }

    private fun updateBuddyNick(uid: String, nick: String) {
        val current = rawCategories
        if (current.isEmpty()) return
        var changed = false
        val updated = current.map { cat ->
            val newBuddies = cat.buddies.map { buddy ->
                if (buddy.uid == uid && buddy.nick != nick) {
                    changed = true
                    buddy.copy(nick = nick)
                } else buddy
            }
            if (changed) cat.copy(buddies = newBuddies) else cat
        }
        if (changed) {
            publishCategories(updated)
        }
    }

    private fun updateBuddyRemark(uid: String, remark: String) {
        val current = rawCategories
        if (current.isEmpty()) return
        var changed = false
        val updated = current.map { cat ->
            val newBuddies = cat.buddies.map { buddy ->
                if (buddy.uid == uid && buddy.remark != remark) {
                    changed = true
                    buddy.copy(remark = remark)
                } else buddy
            }
            if (changed) cat.copy(buddies = newBuddies) else cat
        }
        if (changed) {
            publishCategories(updated)
        }
    }

    private fun registerBuddyListener(service: IBuddyService): Boolean = synchronized(buddyListenerLock) {
        if (buddyListenerRegistered && buddyListenerService === service) return@synchronized true
        if (buddyListenerRegistered) {
            unregisterBuddyListenerInternal()
        }
        runCatching {
            SdkCompat.addBuddyListener(service, buddyListener)
            buddyListenerService = service
            buddyListenerRegistered = true
            true
        }.onFailure {
            Log.w(TAG, "buddy listener registration failed", it)
        }.getOrDefault(false)
    }

    private fun unregisterBuddyListener() {
        synchronized(buddyListenerLock) {
            unregisterBuddyListenerInternal()
        }
    }

    private fun unregisterBuddyListenerInternal() {
        if (!buddyListenerRegistered) return
        runCatching {
            buddyListenerService?.let { SdkCompat.removeBuddyListener(it, buddyListener) }
        }
        buddyListenerService = null
        buddyListenerRegistered = false
    }

    fun setSortMode(mode: String) {
        val normalized = mode.ifBlank { SettingsViewModel.DEFAULT_CONTACTS_SORT_MODE }
        if (sortMode == normalized) return
        sortMode = normalized
        _categories.value = applySort(rawCategories, sortMode)
    }

    private fun scheduleRetry(runtime: AppRuntime?, reason: String) {
        if (runtime == null) return
        synchronized(loadLock) {
            if (retryJob?.isActive == true) return
            retryJob = viewModelScope.launch(Dispatchers.IO) {
                delay(2_000)
                synchronized(loadLock) { retryJob = null }
                if (!_loading.value && !loaded) {
                    Log.d(TAG, "retrying buddy list, reason=$reason")
                    loadBuddies(runtime, forceRefresh = false)
                }
            }
        }
    }

    fun markWaitingForKernel() {
        _statusText.value = BaseApplication.getContext().getString(R.string.contacts_waiting_kernel)
        _loading.value = false
    }

    fun markKernelInitFailed() {
        _statusText.value = BaseApplication.getContext().getString(R.string.contacts_kernel_failed)
        _loading.value = false
    }

    fun loadBuddies(runtime: AppRuntime?, forceRefresh: Boolean = false) {
        if (loaded && !forceRefresh && _categories.value.isNotEmpty()) {
            triggerBackgroundSync(runtime)
            return
        }
        if (_loading.value && _categories.value.isEmpty()) return
        if (_categories.value.isEmpty()) {
            _loading.value = true
            _statusText.value = BaseApplication.getContext().getString(R.string.contacts_loading_status)
        }

        if (!KernelBridge.areCoreServicesReady()) {
            if (_categories.value.isEmpty()) {
                _statusText.value = BaseApplication.getContext().getString(R.string.contacts_waiting_kernel)
            }
            viewModelScope.launch(Dispatchers.IO) {
                val ready = KernelBridge.awaitCoreServices(
                    timeoutMillis = 30_000,
                    runtimeOverride = runtime,
                )
                val svc = KernelBridge.getBuddyService()
                if (!ready || svc == null) {
                    if (_categories.value.isEmpty()) {
                        _statusText.value = BaseApplication.getContext().getString(R.string.contacts_waiting_kernel)
                        _loading.value = false
                    }
                    scheduleRetry(runtime, "buddy-service-unavailable")
                    return@launch
                }
                registerBuddyListener(svc)
                requestInitialBuddyList(svc, runtime)
            }
            return
        }

        val buddySvc = KernelBridge.getBuddyService()
        if (buddySvc != null) {
            registerBuddyListener(buddySvc)
            requestInitialBuddyList(buddySvc, runtime)
            return
        }

        if (_categories.value.isEmpty()) {
            _statusText.value = BaseApplication.getContext().getString(R.string.contacts_waiting_kernel)
        }
        viewModelScope.launch(Dispatchers.IO) {
            val deadline = System.currentTimeMillis() + 30_000
            var svc = KernelBridge.getBuddyService()
            while (svc == null && System.currentTimeMillis() < deadline) {
                delay(300)
                KernelBridge.awaitCoreServices(timeoutMillis = 1_000, runtimeOverride = runtime)
                svc = KernelBridge.getBuddyService()
            }
            if (svc != null) {
                registerBuddyListener(svc)
                requestInitialBuddyList(svc, runtime)
            } else {
                if (_categories.value.isEmpty()) {
                    _statusText.value = BaseApplication.getContext().getString(R.string.contacts_waiting_kernel)
                    _loading.value = false
                }
                scheduleRetry(runtime, "buddy-service-unavailable")
            }
        }
    }

    private fun requestInitialBuddyList(
        buddySvc: IBuddyService,
        runtime: AppRuntime?,
    ) {
        // Step 1: Query local cache first (forceRefresh = false) to render instantly (SWR - Stale phase)
        runCatching {
            buddySvc.getBuddyListV2("", false, BuddyListReqType.KNOMAL, object : IBuddyListCallback {
                override fun onResult(
                    code: Int,
                    errMsg: String?,
                    list: java.util.ArrayList<BuddyListCategory>?,
                ) {
                    Log.d(TAG, "getBuddyListV2 (cache): code=$code, count=${list?.size}")
                    if (code == 0 && !list.isNullOrEmpty()) {
                        onBuddyCategories(list, buddySvc, runtime, forceRefresh = false)
                        triggerBackgroundSync(runtime, buddySvc)
                    } else {
                        requestNetworkBuddyList(buddySvc, runtime)
                    }
                }
            })
        }.onFailure { error ->
            Log.e(TAG, "getBuddyListV2 cache query failed", error)
            requestNetworkBuddyList(buddySvc, runtime)
        }
    }

    private fun triggerBackgroundSync(runtime: AppRuntime?, service: IBuddyService? = null) {
        synchronized(loadLock) {
            if (backgroundSyncJob?.isActive == true) return
            backgroundSyncJob = viewModelScope.launch(Dispatchers.IO) {
                delay(800)
                val svc = service ?: KernelBridge.getBuddyService() ?: return@launch
                Log.d(TAG, "SWR: background silent network synchronization starting")
                val buddySyncSuccess = withTimeoutOrNull(15_000L) {
                    val deferred = CompletableDeferred<Boolean>()
                    svc.getBuddyListV2("", true, BuddyListReqType.KNOMAL, object : IBuddyListCallback {
                        override fun onResult(code: Int, errMsg: String?, list: java.util.ArrayList<BuddyListCategory>?) {
                            Log.d(TAG, "SWR: background network buddy sync result code=$code, count=${list?.size}")
                            if (code == 0 && !list.isNullOrEmpty()) {
                                onBuddyCategories(list, svc, runtime, forceRefresh = false, fromPush = true)
                            }
                            deferred.complete(code == 0)
                        }
                    })
                    deferred.await()
                } ?: false

                Log.d(TAG, "SWR: buddy sync finished (ok=$buddySyncSuccess); now syncing groups sequentially")
                loadGroups(forceRefresh = true)
            }
        }
    }

    private fun requestNetworkBuddyList(buddySvc: IBuddyService, runtime: AppRuntime?) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = withTimeoutOrNull(15_000L) {
                val deferred = CompletableDeferred<Boolean>()
                buddySvc.getBuddyListV2("", true, BuddyListReqType.KNOMAL, object : IBuddyListCallback {
                    override fun onResult(code: Int, errMsg: String?, list: java.util.ArrayList<BuddyListCategory>?) {
                        Log.d(TAG, "network getBuddyListV2: code=$code, count=${list?.size}")
                        if (code == 0 && !list.isNullOrEmpty()) {
                            onBuddyCategories(list, buddySvc, runtime, forceRefresh = false)
                            deferred.complete(true)
                        } else {
                            fallbackBuddyList(buddySvc, runtime, "v2-empty-or-error-$code")
                            deferred.complete(false)
                        }
                    }
                })
                deferred.await()
            } ?: false

            if (!success && _categories.value.isEmpty()) {
                _loading.value = false
                _statusText.value = BaseApplication.getContext().getString(R.string.contacts_sync_timeout)
                scheduleRetry(runtime, "network-sync-timeout")
            } else {
                loadGroups(forceRefresh = false)
            }
        }
    }

    private fun onBuddyCategories(
        list: java.util.ArrayList<BuddyListCategory>,
        buddySvc: IBuddyService,
        runtime: AppRuntime?,
        forceRefresh: Boolean = false,
        fromPush: Boolean = false,
    ) {
        loaded = true
        val generation = loadGeneration.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                if (_groups.value.isEmpty() && !_groupsLoading.value) {
                    launch { loadGroups(forceRefresh = false) }
                }
                processCategoriesIncrementally(list, buddySvc, generation)
            }.onFailure { error ->
                if (!fromPush) {
                    loaded = false
                    _loading.value = false
                    _statusText.value = BaseApplication.getContext().getString(R.string.contacts_loading_retry)
                    Log.e(TAG, "process buddy list failed", error)
                    scheduleRetry(runtime, "process-${error.javaClass.simpleName}")
                }
            }
        }
    }

    fun ensureGroupsLoaded() {
        if (_groups.value.isNotEmpty() || _groupsLoading.value) return
        refreshGroups()
    }

    fun refreshGroups() {
        if (_groupsLoading.value) return
        viewModelScope.launch(Dispatchers.IO) {
            loadGroups(forceRefresh = true)
        }
    }

    private suspend fun loadGroups(forceRefresh: Boolean) {
        _groupsLoading.value = true
        _groupsError.value = null
        val service = KernelBridge.getGroupService()
            ?: KernelBridge.awaitGroupService()
            ?: run {
                Log.w(TAG, "group service unavailable")
                _groupsError.value = BaseApplication.getContext().getString(R.string.contacts_groups_unavailable)
                _groupsLoading.value = false
                return
            }
        if (!registerGroupListener(service)) {
            Log.w(TAG, "group listener registration failed")
            _groupsError.value = BaseApplication.getContext().getString(R.string.contacts_groups_listener_failed)
            _groupsLoading.value = false
            return
        }
        val pending = CompletableDeferred<List<UiGroup>>()
        pendingGroupList = pending
        try {
            service.getGroupList(forceRefresh, object : com.tencent.qqnt.kernel.nativeinterface.IOperateCallback {
                override fun onResult(code: Int, errMsg: String?) {
                    Log.d(TAG, "getGroupList: code=$code, errMsg=$errMsg")
                    if (code != 0) {
                        pending.takeIf { !it.isCompleted }?.complete(emptyList())
                    }
                }
            })
            val groups = withTimeoutOrNull(GROUP_LIST_TIMEOUT_MS) {
                pending.await()
            }
            if (groups == null) {
                _groupsError.value = BaseApplication.getContext().getString(R.string.contacts_groups_timeout)
                if (_groups.value.isEmpty()) {
                    _groups.value = emptyList()
                }
                Log.w(TAG, "load groups timed out")
            } else {
                if (_groups.value != groups) {
                    _groups.value = groups
                }
                if (groups.isEmpty()) {
                    _groupsError.value = BaseApplication.getContext().getString(R.string.contacts_groups_empty)
                }
                Log.d(TAG, "loaded ${groups.size} groups")
                persistContactsSnapshot()
            }
        } catch (error: Throwable) {
            Log.w(TAG, "load groups failed", error)
            _groupsError.value = BaseApplication.getContext().getString(R.string.contacts_groups_failed)
            if (_groups.value.isEmpty()) {
                _groups.value = emptyList()
            }
        } finally {
            pendingGroupList = null
            unregisterGroupListener()
            _groupsLoading.value = false
        }
    }

    private fun registerGroupListener(service: IGroupService): Boolean = synchronized(groupListenerLock) {
        if (groupListenerRegistered && groupListenerService === service) return@synchronized true
        if (groupListenerRegistered) {
            unregisterGroupListenerInternal()
        }
        runCatching {
            SdkCompat.addGroupListener(service, groupListener)
            groupListenerService = service
            groupListenerRegistered = true
            true
        }.onFailure {
            Log.w(TAG, "group listener registration failed", it)
        }.getOrDefault(false)
    }

    private fun unregisterGroupListener() {
        synchronized(groupListenerLock) {
            unregisterGroupListenerInternal()
        }
    }

    private fun unregisterGroupListenerInternal() {
        if (!groupListenerRegistered) return
        runCatching {
            groupListenerService?.let { SdkCompat.removeGroupListener(it, groupListener) }
        }
        groupListenerService = null
        groupListenerRegistered = false
    }

    private fun mapGroups(groups: ArrayList<GroupSimpleInfo>): List<UiGroup> {
        return groups.mapNotNull { info ->
            val code = info.groupCode
            if (code <= 0L) return@mapNotNull null
            val name = info.remarkName?.takeIf { it.isNotBlank() }
                ?: info.groupName?.takeIf { it.isNotBlank() }
                ?: code.toString()
            UiGroup(
                groupCode = code,
                groupName = name,
                memberCount = info.memberCount,
                avatarUrl = "https://p.qlogo.cn/gh/$code/$code/100",
            )
        }.sortedBy { it.groupName.lowercase() }
    }

    /**
     * V2 空/失败时先触发官方 getBuddyList(true) 预拉，再重试一次 V2；仍空则 scheduleRetry。
     */
    private fun fallbackBuddyList(
        buddySvc: IBuddyService,
        runtime: AppRuntime?,
        reason: String,
    ) {
        Log.d(TAG, "fallback getBuddyList(true), reason=$reason")
        _statusText.value = BaseApplication.getContext().getString(R.string.contacts_data_retry)
        runCatching {
            buddySvc.getBuddyList(true, object : com.tencent.qqnt.kernel.nativeinterface.IOperateCallback {
                override fun onResult(code: Int, errMsg: String?) {
                    Log.d(TAG, "getBuddyList(true) fallback code=$code, errMsg=$errMsg")
                    runCatching {
                        buddySvc.getBuddyListV2(
                            "",
                            false,
                            BuddyListReqType.KNOMAL,
                            object : IBuddyListCallback {
                                override fun onResult(
                                    code: Int,
                                    errMsg: String?,
                                    list: java.util.ArrayList<BuddyListCategory>?,
                                ) {
                                    Log.d(
                                        TAG,
                                        "getBuddyListV2 after fallback: code=$code, count=${list?.size}",
                                    )
                                    if (code == 0 && !list.isNullOrEmpty()) {
                                        onBuddyCategories(list, buddySvc, runtime)
                                    } else {
                                        loaded = false
                                        _loading.value = false
                                        scheduleRetry(runtime, "fallback-empty-$code")
                                    }
                                }
                            },
                        )
                    }.onFailure { error ->
                        loaded = false
                        _loading.value = false
                        Log.e(TAG, "getBuddyListV2 after fallback failed", error)
                        scheduleRetry(runtime, "fallback-v2-${error.javaClass.simpleName}")
                    }
                }
            })
        }.onFailure { error ->
            loaded = false
            _loading.value = false
            Log.e(TAG, "getBuddyList(true) fallback failed", error)
            scheduleRetry(runtime, "fallback-${error.javaClass.simpleName}")
        }
    }

    private suspend fun processCategoriesIncrementally(
        list: List<BuddyListCategory>,
        buddySvc: IBuddyService,
        generation: Int,
    ) {
        val allUids = list.flatMap { it.buddyUids }.distinct()
        val nickMap =
            runCatching { buddySvc.getBuddyNick(ArrayList(allUids)) }.getOrNull() ?: emptyMap()
        val remarkMap =
            runCatching { buddySvc.getBuddyRemark(ArrayList(allUids)) }.getOrNull() ?: emptyMap()
        val uinsByUid = LinkedHashMap<String, Long>()
        var lastResolvedCount = -1

        delay(500)
        val initialRecentList: List<com.tencent.qqnt.kernel.nativeinterface.RecentContactInfo> =
            KernelBridge.getRecentContactService()
                ?.let { service -> runCatching { SdkCompat.getRecentContactFromCache(service, 1) }.getOrNull() }
                .orEmpty()
        val initialRecentByUid = initialRecentList.associateBy { it.peerUid }

        val profileService = KernelBridge.getKernelService()?.getProfileService()
        val nativeProfile = profileService?.let { ps ->
            (ps.javaClass.getMethod("getService").invoke(ps) as? IKernelProfileService)
                ?: (ps as? com.tencent.qqnt.kernel.api.impl.ProfileService)?.service
        }
        runCatching {
            nativeProfile?.getStatus("ContactRepo", true) { _, _ -> }
            nativeProfile?.startStatusPolling(true)
        }
        val statusMap = HashMap<String, StatusInfo>()
        runCatching {
            nativeProfile?.getStatusInfo("ContactRepo", ArrayList(allUids))?.let {
                statusMap.putAll(it)
            }
        }

        publishCategories(buildCategories(list, nickMap, remarkMap, initialRecentByUid, uinsByUid, statusMap))
        _statusText.value = ""
        _loading.value = false

        val profileUins = runCatching {
            profileService?.getUinByUid("ContactRepo", ArrayList(allUids))
        }.getOrNull().orEmpty()
        profileUins.forEach { (uid, uin) ->
            if (uin > 0L) uinsByUid[uid] = uin
        }
        Log.d(TAG, "contacts avatars: profile service resolved=${uinsByUid.size}/${allUids.size}")

        repeat(60) {
            if (generation != loadGeneration.get()) return
            val contactService = runCatching {
                QmceApplication.ensureRuntime()
                    ?.getRuntimeService(IContactRuntimeService::class.java, "")
            }.getOrNull()
            allUids.forEach { uid ->
                if (uid !in uinsByUid) {
                    contactService?.getUinByUid(uid)?.takeIf { it > 0L }
                        ?.let { uinsByUid[uid] = it }
                }
            }
            runCatching {
                nativeProfile?.getStatusInfo("ContactRepo", ArrayList(allUids))?.let {
                    statusMap.putAll(it)
                }
            }
            val recentList: List<com.tencent.qqnt.kernel.nativeinterface.RecentContactInfo> =
                KernelBridge.getRecentContactService()
                    ?.let { service -> runCatching { SdkCompat.getRecentContactFromCache(service, 1) }.getOrNull() }
                    .orEmpty()
            val recentByUid = recentList.associateBy { it.peerUid }
            if (uinsByUid.size != lastResolvedCount || lastResolvedCount == -1) {
                publishCategories(buildCategories(list, nickMap, remarkMap, recentByUid, uinsByUid, statusMap))
                _statusText.value = ""
                lastResolvedCount = uinsByUid.size
                Log.d(TAG, "contacts avatars: resolved=${uinsByUid.size}/${allUids.size}")
            }
            _loading.value = false
            if (uinsByUid.size == allUids.size) return
            delay(500)
        }
    }

    private fun publishCategories(categories: List<UiCategory>) {
        rawCategories = categories
        val sorted = applySort(rawCategories, sortMode)
        if (_categories.value != sorted) {
            _categories.value = sorted
        }
        persistContactsSnapshot()
    }

    private fun applySort(categories: List<UiCategory>, mode: String): List<UiCategory> {
        if (categories.isEmpty()) return emptyList()
        val collator = Collator.getInstance(Locale.getDefault())
        return when (mode) {
            SettingsViewModel.SORT_MODE_NAME -> {
                val allBuddies = categories
                    .flatMap { it.buddies }
                    .distinctBy { it.uid }
                    .sortedWith { b1, b2 ->
                        collator.compare(buddyDisplayName(b1), buddyDisplayName(b2))
                    }
                listOf(
                    UiCategory(
                        id = 0,
                        name = rj.qmce.lite.ui.ContactsUiCopy.categoryAllFriends(),
                        sortId = 0,
                        onlineCount = 0,
                        buddies = allBuddies,
                    )
                )
            }
            SettingsViewModel.SORT_MODE_ONLINE -> {
                val allBuddies = categories
                    .flatMap { it.buddies }
                    .distinctBy { it.uid }
                val (online, offline) = allBuddies.partition { it.isOnline }
                val sortedOnline = online.sortedWith { b1, b2 ->
                    collator.compare(buddyDisplayName(b1), buddyDisplayName(b2))
                }
                val sortedOffline = offline.sortedWith { b1, b2 ->
                    collator.compare(buddyDisplayName(b1), buddyDisplayName(b2))
                }
                val onlineCategory = UiCategory(
                    id = 1,
                    name = rj.qmce.lite.ui.ContactsUiCopy.categoryOnline(),
                    sortId = 1,
                    onlineCount = 0,
                    buddies = sortedOnline,
                )
                val offlineCategory = UiCategory(
                    id = 2,
                    name = rj.qmce.lite.ui.ContactsUiCopy.categoryOffline(),
                    sortId = 2,
                    onlineCount = 0,
                    buddies = sortedOffline,
                )
                listOf(onlineCategory, offlineCategory)
            }
            else -> {
                val sortedCategories = categories.sortedWith { c1, c2 ->
                    collator.compare(c1.name, c2.name)
                }
                sortedCategories.map { category ->
                    category.copy(
                        buddies = category.buddies.sortedWith { b1, b2 ->
                            collator.compare(buddyDisplayName(b1), buddyDisplayName(b2))
                        }
                    )
                }
            }
        }
    }

    private fun buddyDisplayName(buddy: UiBuddy): String = buddy.displayName()

    override fun onCleared() {
        synchronized(loadLock) {
            retryJob?.cancel()
            retryJob = null
            backgroundSyncJob?.cancel()
            backgroundSyncJob = null
        }
        pendingGroupList?.cancel()
        pendingGroupList = null
        unregisterGroupListener()
        unregisterBuddyListener()
        super.onCleared()
    }

    private fun buildCategories(
        list: List<BuddyListCategory>,
        nickMap: Map<String, String>,
        remarkMap: Map<String, String>,
        recentByUid: Map<String?, com.tencent.qqnt.kernel.nativeinterface.RecentContactInfo>,
        uinsByUid: Map<String, Long>,
        statusMap: Map<String, StatusInfo> = emptyMap(),
    ): List<UiCategory> {
        return list.mapNotNull { category ->
            val buddies = category.buddyUids
                .asSequence()
                .filter { uid -> uid.isNotBlank() }
                .distinct()
                .map { uid ->
                    val uin = uinsByUid[uid] ?: 0L
                    val recent = recentByUid[uid]
                    val fallbackUrls = if (uin > 0L) listOf(
                        "https://q1.qlogo.cn/g?b=qq&nk=$uin&s=100",
                        "https://q2.qlogo.cn/headimg_dl?dst_uin=$uin&spec=100",
                        "https://qlogo2.store.qq.com/qzone/$uin/$uin/100",
                    ) else emptyList()
                    val status = statusMap[uid]
                    val isOnline = (status != null && status.status != 0 && status.status != 20) || (recent?.isOnlineMsg == true)
                    UiBuddy(
                        uid = uid,
                        uin = uin,
                        nick = nickMap[uid]?.takeIf { it.isNotBlank() }
                            ?: recent?.peerName?.takeIf { it.isNotBlank() }
                            ?: uid,
                        remark = remarkMap[uid]?.takeIf { it.isNotBlank() }
                            ?: recent?.remark?.takeIf { it.isNotBlank() }
                            ?: "",
                        avatarPath = recent?.avatarPath.orEmpty(),
                        avatarUrls = listOfNotNull(recent?.avatarUrl?.takeIf { it.isNotBlank() }) + fallbackUrls,
                        categoryId = category.categoryId,
                        categoryName = category.categroyName.orEmpty(),
                        isOnline = isOnline,
                    )
                }
                .toList()
            buddies.takeIf { it.isNotEmpty() }?.let {
                UiCategory(
                    id = category.categoryId,
                    name = category.categroyName.ifEmpty { "我的好友" },
                    sortId = category.categorySortId,
                    onlineCount = category.onlineCount,
                    buddies = it,
                )
            }
        }
    }
}
