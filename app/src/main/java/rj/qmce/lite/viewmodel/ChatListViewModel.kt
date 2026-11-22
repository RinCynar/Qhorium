package rj.qmce.lite.viewmodel

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.ViewModel
import com.tencent.qqnt.kernel.api.IKernelService
import com.tencent.qqnt.kernel.nativeinterface.AnchorPointContactInfo
import com.tencent.qqnt.kernel.nativeinterface.AvatarSize
import com.tencent.qqnt.kernel.nativeinterface.IKernelMsgListener
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernel.nativeinterface.RecentContactInfo
import com.tencent.qqnt.kernel.nativeinterface.RecentContactListChangedInfo
import com.tencent.qqnt.kernelpublic.nativeinterface.MsgAbstract
import com.tencent.qqnt.kernelpublic.nativeinterface.MsgAbstractElement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import mqq.app.AppRuntime
import rj.qmce.lite.R
import rj.qmce.lite.data.cache.SwrSnapshotManager
import rj.qmce.lite.data.chat.MediaSdkAccess
import rj.qmce.lite.kernel.KernelBridge
import rj.qmce.lite.kernel.SdkCompat
import rj.qmce.lite.util.PerfTrace
import java.io.File

enum class ChatListStatusType {
    Loading,
    Error,
    Empty,
    Success,
}

data class ChatListStatus(
    val type: ChatListStatusType = ChatListStatusType.Loading,
    val messageRes: Int = R.string.chat_list_status_loading,
    val countArg: Int = 0,
)

class ChatListViewModel : ViewModel() {

    companion object {
        private const val TAG = "QMCE"
        private const val LIST_TYPE = 1 // main chat list
        private const val PULL_REFRESH_TIMEOUT_MS = 10_000L
    }

    data class ContactsSnapshot(
        val revision: Long,
        val contacts: List<RecentContactInfo>
    )

    private val _contacts = MutableStateFlow(ContactsSnapshot(0, emptyList()))
    val contacts: StateFlow<ContactsSnapshot> = _contacts

    private val _statusState = MutableStateFlow(ChatListStatus(ChatListStatusType.Loading, R.string.chat_list_status_loading))
    val statusState: StateFlow<ChatListStatus> = _statusState

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val cacheLock = Any()
    private val contactsById = LinkedHashMap<Long, RecentContactInfo>()
    private var sortedContactIds: List<Long> = emptyList()
    private var cacheRevision = 0L
    private val instanceId = System.identityHashCode(this)
    @Volatile
    private var running = false
    @Volatile
    private var loading = false
    private var workerThread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recentService: com.tencent.qqnt.kernel.api.IRecentContactService? = null
    private var msgService: com.tencent.qqnt.kernel.api.IMsgService? = null
    private var syncProbeListener: IKernelMsgListener? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshLock = Any()
    private var refreshSequence = 0L
    private var activeRefreshSequence: Long? = null
    private var activeRefreshStarted = false
    private var refreshTimeoutJob: Job? = null
    private val loadRetryLock = Any()
    private var loadRetryJob: Job? = null

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var accountUin: String = ""

    fun attachAccount(context: Context, uin: String) {
        this.appContext = context.applicationContext
        this.accountUin = uin
        if (uin.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                if (cacheIsEmpty()) {
                    val diskItems = SwrSnapshotManager.loadChatSnapshot(context, uin)
                    if (diskItems.isNotEmpty() && cacheIsEmpty()) {
                        replaceCache(diskItems, "swr-disk")
                        publishCache("swr-disk")
                        Log.d(TAG, "ChatListViewModel: instant SWR disk snapshot published (${diskItems.size} items)")
                    }
                }
            }
        }
    }

    private fun scheduleLoadRetry(runtime: AppRuntime?, reason: String) {
        if (runtime == null || !running) return
        synchronized(loadRetryLock) {
            if (loadRetryJob?.isActive == true) return
            loadRetryJob = scope.launch {
                delay(2_000)
                synchronized(loadRetryLock) { loadRetryJob = null }
                if (!running || loading || !cacheIsEmpty()) return@launch
                Log.d(TAG, "chatPoll: retrying initial load, reason=$reason")
                loadContacts(runtime)
            }
        }
    }

    fun markWaitingForKernel() {
        mainHandler.post {
            _statusState.value = ChatListStatus(ChatListStatusType.Loading, R.string.chat_list_status_waiting_kernel)
        }
    }

    fun markKernelInitFailed() {
        mainHandler.post {
            _statusState.value = ChatListStatus(ChatListStatusType.Error, R.string.chat_list_status_kernel_init_failed)
        }
    }

    private fun cancelLoadRetry() {
        synchronized(loadRetryLock) {
            loadRetryJob?.cancel()
            loadRetryJob = null
        }
    }

    fun refreshContacts() {
        val refreshId = synchronized(refreshLock) {
            if (activeRefreshSequence != null) return@synchronized null
            refreshSequence += 1
            activeRefreshSequence = refreshSequence
            activeRefreshStarted = false
            refreshSequence
        }
        if (refreshId == null) return
        _isRefreshing.value = true

        val service = msgService ?: KernelBridge.getMsgService()
        if (service == null) {
            Log.w(TAG, "recentSync: pull-refresh skipped; MsgService unavailable")
            finishPullRefresh(refreshId, "msg-service-unavailable")
            return
        }

        scope.launch {
            armPullRefreshTimeout(refreshId)
            runCatching { service.startMsgSync() }
                .onSuccess { Log.d(TAG, "recentSync: startMsgSync pull-refresh") }
                .onFailure { error ->
                    Log.w(TAG, "recentSync: pull-refresh startMsgSync failed", error)
                    finishPullRefresh(refreshId, "start-failed")
                }
        }
    }

    private fun armPullRefreshTimeout(refreshId: Long) = synchronized(refreshLock) {
        if (activeRefreshSequence != refreshId) return@synchronized
        refreshTimeoutJob?.cancel()
        refreshTimeoutJob = scope.launch {
            delay(PULL_REFRESH_TIMEOUT_MS)
            finishPullRefresh(refreshId, "timeout")
        }
    }

    private fun finishPullRefresh(refreshId: Long, source: String) {
        val finished = synchronized(refreshLock) {
            if (activeRefreshSequence != refreshId) return@synchronized false
            activeRefreshSequence = null
            activeRefreshStarted = false
            refreshTimeoutJob?.cancel()
            refreshTimeoutJob = null
            true
        }
        if (finished) {
            _isRefreshing.value = false
            Log.d(TAG, "recentSync: pull-refresh finished source=$source")
        }
    }

    private fun finishActivePullRefresh(source: String) {
        val refreshId = synchronized(refreshLock) {
            activeRefreshSequence?.takeIf { activeRefreshStarted }
        } ?: return
        finishPullRefresh(refreshId, source)
    }

    private fun markActivePullRefreshStarted() {
        synchronized(refreshLock) {
            if (activeRefreshSequence != null) {
                activeRefreshStarted = true
            }
        }
    }

    init {
        Log.d(TAG, "chatListVm[$instanceId]: created")
        scope.launch {
            RecentMessageStore.version.collect {
                Log.d(TAG, "RecentMessageStore updated, patching recent cache")
                patchSentMessages()
                publishCache("sent-message")
            }
        }
    }

    private fun patchSentMessages() = synchronized(cacheLock) {
        for (c in contactsById.values) {
            val id = c.id ?: continue
            val stored = RecentMessageStore.latest(id) ?: continue
            val text = stored.elements?.firstOrNull { it.elementType == 1 }
                ?.textElement?.content ?: ""
            if (text.isNotBlank()) {
                val el = MsgAbstractElement()
                el.content = text
                el.elementType = 1
                c.abstractContent = arrayListOf(el)
                // 如果 store 的时间更新，也更新 msgTime
                if (stored.msgTime > c.msgTime) {
                    c.msgTime = stored.msgTime
                }
                Log.d(TAG, "recentCache: patched sent message id=$id")
            }
        }
    }

    private fun contactComparator(): Comparator<RecentContactInfo> =
        compareByDescending<RecentContactInfo> { it.topFlag.toInt() == 1 }
            .thenByDescending { contact ->
                val sortField = contact.sortField
                if (sortField != 0L) sortField else contact.msgTime
            }

    private fun orderedContactIds(contacts: Collection<RecentContactInfo>): List<Long> =
        contacts.sortedWith(contactComparator()).map { it.contactId }

    private fun runOnRecentThread(block: () -> Unit) {
        val dispatched = runCatching {
            MediaSdkAccess.dispatchOnRecentThread(block)
            true
        }.onFailure {
            Log.w(TAG, "recentDispatcher unavailable, applying inline", it)
        }.getOrDefault(false)
        if (!dispatched) {
            runCatching(block).onFailure {
                Log.w(TAG, "recent apply fallback failed", it)
            }
        }
    }

    private fun replaceCache(
        contacts: Collection<RecentContactInfo>,
        source: String,
        preferredOrder: List<Long>? = null,
    ) =
        synchronized(cacheLock) {
            contactsById.clear()
            contacts.forEach { contact -> contactsById[contact.contactId] = contact }
            sortedContactIds = preferredOrder
                ?.takeIf { it.isNotEmpty() }
                ?: orderedContactIds(contactsById.values)
            Log.d(TAG, "recentCache[$source]: replace=${contactsById.size}")
            resolveMissingContactDetails(contactsById.values)
        }

    private fun resolveMissingContactDetails(contacts: Collection<RecentContactInfo>) {
        val missingUinFriends = contacts.filter { it.chatType == 1 && it.peerUin <= 0L }
        val missingAvatarContacts = contacts.filter { it.avatarPath.isNullOrBlank() }
        if (missingUinFriends.isEmpty() && missingAvatarContacts.isEmpty()) return

        scope.launch(Dispatchers.IO) {
            val ks = KernelBridge.getKernelService() ?: return@launch
            val profileSvc = runCatching { ks.getProfileService() }.getOrNull()
            val avatarSvc = runCatching { ks.getAvatarService() }.getOrNull()

            val uinMap = if (missingUinFriends.isNotEmpty() && profileSvc != null) {
                val uids = ArrayList(missingUinFriends.mapNotNull {
                    it.peerUid?.takeIf { u -> u.isNotBlank() } ?: it.id?.takeIf { i -> i.isNotBlank() }
                }.distinct())
                runCatching { profileSvc.getUinByUid("ChatList", uids) }.getOrNull().orEmpty()
            } else emptyMap()

            var changed = false
            synchronized(cacheLock) {
                for (contact in contactsById.values) {
                    val uid = contact.peerUid?.takeIf { it.isNotBlank() } ?: contact.id?.takeIf { it.isNotBlank() }
                    if (contact.chatType == 1 && contact.peerUin <= 0L && !uid.isNullOrBlank()) {
                        val resolved = uinMap[uid]
                        if (resolved != null && resolved > 0L) {
                            contact.peerUin = resolved
                            changed = true
                        }
                    }
                    if (contact.avatarPath.isNullOrBlank() && avatarSvc != null) {
                        val localPath = if (contact.chatType == 2 && contact.peerUin > 0L) {
                            runCatching { avatarSvc.getGroupAvatarPath(contact.peerUin, AvatarSize.BIG) }.getOrNull()
                        } else if (!uid.isNullOrBlank()) {
                            runCatching { avatarSvc.getAvatarPath(uid, AvatarSize.BIG) }.getOrNull()
                        } else null
                        if (!localPath.isNullOrBlank() && File(localPath).isFile) {
                            contact.avatarPath = localPath
                            changed = true
                        }
                    }
                }
            }
            if (changed) {
                publishCache("resolved-details")
            }
        }
    }

    private fun applyRecentChange(info: RecentContactListChangedInfo) = synchronized(cacheLock) {
        val changed = info.changedList.orEmpty()
        if (info.notificationType == 1) {
            contactsById.clear()
        }
        changed.forEach { incoming ->
            val previous = contactsById[incoming.contactId]
            val hasAbstract = incoming.abstractContent?.any { !it.content.isNullOrBlank() } == true
            if (!hasAbstract && previous?.abstractContent != null) {
                incoming.abstractContent = previous.abstractContent
            }
            if (incoming.avatarPath.isNullOrBlank() && !previous?.avatarPath.isNullOrBlank()) {
                incoming.avatarPath = previous.avatarPath
            }
            if (incoming.avatarUrl.isNullOrBlank() && !previous?.avatarUrl.isNullOrBlank()) {
                incoming.avatarUrl = previous.avatarUrl
            }
            if (incoming.peerUin <= 0L && previous != null && previous.peerUin > 0L) {
                incoming.peerUin = previous.peerUin
            }
            contactsById[incoming.contactId] = incoming
        }
        val nativeOrder = info.sortedContactList.orEmpty()
        sortedContactIds = if (nativeOrder.isNotEmpty()) {
            nativeOrder
        } else {
            orderedContactIds(contactsById.values)
        }
        Log.d(
            TAG,
            "recentCache[v2]: type=${info.notificationType}, changed=${changed.size}, " +
                    "entities=${contactsById.size}, order=${sortedContactIds.size}"
        )
        resolveMissingContactDetails(changed)
    }

    private fun cacheIsEmpty(): Boolean = synchronized(cacheLock) { contactsById.isEmpty() }

    private fun installSyncProbe(
        msgService: com.tencent.qqnt.kernel.api.IMsgService,
        recentService: com.tencent.qqnt.kernel.api.IRecentContactService
    ) {
        if (syncProbeListener != null) return
        val listener = java.lang.reflect.Proxy.newProxyInstance(
            IKernelMsgListener::class.java.classLoader,
            arrayOf(IKernelMsgListener::class.java)
        ) { proxy, method, args ->
            when (method.name) {
                "onNtMsgSyncStart" -> {
                    Log.d(TAG, "syncProbe: onNtMsgSyncStart")
                    markActivePullRefreshStarted()
                    null
                }

                "onNtMsgSyncEnd" -> {
                    Log.d(TAG, "syncProbe: onNtMsgSyncEnd")
                    finishActivePullRefresh("nt-sync-end")
                    null
                }

                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.getOrNull(0)
                "toString" -> "QMCE-SyncProbe"
                else -> null
            }
        } as IKernelMsgListener
        SdkCompat.addMsgListener(msgService, listener)
        this.msgService = msgService
        syncProbeListener = listener
        Log.d(TAG, "syncProbe: registered")
    }

    @Volatile
    private var isListScrolling = false
    @Volatile
    private var hasPendingPublish = false
    private var lastPublishedList: List<RecentContactInfo> = emptyList()
    private var v2DebounceJob: Job? = null

    fun onScrollStateChanged(isScrolling: Boolean) {
        if (isListScrolling == isScrolling) return
        isListScrolling = isScrolling
        Log.d(TAG, "chatListVm: onScrollStateChanged isScrolling=$isScrolling, hasPending=$hasPendingPublish")
        if (!isScrolling && hasPendingPublish) {
            hasPendingPublish = false
            scope.launch {
                publishCache("scroll-idle")
            }
        }
    }

    private fun scheduleV2Publish() {
        synchronized(cacheLock) {
            v2DebounceJob?.cancel()
            v2DebounceJob = scope.launch {
                delay(250L)
                publishCache("v2")
            }
        }
    }

    private fun areAbstractsEquivalent(
        a: ArrayList<MsgAbstractElement>?,
        b: ArrayList<MsgAbstractElement>?,
    ): Boolean {
        if (a === b) return true
        if (a == null && b == null) return true
        if (a == null || b == null) return false
        if (a.size != b.size) return false
        for (i in a.indices) {
            val elA = a[i]
            val elB = b[i]
            if (elA.content != elB.content || elA.elementType != elB.elementType) return false
        }
        return true
    }

    private fun isListEquivalent(a: List<RecentContactInfo>, b: List<RecentContactInfo>): Boolean {
        if (a === b) return true
        if (a.size != b.size) return false
        for (i in a.indices) {
            val x = a[i]
            val y = b[i]
            val xEffId = x.id.orEmpty().ifBlank { if (x.peerUin > 0L) x.peerUin.toString() else x.peerUid.orEmpty() }
            val yEffId = y.id.orEmpty().ifBlank { if (y.peerUin > 0L) y.peerUin.toString() else y.peerUid.orEmpty() }
            if (x.contactId != y.contactId ||
                xEffId != yEffId ||
                x.msgTime != y.msgTime ||
                x.unreadCnt != y.unreadCnt ||
                x.topFlag != y.topFlag ||
                x.peerName != y.peerName ||
                x.remark != y.remark ||
                x.memberName != y.memberName ||
                x.shieldFlag != y.shieldFlag ||
                x.isMsgDisturb != y.isMsgDisturb ||
                x.avatarPath != y.avatarPath ||
                x.avatarUrl != y.avatarUrl ||
                !areAbstractsEquivalent(x.abstractContent, y.abstractContent)
            ) {
                return false
            }
        }
        return true
    }

    private fun publishCache(source: String) {
        if (isListScrolling) {
            hasPendingPublish = true
            Log.d(TAG, "recentCache[$source]: scroll active, deferring emission")
            return
        }

        val visible = synchronized(cacheLock) {
            val size = contactsById.size
            val ordered = ArrayList<RecentContactInfo>(size)
            val emittedIds = HashSet<Long>(size)
            for (i in sortedContactIds.indices) {
                val id = sortedContactIds[i]
                val contact = contactsById[id]
                if (contact != null) {
                    ordered.add(contact)
                    emittedIds.add(id)
                }
            }
            if (ordered.size < size) {
                contactsById.values
                    .filter { it.contactId !in emittedIds }
                    .sortedWith(contactComparator())
                    .forEach(ordered::add)
            }
            ordered
        }

        if (source != "cached" && isListEquivalent(visible, lastPublishedList)) {
            Log.d(TAG, "recentCache[$source]: content identical, skipped emission size=${visible.size}")
            return
        }
        lastPublishedList = visible

        _contacts.value = ContactsSnapshot(++cacheRevision, visible)
        _statusState.value = ChatListStatus(ChatListStatusType.Success, R.string.chat_list_status_count, countArg = visible.size)
        if (visible.isNotEmpty()) cancelLoadRetry()
        if (source != "swr-disk" && visible.isNotEmpty()) {
            val uin = accountUin
            val ctx = appContext
            if (uin.isNotBlank() && ctx != null) {
                scope.launch(Dispatchers.IO) {
                    SwrSnapshotManager.saveChatSnapshot(ctx, uin, visible)
                }
            }
        }
        PerfTrace.mark("ChatListViewModel", "Published $source contacts=${visible.size} rev=$cacheRevision")
        Log.d(
            TAG,
            "recentCache[$source]: publish=${visible.size}, revision=$cacheRevision, top3=${
                visible.take(3).map { "${it.id}:${it.msgTime}" }
            }"
        )
    }



    fun loadContacts(runtime: AppRuntime?) {
        if (loading) {
            Log.d(TAG, "chatPoll: already loading, skip")
            return
        }
        loading = true
        if (runtime == null) {
            _statusState.value = ChatListStatus(ChatListStatusType.Error, R.string.chat_list_status_runtime_unavailable)
            loading = false
            return
        }
        val rUin = runtime.currentAccountUin.orEmpty()
        if (accountUin.isBlank() && rUin.isNotBlank()) {
            accountUin = rUin
        }
        running = true
        workerThread = Thread {
            try {
                Log.d(TAG, "chatPoll: thread started")
                var ks = runCatching {
                    runtime.getRuntimeService(IKernelService::class.java, "")
                }.getOrNull()
                Log.d(TAG, "chatPoll: kernelService=$ks")
                if (ks == null) {
                    for (i in 0 until 15) {
                        if (!running) return@Thread
                        Thread.sleep(1000)
                        ks = runCatching {
                            runtime.getRuntimeService(IKernelService::class.java, "")
                        }.getOrNull()
                        Log.d(TAG, "chatPoll: kernelService retry $i=$ks")
                        if (ks != null) break
                    }
                    if (ks == null) {
                        mainHandler.post {
                            _statusState.value = ChatListStatus(ChatListStatusType.Loading, R.string.chat_list_status_waiting_kernel)
                        }
                        scheduleLoadRetry(runtime, "kernel-service-unavailable")
                        return@Thread
                    }
                }
                val kernelService = ks

                // 等核心服务 Ready（含强制 start session），再读 recentService
                mainHandler.post {
                    _statusState.value = ChatListStatus(ChatListStatusType.Loading, R.string.chat_list_status_waiting_kernel)
                }
                val coreReady = KernelBridge.awaitCoreServices(
                    timeoutMillis = 30_000,
                    runtimeOverride = runtime,
                )
                Log.d(TAG, "chatPoll: awaitCoreServices ready=$coreReady")

                val rc = KernelBridge.getRecentContactService()
                    ?: runCatching { kernelService.getRecentContactService() }.getOrNull()
                Log.d(TAG, "chatPoll: recentService=$rc")
                var recentService = rc
                if (recentService == null) {
                    for (i in 0 until 15) {
                        if (!running) return@Thread
                        Thread.sleep(1000)
                        recentService = KernelBridge.getRecentContactService()
                            ?: runCatching { kernelService.getRecentContactService() }.getOrNull()
                        Log.d(TAG, "chatPoll: recentService retry $i=$recentService")
                        if (recentService != null) break
                    }
                }
                Log.d(TAG, "chatPoll: recentService final=$recentService")
                this@ChatListViewModel.recentService = recentService
                if (recentService == null) {
                    mainHandler.post {
                        _statusState.value = ChatListStatus(ChatListStatusType.Loading, R.string.chat_list_status_waiting_kernel)
                    }
                    scheduleLoadRetry(runtime, "recent-service-unavailable")
                    return@Thread
                }
                if (cacheIsEmpty()) {
                    mainHandler.post {
                        _statusState.value = ChatListStatus(ChatListStatusType.Loading, R.string.chat_list_status_syncing)
                    }
                }

                // 1. 先读本地缓存 (official: l(listType))
                val cached = runCatching {
                    SdkCompat.getRecentContactFromCache(recentService, LIST_TYPE)
                }.getOrNull()
                Log.d(TAG, "chatPoll: cached(getRecentContactFromCache(1))=${cached?.size}")
                if (cached != null && cached.isNotEmpty()) {
                    replaceCache(cached, "cached")
                    patchSentMessages()
                    publishCache("cached")
                }

                // 2. 立即注册 listeners（不等 buddy init，官方也是这样）
                // 所有更新统一走 RecentThreadDispatcher，和官方一致
                val recentContactListener: (RecentContactListChangedInfo) -> Unit = { info ->
                    Log.d(
                        TAG,
                        "v2Listener: type=${info.notificationType}, changed=${info.changedList?.size}, sorted=${info.sortedContactList?.size}, listType=${info.listType}"
                    )
                    runOnRecentThread {
                        applyRecentChange(info)
                        patchSentMessages()
                        scheduleV2Publish()
                    }
                }
                SdkCompat.addRecentContactListenerV2(recentService, LIST_TYPE, recentContactListener)
                Log.d(TAG, "chatPoll: v2Listener registered")

                // 通知内核我们正在看会话列表 → 开启实时推送（官方 MiniMsgFragment.onCreateView 调用）
                val enterInfo = com.tencent.qqnt.kernel.nativeinterface.EnterOrExitMsgListInfo(7, 1)
                SdkCompat.enterOrExitMsgList(recentService, enterInfo, object : IOperateCallback {
                    override fun onResult(code: Int, errMsg: String?) {
                        Log.d(TAG, "enterOrExitMsgList(enter) code=$code, errMsg=$errMsg")
                    }
                })

                // 3. 主动拉取（V2 listener 已就绪）
                val anchor = AnchorPointContactInfo()
                Log.d(TAG, "chatPoll: calling fetchRecentContactInfo to fetch contacts")
                SdkCompat.fetchRecentContactInfo(
                    recentService,
                    anchor,
                    true,
                    LIST_TYPE,
                    200,
                    object : IOperateCallback {
                        override fun onResult(code: Int, errMsg: String?) {
                            Log.d(TAG, "chatPoll: fetchRecentContactInfo result code=$code, errMsg=$errMsg")
                        }
                    },
                )

                val msgService = KernelBridge.getMsgService()
                    ?: run {
                        // 等 cacheServices 完成（initExistingKernel 里 500ms sleep 之后）
                        for (i in 0 until 10) {
                            Thread.sleep(500)
                            val svc = KernelBridge.getMsgService()
                            if (svc != null) return@run svc
                        }
                        null
                    }
                if (msgService == null) {
                    Log.w(TAG, "recentSync: IMsgService unavailable")
                } else {
                    msgService.switchForeGround(object : IOperateCallback {
                        override fun onResult(code: Int, errMsg: String?) {
                            Log.d(TAG, "recentSync: switchForeGround code=$code, errMsg=$errMsg")
                        }
                    })
                    if (rj.qmce.lite.BuildConfig.DEBUG) {
                        installSyncProbe(msgService, recentService)
                    }
                    runCatching { msgService.startMsgSync() }
                        .onSuccess { Log.d(TAG, "recentSync: startMsgSync initial") }
                        .onFailure { Log.w(TAG, "recentSync: initial startMsgSync failed", it) }
                    scope.launch {
                        while (running) {
                            delay(120_000)
                            if (!running) break
                            runCatching { msgService.startMsgSync() }
                                .onSuccess { Log.d(TAG, "recentSync: startMsgSync periodic") }
                                .onFailure {
                                    Log.w(
                                        TAG,
                                        "recentSync: periodic startMsgSync failed",
                                        it
                                    )
                                }
                        }
                    }
                }

                // 4b. 尝试 native getRecentContactListSync via reflection
                runCatching {
                    val nativeSvc = runCatching {
                        val f =
                            recentService.javaClass.getDeclaredField("nativeService"); f.isAccessible =
                        true; f.get(recentService)
                    }.getOrNull() ?: runCatching {
                        val f =
                            recentService.javaClass.getDeclaredField("mService"); f.isAccessible =
                        true; f.get(recentService)
                    }.getOrNull()
                    Log.d(TAG, "chatPoll: nativeService=$nativeSvc")
                    if (nativeSvc != null) {
                        val syncMethod =
                            nativeSvc.javaClass.methods.firstOrNull { it.name == "getRecentContactListSync" }
                        Log.d(TAG, "chatPoll: getRecentContactListSync method=$syncMethod")
                        if (syncMethod != null) {
                            val result = syncMethod.invoke(nativeSvc)
                            Log.d(TAG, "chatPoll: getRecentContactListSync result=$result")
                            if (result != null) {
                                val changedField =
                                    result.javaClass.getDeclaredField("changedList"); changedField.isAccessible =
                                    true
                                val contacts = changedField.get(result) as? java.util.ArrayList<*>
                                Log.d(
                                    TAG,
                                    "chatPoll: getRecentContactListSync contacts=${contacts?.size}"
                                )
                            }
                        }
                    }
                }.onFailure { Log.e(TAG, "chatPoll: native sync failed", it) }

                // 用 getRecentContactListSnapShot 获取实际数据
                val snapshotCallback =
                    object : com.tencent.qqnt.kernel.nativeinterface.IKernelRecentSnapShotCallback {
                        override fun onResult(
                            code: Int,
                            errMsg: String?,
                            info: com.tencent.qqnt.kernel.nativeinterface.CompleteRecentContactInfo?
                        ) {
                            Log.d(
                                TAG,
                                "chatPoll: snapShot code=$code, errMsg=$errMsg, changed=${info?.changedList?.size}, sorted=${info?.sortedContactList?.size}"
                            )
                            if (cacheIsEmpty() && code == 0 && info != null) {
                                val contacts = info.changedList
                                if (contacts != null && contacts.isNotEmpty()) {
                                    replaceCache(
                                        contacts,
                                        "snapshot-initial",
                                        info.sortedContactList,
                                    )
                                    patchSentMessages()
                                    publishCache("snapshot-initial")
                                }
                            }
                        }
                    }

                // 轮询等待内核数据就绪（缩短空转，空则更早重试）
                for (i in 0 until 30) {
                    if (!running) return@Thread
                    // 尝试通过 snapShot 获取
                    val got = java.util.concurrent.atomic.AtomicBoolean(false)
                    recentService.getRecentContactListSnapShot(
                        LIST_TYPE,
                        object :
                            com.tencent.qqnt.kernel.nativeinterface.IKernelRecentSnapShotCallback {
                            override fun onResult(
                                code: Int,
                                errMsg: String?,
                                info: com.tencent.qqnt.kernel.nativeinterface.CompleteRecentContactInfo?
                            ) {
                                Log.d(
                                    TAG,
                                    "chatPoll: snapShot[$i] code=$code, changed=${info?.changedList?.size}, sorted=${info?.sortedContactList?.size}"
                                )
                                if (cacheIsEmpty() && code == 0 && info?.changedList != null && info.changedList.isNotEmpty()) {
                                    replaceCache(
                                        info.changedList,
                                        "snapshot-poll[$i]",
                                        info.sortedContactList,
                                    )
                                    patchSentMessages()
                                    publishCache("snapshot-poll[$i]")
                                    got.set(true)
                                }
                            }
                        })
                    Thread.sleep(500)
                    if (got.get()) break
                    // 也检查 V2 listener 是否已经填充了 localCache
                    if (!cacheIsEmpty()) break
                    if (i % 5 == 0) Log.d(TAG, "chatPoll: poll $i, still empty, retrying I()")
                    if (i > 0 && i % 5 == 0) {
                        SdkCompat.fetchRecentContactInfo(
                            recentService,
                            AnchorPointContactInfo(),
                            true,
                            LIST_TYPE,
                            200,
                            null,
                        )
                    }
                    Thread.sleep(500)
                }
                if (cacheIsEmpty()) {
                    Log.d(TAG, "chatPoll: poll exhausted, no contacts")
                    mainHandler.post {
                        _statusState.value = ChatListStatus(ChatListStatusType.Empty, R.string.chat_list_status_empty)
                    }
                    scheduleLoadRetry(runtime, "empty-contact-cache")
                }

                // 4. 后台触发 buddy init + getBuddyList（不阻塞，不影响已有 listeners）
                runCatching {
                    val contactClass =
                        Class.forName("com.tencent.qqnt.watch.contact.api.IContactRuntimeService")
                    val contactSvc = runCatching {
                        val m = runtime.javaClass.methods.firstOrNull {
                            it.name == "getRuntimeService" && it.parameterTypes.size == 2
                        }
                        m?.invoke(runtime, contactClass, "")
                    }.getOrNull()
                    if (contactSvc != null) {
                        val buddyCallbackClass =
                            Class.forName("com.tencent.qqnt.watch.contact.api.IContactRuntimeService\$BuddyInitCallback")
                        val buddyCallback = java.lang.reflect.Proxy.newProxyInstance(
                            buddyCallbackClass.classLoader,
                            arrayOf(buddyCallbackClass)
                        ) { _, method, _ ->
                            when (method.name) {
                                "u" -> {
                                    Log.d(TAG, "chatPoll: BuddyInitCallback.u() fired!"); null
                                }

                                else -> null
                            }
                        }
                        contactSvc.javaClass.getMethod(
                            "listenerBuddyInitFinish",
                            buddyCallbackClass
                        )
                            .invoke(contactSvc, buddyCallback)
                    }
                }.onFailure { Log.d(TAG, "chatPoll: buddy init skipped: ${it.message}") }

                runCatching {
                    val buddySvc = runCatching { kernelService.getBuddyService() }.getOrNull()
                    if (buddySvc != null) {
                        val nativeSvc = runCatching {
                            val m = buddySvc.javaClass.getMethod("getService"); m.invoke(buddySvc)
                        }.getOrNull()
                        nativeSvc?.javaClass?.methods?.firstOrNull {
                            it.name == "getBuddyList" && it.parameterTypes.size == 2
                        }?.invoke(nativeSvc, true, object : IOperateCallback {
                            override fun onResult(code: Int, errMsg: String?) {
                                Log.d(TAG, "chatPoll: getBuddyList result: code=$code")
                            }
                        })
                    }
                }.onFailure { Log.d(TAG, "chatPoll: getBuddyList skipped: ${it.message}") }
            } catch (error: Exception) {
                if (running) {
                    Log.e(TAG, "chatPoll: initial load failed", error)
                    mainHandler.post {
                        _statusState.value = ChatListStatus(ChatListStatusType.Error, R.string.chat_list_status_load_failed_retry)
                    }
                    scheduleLoadRetry(runtime, "exception-${error.javaClass.simpleName}")
                }
            } finally {
                loading = false
                Log.d(TAG, "chatPoll: thread finished; loading released")
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    override fun onCleared() {
        Log.w(TAG, "chatListVm[$instanceId]: onCleared")
        running = false
        scope.cancel()
        cancelLoadRetry()
        workerThread?.interrupt()
        syncProbeListener?.let { listener ->
            msgService?.let { svc -> runCatching { SdkCompat.removeMsgListener(svc, listener) } }
        }
        syncProbeListener = null
        msgService = null
        // 通知内核离开会话列表（官方 MiniMsgFragment.onDestroy 调用）
        runCatching {
            recentService?.let { svc ->
                val exitInfo = com.tencent.qqnt.kernel.nativeinterface.EnterOrExitMsgListInfo(7, 2)
                SdkCompat.enterOrExitMsgList(svc, exitInfo, object : IOperateCallback {
                    override fun onResult(code: Int, errMsg: String?) {
                        Log.d(TAG, "enterOrExitMsgList(exit) code=$code")
                    }
                })
            }
        }
    }
}
