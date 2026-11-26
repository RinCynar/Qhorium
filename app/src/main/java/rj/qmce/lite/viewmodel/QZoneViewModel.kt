package rj.qmce.lite.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tencent.watch.qzone_impl.feed.model.BusinessFeedData
import com.tencent.watch.qzone_impl.utils.UinUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import mqq.app.AppRuntime
import rj.qmce.lite.data.cache.SwrSnapshotManager
import rj.qmce.lite.data.qzone.QZoneFeedRepository
import rj.qmce.lite.data.qzone.QZoneMediaRepository
import rj.qmce.lite.data.qzone.QZoneWriteRepository
import rj.qmce.lite.R
import com.tencent.qphone.base.util.BaseApplication
import java.util.UUID

class QZoneViewModel : ViewModel() {

    companion object {
        private const val TAG = "QMCE-QZone"
        private const val AVATAR_BASE = "https://thirdqq.qlogo.cn/headimg_dl?spec=100&dst_uin="

        // A refresh can return "success" while the first page has not arrived yet (slow
        // backend). Retry a few times before settling on an empty space.
        private const val MAX_EMPTY_REFRESH_RETRIES = 1
        private const val EMPTY_REFRESH_RETRY_DELAY_MS = 2_000L
    }

    data class FeedItem(
        val feedId: String,
        val uin: String,
        val nick: String,
        val content: String,
        val forward: ForwardInfo? = null,
        val time: Long,
        val displayTime: String = "",
        val picUrls: List<String>,
        val videoUrl: String? = null,
        val likeCount: Int,
        val commentCount: Int,
        val isLiked: Boolean,
        val comments: List<FeedComment> = emptyList(),
    )

    data class ForwardInfo(
        val author: String,
        val content: String,
        val isUnavailable: Boolean,
    )

    data class FeedComment(
        val id: String,
        val authorUin: String,
        val author: String,
        val text: String,
        val replies: List<FeedReply> = emptyList(),
    )

    data class CommentReplyTarget(
        val feedId: String,
        val commentId: String,
        val targetUin: String,
        val targetName: String,
    )

    sealed interface CommentSendState {
        data object Idle : CommentSendState
        data object Sending : CommentSendState
        data object Succeeded : CommentSendState
        data class Failed(val message: String) : CommentSendState
    }

    sealed interface PublishState {
        data object Idle : PublishState
        data object Publishing : PublishState
        data object Succeeded : PublishState
        data class Failed(val message: String) : PublishState
    }

    sealed interface DeleteState {
        data object Idle : DeleteState
        data object Submitting : DeleteState
        data object Refreshing : DeleteState
        data object Confirmed : DeleteState
        data object Unconfirmed : DeleteState
        data class Failed(val message: String) : DeleteState
    }

    data class FeedReply(
        val author: String,
        val text: String,
    )

    private val _feeds = MutableStateFlow<List<FeedItem>>(emptyList())
    val feeds: StateFlow<List<FeedItem>> = _feeds

    private val _statusText = MutableStateFlow("")
    val statusText: StateFlow<String> = _statusText

    private val _operationStatus = MutableStateFlow("")
    val operationStatus: StateFlow<String> = _operationStatus
    private val _userFilter = MutableStateFlow<Pair<String, String>?>(null) // uin to nick
    val userFilter: StateFlow<Pair<String, String>?> = _userFilter
    private val _commentReplyTarget = MutableStateFlow<CommentReplyTarget?>(null)
    val commentReplyTarget: StateFlow<CommentReplyTarget?> = _commentReplyTarget
    private val _commentSendState = MutableStateFlow<CommentSendState>(CommentSendState.Idle)
    val commentSendState: StateFlow<CommentSendState> = _commentSendState
    private val _publishState = MutableStateFlow<PublishState>(PublishState.Idle)
    val publishState: StateFlow<PublishState> = _publishState
    private val _deleteState = MutableStateFlow<DeleteState>(DeleteState.Idle)
    val deleteState: StateFlow<DeleteState> = _deleteState

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    private val _feedError = MutableStateFlow<String?>(null)
    val feedError: StateFlow<String?> = _feedError

    private val _loadMoreError = MutableStateFlow<String?>(null)
    val loadMoreError: StateFlow<String?> = _loadMoreError

    private val _noMoreData = MutableStateFlow(false)
    val noMoreData: StateFlow<Boolean> = _noMoreData

    private var runtime: AppRuntime? = null
    private var loaded = false
    private val feedLoadLock = Any()
    private var feedLoadGeneration = 0L
    private var activeFeedLoad: Job? = null
    private var loadingMore = false
    private var lastLoadMoreTime = 0L
    private val _loadingMore = MutableStateFlow(false)
    val loadingMoreFlow: StateFlow<Boolean> = _loadingMore
    private var loadMoreStartTime = 0L
    private val feedRetryLock = Any()
    private var feedRetryJob: Job? = null
    private val emptyRetryLock = Any()
    private var emptyRetryJob: Job? = null
    private var emptyRefreshAttempts = 0
    private val feedDataById = HashMap<String, BusinessFeedData>()
    private var lastSubmittedFingerprint = ""
    private val qZoneFeedRepository = QZoneFeedRepository()
    private val qZoneWriteRepository = QZoneWriteRepository()
    private val qZoneMediaRepository = QZoneMediaRepository()

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var accountUin: String = ""

    fun attachAccount(context: Context, uin: String) {
        this.appContext = context.applicationContext
        this.accountUin = uin
        if (uin.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                if (_feeds.value.isEmpty()) {
                    val savedFeeds = SwrSnapshotManager.loadQZoneSnapshot(context, uin)
                    if (savedFeeds.isNotEmpty() && _feeds.value.isEmpty()) {
                        _feeds.value = savedFeeds
                        Log.d(TAG, "QZoneViewModel: SWR snapshot loaded instantly (${savedFeeds.size} feeds)")
                    }
                }
            }
        }
    }

    private fun persistQZoneSnapshot() {
        val uin = accountUin.ifBlank { runtime?.currentAccountUin.orEmpty() }
        val ctx = appContext
        val feeds = _feeds.value
        if (uin.isNotBlank() && ctx != null && feeds.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                SwrSnapshotManager.saveQZoneSnapshot(ctx, uin, feeds)
            }
        }
    }

    fun init(rt: AppRuntime?) {
        runtime = rt
        if (accountUin.isBlank() && rt?.currentAccountUin != null) {
            accountUin = rt.currentAccountUin
        }
    }

    private fun scheduleFeedRetry(reason: String) {
        // Disabled background auto-retry loop: do not auto-trigger loadFeeds which causes infinite spinning
        Log.d(TAG, "feed load error, awaiting user retry: reason=$reason")
    }

    private fun cancelFeedRetry() {
        synchronized(feedRetryLock) {
            feedRetryJob?.cancel()
            feedRetryJob = null
        }
    }

    /**
     * A feed refresh can report success before the first page has actually landed (slow
     * backend / cold cache). Rather than permanently showing 暂无动态, re-run the refresh a
     * bounded number of times. The counter is reset to 0 in [processFeeds] the moment real
     * feeds arrive, so this never loops once data exists.
     */
    private fun scheduleEmptyRefreshRetry() {
        synchronized(emptyRetryLock) {
            if (emptyRefreshAttempts >= MAX_EMPTY_REFRESH_RETRIES) {
                Log.d(TAG, "empty feed refresh retry budget exhausted; keeping empty state")
                _statusText.value = BaseApplication.getContext().getString(R.string.qzone_empty)
                _loading.value = false
                loaded = true
                return
            }
            if (emptyRetryJob?.isActive == true) return
            emptyRefreshAttempts++
            val attempt = emptyRefreshAttempts
            _statusText.value = BaseApplication.getContext().getString(R.string.qzone_loading_posts)
            _loading.value = true
            emptyRetryJob = viewModelScope.launch(Dispatchers.IO) {
                delay(EMPTY_REFRESH_RETRY_DELAY_MS)
                synchronized(emptyRetryLock) { emptyRetryJob = null }
                if (_feeds.value.isEmpty()) {
                    Log.d(TAG, "retrying empty feed refresh, attempt=$attempt")
                    loadFeeds(forceRefresh = true)
                }
            }
        }
    }

    private fun cancelEmptyRefreshRetry() {
        synchronized(emptyRetryLock) {
            emptyRetryJob?.cancel()
            emptyRetryJob = null
        }
    }

    fun isLoadingMore(): Boolean = loadingMore

    fun hasMoreData(): Boolean = !_noMoreData.value

    fun resetNoMoreData() {
        _noMoreData.value = false
    }

    fun publishText(text: String) {
        val ctx = appContext ?: BaseApplication.getContext()
        if (_publishState.value is PublishState.Publishing) return
        val content = text.trim()
        if (content.isBlank()) {
            _operationStatus.value = ctx.getString(R.string.qzone_content_required)
            _publishState.value = PublishState.Failed(ctx.getString(R.string.qzone_content_required))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _operationStatus.value = ctx.getString(R.string.qzone_publishing)
            _publishState.value = PublishState.Publishing
            qZoneWriteRepository.publishText(content).onSuccess {
                _operationStatus.value = ctx.getString(R.string.qzone_published)
                _publishState.value = PublishState.Succeeded
                delay(1200)
                loadFeeds(forceRefresh = true)
            }.onFailure { error ->
                Log.e(TAG, "publishText failed", error)
                val message = error.message ?: ctx.getString(R.string.qzone_unknown_error)
                _operationStatus.value = ctx.getString(R.string.qzone_publish_error, message)
                _publishState.value = PublishState.Failed(message)
            }
        }
    }

    fun publishImages(context: Context, text: String, uris: List<Uri>) {
        val ctx = context
        if (_publishState.value is PublishState.Publishing) return
        val content = text.trim()
        if (content.isBlank() && uris.isEmpty()) {
            _operationStatus.value = ctx.getString(R.string.qzone_content_required)
            _publishState.value = PublishState.Failed(ctx.getString(R.string.qzone_content_required))
            return
        }
        if (uris.isEmpty()) {
            publishText(content)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _operationStatus.value = ctx.getString(R.string.qzone_preparing_image)
            _publishState.value = PublishState.Publishing
            qZoneWriteRepository.publishImages(context, content, uris).onSuccess {
                _operationStatus.value = ctx.getString(R.string.qzone_published)
                _publishState.value = PublishState.Succeeded
                delay(2500)
                loadFeeds(forceRefresh = true)
            }.onFailure { error ->
                Log.e(TAG, "publishImages failed", error)
                val message = error.message ?: ctx.getString(R.string.qzone_unknown_error)
                _operationStatus.value = ctx.getString(R.string.qzone_image_error, message)
                _publishState.value = PublishState.Failed(message)
            }
        }
    }

    fun clearPublishState() {
        _publishState.value = PublishState.Idle
    }

    fun filterByUser(uin: String, nick: String) {
        _userFilter.value = Pair(uin, nick)
    }

    fun clearUserFilter() {
        _userFilter.value = null
    }

    fun canDeleteFeed(feed: FeedItem): Boolean =
        feed.uin.toLongOrNull() == UinUtils.b()

    fun clearDeleteState() {
        _deleteState.value = DeleteState.Idle
    }

    fun deleteFeed(feedId: String) {
        val ctx = appContext ?: BaseApplication.getContext()
        if (_deleteState.value is DeleteState.Submitting || _deleteState.value is DeleteState.Refreshing) {
            return
        }
        val data = synchronized(feedDataById) { feedDataById[feedId] }
        if (data == null) {
            _operationStatus.value = ctx.getString(R.string.qzone_data_not_ready)
            _deleteState.value = DeleteState.Failed(ctx.getString(R.string.qzone_data_not_ready))
            return
        }
        val authorUin = runCatching { data.cellUserInfo?.user?.uin?.toString() }
            .getOrNull()
            ?.toLongOrNull()
            ?: runCatching { data.owner_uin.toString().toLongOrNull() }.getOrNull()
        if (authorUin == null || authorUin != UinUtils.b()) {
            _operationStatus.value = ctx.getString(R.string.qzone_cannot_delete_other)
            _deleteState.value = DeleteState.Failed(ctx.getString(R.string.qzone_cannot_delete_other))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _operationStatus.value = ctx.getString(R.string.qzone_delete_submitting)
            _deleteState.value = DeleteState.Submitting
            qZoneWriteRepository.deleteFeed(data).onSuccess {
                _operationStatus.value = ctx.getString(R.string.qzone_delete_refreshing)
                _deleteState.value = DeleteState.Refreshing
                delay(1500)
                loadFeeds(forceRefresh = true)
                var remainingChecks = 24
                while (_loading.value && remainingChecks-- > 0) {
                    delay(250)
                }
                if (_feeds.value.none { it.feedId == feedId }) {
                    _operationStatus.value = ctx.getString(R.string.qzone_deleted)
                    _deleteState.value = DeleteState.Confirmed
                } else {
                    _operationStatus.value = ctx.getString(R.string.qzone_delete_not_confirmed)
                    _deleteState.value = DeleteState.Unconfirmed
                }
            }.onFailure { error ->
                Log.e(TAG, "deleteFeed failed", error)
                val message = error.message ?: ctx.getString(R.string.qzone_unknown_error)
                _operationStatus.value = ctx.getString(R.string.qzone_delete_failed, message)
                _deleteState.value = DeleteState.Failed(message)
            }
        }
    }

    fun saveImage(context: Context, sourceUrl: String) {
        val ctx = context
        viewModelScope.launch(Dispatchers.IO) {
            _operationStatus.value = ctx.getString(R.string.qzone_save_image_progress)
            qZoneMediaRepository.saveImage(context, sourceUrl).onSuccess {
                _operationStatus.value = ctx.getString(R.string.qzone_image_saved)
            }.onFailure { error ->
                _operationStatus.value = ctx.getString(R.string.qzone_save_image_failed, error.message ?: ctx.getString(R.string.qzone_unknown_error))
            }
        }
    }

    fun prepareCommentReply(feedId: String, comment: FeedComment): Boolean {
        val ctx = appContext ?: BaseApplication.getContext()
        if (comment.id.isBlank() || comment.authorUin.toLongOrNull() == null) {
            _operationStatus.value = ctx.getString(R.string.qzone_reply_unavailable)
            return false
        }
        _commentReplyTarget.value = CommentReplyTarget(
            feedId = feedId,
            commentId = comment.id,
            targetUin = comment.authorUin,
            targetName = comment.author,
        )
        return true
    }

    fun clearCommentReplyTarget() {
        _commentReplyTarget.value = null
    }

    fun clearCommentSendState() {
        _commentSendState.value = CommentSendState.Idle
    }

    fun comment(feedId: String, text: String, replyTarget: CommentReplyTarget? = null) {
        val ctx = appContext ?: BaseApplication.getContext()
        if (_commentSendState.value is CommentSendState.Sending) return
        val content = text.trim()
        if (content.isBlank()) {
            _operationStatus.value = ctx.getString(R.string.qzone_comment_required)
            _commentSendState.value = CommentSendState.Failed(ctx.getString(R.string.qzone_comment_required))
            return
        }
        val data = synchronized(feedDataById) { feedDataById[feedId] }
        if (data == null) {
            _operationStatus.value = ctx.getString(R.string.qzone_data_not_ready)
            _commentSendState.value = CommentSendState.Failed(ctx.getString(R.string.qzone_data_not_ready))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val target = replyTarget?.takeIf { it.feedId == feedId }
            _operationStatus.value = if (target == null) ctx.getString(R.string.qzone_sending_comment) else ctx.getString(R.string.qzone_replying, target.targetName)
            _commentSendState.value = CommentSendState.Sending
            val result = if (target == null) {
                qZoneWriteRepository.comment(data, content)
            } else {
                qZoneWriteRepository.reply(
                    data = data,
                    commentId = target.commentId,
                    targetUin = target.targetUin.toLongOrNull() ?: 0L,
                    targetNick = target.targetName,
                    content = content,
                )
            }
            result.onSuccess {
                _feeds.value = _feeds.value.map { item ->
                    if (item.feedId == feedId) {
                        if (target == null) item.copy(
                            commentCount = item.commentCount + 1,
                            comments = item.comments + FeedComment(
                                id = "local:${UUID.randomUUID()}",
                                authorUin = "",
                                author = ctx.getString(R.string.qzone_me),
                                text = content,
                            ),
                        ) else item.copy(
                            commentCount = item.commentCount + 1,
                            comments = item.comments.map { comment ->
                                if (comment.id == target.commentId) {
                                    comment.copy(replies = comment.replies + FeedReply(ctx.getString(R.string.qzone_me), content))
                                } else comment
                            },
                        )
                    } else item
                }
                _commentReplyTarget.value = null
                _operationStatus.value = if (target == null) ctx.getString(R.string.qzone_comment_sent) else ctx.getString(R.string.qzone_reply_sent)
                _commentSendState.value = CommentSendState.Succeeded
                delay(1200)
                loadFeeds(forceRefresh = true)
            }.onFailure { error ->
                Log.e(TAG, "comment failed", error)
                val message = error.message ?: ctx.getString(R.string.qzone_unknown_error)
                _operationStatus.value = ctx.getString(R.string.qzone_comment_failed, message)
                _commentSendState.value = CommentSendState.Failed(message)
            }
        }
    }

    fun toggleLike(feedId: String) {
        val ctx = appContext ?: BaseApplication.getContext()
        val data = synchronized(feedDataById) { feedDataById[feedId] }
        val like = data?.likeInfo
        if (data == null || like == null) {
            _operationStatus.value = ctx.getString(R.string.qzone_data_not_ready)
            return
        }
        val oldLiked = like.isLiked
        val newLiked = !oldLiked
        val oldCount = like.likeNum
        like.isLiked = newLiked
        like.likeNum = (oldCount + if (newLiked) 1 else -1).coerceAtLeast(0)
        _feeds.value = _feeds.value.map { item ->
            if (item.feedId == feedId) item.copy(
                isLiked = newLiked,
                likeCount = like.likeNum
            ) else item
        }
        viewModelScope.launch(Dispatchers.IO) {
            _operationStatus.value = if (newLiked) ctx.getString(R.string.qzone_liking) else ctx.getString(R.string.qzone_unliking)
            qZoneWriteRepository.updateLike(data, newLiked).onSuccess {
                _operationStatus.value = if (newLiked) ctx.getString(R.string.qzone_liked) else ctx.getString(R.string.qzone_unliked)
            }.onFailure { error ->
                like.isLiked = oldLiked
                like.likeNum = oldCount
                _feeds.value = _feeds.value.map { item ->
                    if (item.feedId == feedId) item.copy(
                        isLiked = oldLiked,
                        likeCount = oldCount
                    ) else item
                }
                Log.e(TAG, "toggleLike failed", error)
                _operationStatus.value = ctx.getString(R.string.qzone_like_failed, error.message ?: ctx.getString(R.string.qzone_unknown_error))
            }
        }
    }

    fun loadMore() {
        if (loadingMore || _noMoreData.value) return
        if (System.currentTimeMillis() - lastLoadMoreTime < 3000) return
        loadingMore = true
        _loadingMore.value = true
        _loadMoreError.value = null
        lastLoadMoreTime = System.currentTimeMillis()
        loadMoreStartTime = System.currentTimeMillis()
        Log.d(TAG, "loadMore via svc.n()")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prevSize = _feeds.value.size
                val newSize = qZoneFeedRepository.loadMore(prevSize, ::processFeeds) ?: run {
                    // Feed service not ready yet — a normal cold-start race. The original
                    // implementation ignored this silently; surfacing it as an error made
                    // ordinary launches show a spurious "加载更多失败".
                    Log.w(TAG, "loadMore ignored: feed service unavailable")
                    return@launch
                }
                val elapsed = System.currentTimeMillis() - loadMoreStartTime
                if (elapsed < 500) Thread.sleep(500 - elapsed)
                Log.d(TAG, "loadMore done: prev=$prevSize, now=$newSize")
                if (newSize > prevSize) {
                    Log.d(TAG, "loadMore received more feeds: prev=$prevSize, now=$newSize")
                } else {
                    // The feed backend exposes no terminal "end of list" signal: a page
                    // with no new items only means nothing arrived within the poll window.
                    // Keep pagination retryable (do NOT flip _noMoreData) so a slow page
                    // does not permanently stop further loading.
                    Log.d(TAG, "loadMore produced no new page; keeping pagination retryable")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "loadMore error", e)
            } finally {
                loadingMore = false
                _loadingMore.value = false
            }
        }
    }

    fun loadFeeds(forceRefresh: Boolean = false) {
        val generation: Long
        synchronized(feedLoadLock) {
            if (loaded && !forceRefresh) return
            activeFeedLoad?.cancel()
            generation = ++feedLoadGeneration
            loaded = false
            activeFeedLoad = null
        }
        if (forceRefresh) cancelFeedRetry()
        cancelEmptyRefreshRetry()
        _noMoreData.value = false
        _feedError.value = null
        _loading.value = true
        _statusText.value = BaseApplication.getContext().getString(R.string.qzone_loading_posts)

        val job = viewModelScope.launch(Dispatchers.IO) {
            try {
                when (val result = qZoneFeedRepository.refresh(
                    isCurrent = { isCurrentFeedLoad(generation) },
                    onFeeds = ::processFeeds,
                )) {
                    QZoneFeedRepository.RefreshResult.Success -> {
                        val hasFeeds = _feeds.value.isNotEmpty()
                        if (hasFeeds) {
                            finishFeedLoad(generation, success = true)
                            cancelFeedRetry()
                            cancelEmptyRefreshRetry()
                        } else {
                            cancelFeedRetry()
                            cancelEmptyRefreshRetry()
                            _statusText.value = BaseApplication.getContext().getString(R.string.qzone_empty)
                            finishFeedLoad(generation, success = true, preserveStatus = true)
                        }
                    }
                    QZoneFeedRepository.RefreshResult.Cancelled -> {
                        finishFeedLoad(generation, success = false, preserveStatus = true)
                    }
                    is QZoneFeedRepository.RefreshResult.Unavailable -> {
                        _statusText.value = result.reason
                        _feedError.value = result.reason
                        finishFeedLoad(generation, success = false, preserveStatus = true)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "loadFeeds error", e)
                val msg = BaseApplication.getContext().getString(R.string.qzone_load_failed) +
                    BaseApplication.getContext().getString(R.string.qzone_error_separator) +
                    (e.message ?: BaseApplication.getContext().getString(R.string.qzone_network_timeout))
                _statusText.value = msg
                _feedError.value = msg
                finishFeedLoad(generation, success = false, preserveStatus = true)
            } finally {
                if (isCurrentFeedLoad(generation)) {
                    _loading.value = false
                }
                synchronized(feedLoadLock) {
                    if (feedLoadGeneration == generation) activeFeedLoad = null
                }
            }
        }
        synchronized(feedLoadLock) {
            if (feedLoadGeneration == generation) activeFeedLoad = job
        }
    }

    private fun processFeeds(list: List<BusinessFeedData>, finishLoading: Boolean = true) {
        if (list.isEmpty()) return
        val currentFingerprint = feedFingerprint(list)
        if (currentFingerprint == lastSubmittedFingerprint) {
            if (finishLoading) _loading.value = false
            return
        }
        synchronized(feedDataById) {
            list.forEach { data ->
                val id = runCatching { data.cellIdInfo?.cellId }.getOrNull().orEmpty()
                if (id.isNotBlank()) feedDataById[id] = data
            }
        }
        val items = list.mapNotNull { data ->
            try {
                val user = data.cellUserInfo?.user
                val uin = user?.uin?.toString()
                    ?: data.cellFeedCommInfo?.ugckey?.split("_")?.firstOrNull()
                    ?: "0"
                val nick = user?.nickName ?: BaseApplication.getContext().getString(R.string.qzone_default_user)
                val summaryObj = runCatching { data.getCellSummaryV2() }.getOrNull()
                val summary = summaryObj?.summary ?: ""
                val title = runCatching { data.cellTitleInfo?.title }.getOrNull() ?: ""
                val content = summary.ifEmpty { title }
                val original = runCatching { data.originalInfo }.getOrNull()
                val forward = if (original != null || data.isForwardFeedData) {
                    val originalSummary =
                        runCatching { original?.cellSummaryV2?.summary }.getOrNull().orEmpty()
                    val originalTitle =
                        runCatching { original?.cellTitleInfo?.title }.getOrNull().orEmpty()
                    ForwardInfo(
                        author = runCatching { original?.user?.nickName }.getOrNull().orEmpty(),
                        content = originalSummary.ifEmpty { originalTitle },
                        isUnavailable = original == null || data.isOriginalEmpty,
                    )
                } else {
                    null
                }
                // The Watch client renders a repost's media from originalInfo, not the reposter's shell.
                val mediaSource = original ?: data
                val picsRaw = mediaSource.cellPictureInfo?.pics ?: emptyList()
                val pics = picsRaw.mapNotNull { pic ->
                    pic.currentUrl?.url
                        ?: pic.bigUrl?.url
                        ?: pic.originUrl?.url
                }
                val videoUrl = mediaSource.cellVideoInfo?.videoUrl?.url?.takeIf { it.isNotBlank() }
                // debug: dump all fields for ALL feeds
                if (list.indexOf(data) < list.size) {
                    Log.d(
                        TAG,
                        "feed[${list.indexOf(data)}] feedType=${data.feedType} owner_uin=${data.owner_uin}"
                    )
                    Log.d(
                        TAG,
                        "  nick=$nick, content='$content', summary='$summary', title='$title'"
                    )
                    Log.d(TAG, "  pics=${pics.size}")
                    if (data.feedType != 4097 || content.isNotBlank()) {
                        Log.d(TAG, "  DEEP PROBE: ${probeStrings(data)}")
                    }
                }
                val likes = data.cellLikeInfo
                val comments = data.cellCommentInfo
                FeedItem(
                    feedId = data.cellIdInfo?.cellId ?: "",
                    uin = uin,
                    nick = nick,
                    content = content,
                    forward = forward,
                    time = data.cellFeedCommInfo?.time ?: 0L,
                    displayTime = data.cellFeedCommInfo?.cacheTimeString ?: "",
                    picUrls = pics,
                    videoUrl = videoUrl,
                    likeCount = likes?.likeNum ?: 0,
                    commentCount = comments?.c?.size ?: 0,
                    isLiked = likes?.isLiked ?: false,
                    comments = comments?.c.orEmpty().map { comment ->
                        FeedComment(
                            id = comment.commentid.orEmpty(),
                            authorUin = comment.user?.uin?.toString().orEmpty(),
                            author = comment.user?.nickName?.takeIf { it.isNotBlank() } ?: BaseApplication.getContext().getString(R.string.qzone_default_user),
                            text = comment.comment.orEmpty(),
                            replies = comment.replies.orEmpty().map { reply ->
                                FeedReply(
                                    author = reply.user?.nickName?.takeIf { it.isNotBlank() }
                                        ?: BaseApplication.getContext().getString(R.string.qzone_default_user),
                                    text = reply.content.orEmpty(),
                                )
                            },
                        )
                    },
                )
            } catch (e: Exception) {
                Log.e(TAG, "processFeed error", e)
                null
            }
        }
        val distinctItems =
            items.distinctBy { it.feedId.ifBlank { "${it.uin}:${it.time}:${it.content}" } }
        if (distinctItems.isNotEmpty()) {
            lastSubmittedFingerprint = currentFingerprint
            val currentList = _feeds.value
            if (currentList.isEmpty() || !areFeedListsEqual(currentList, distinctItems)) {
                _feeds.value = distinctItems
            } else {
                Log.d(TAG, "processFeeds: content identical to current feeds (${distinctItems.size}), skipping state emission to prevent reload flicker")
            }
            // Real feeds arrived (initial load, retry, or late observer event) — the
            // empty-refresh retry budget no longer applies.
            synchronized(emptyRetryLock) { emptyRefreshAttempts = 0 }
            persistQZoneSnapshot()
        }
        _statusText.value = if (distinctItems.isEmpty()) BaseApplication.getContext().getString(R.string.qzone_empty) else ""
        if (finishLoading) _loading.value = false
        Log.d(TAG, "processed ${distinctItems.size} feeds")
    }

    private fun finishFeedLoad(
        generation: Long,
        success: Boolean,
        preserveStatus: Boolean = false,
    ) {
        if (!isCurrentFeedLoad(generation)) return
        _loading.value = false
        synchronized(feedLoadLock) {
            if (feedLoadGeneration == generation) loaded = success
        }
        if (!success && _feeds.value.isEmpty() && !preserveStatus && _statusText.value.isBlank()) {
            _statusText.value = BaseApplication.getContext().getString(R.string.qzone_load_failed)
        }
    }

    private fun isCurrentFeedLoad(generation: Long): Boolean = synchronized(feedLoadLock) {
        feedLoadGeneration == generation
    }

    private fun areFeedListsEqual(old: List<FeedItem>, new: List<FeedItem>): Boolean {
        if (old === new) return true
        if (old.size != new.size) return false
        for (i in old.indices) {
            val o = old[i]
            val n = new[i]
            if (o.feedId != n.feedId ||
                o.uin != n.uin ||
                o.nick != n.nick ||
                o.content != n.content ||
                o.time != n.time ||
                o.likeCount != n.likeCount ||
                o.commentCount != n.commentCount ||
                o.isLiked != n.isLiked ||
                o.picUrls != n.picUrls ||
                o.videoUrl != n.videoUrl ||
                o.forward != n.forward
            ) {
                return false
            }
        }
        return true
    }

    private fun feedFingerprint(list: List<BusinessFeedData>): String =
        list.joinToString("|") { data ->
            val id = runCatching { data.cellIdInfo?.cellId }.getOrNull().orEmpty()
            val time = runCatching { data.cellFeedCommInfo?.time }.getOrNull() ?: 0L
            val summary = runCatching { data.getCellSummaryV2()?.summary }.getOrNull().orEmpty()
            val title = runCatching { data.cellTitleInfo?.title }.getOrNull().orEmpty()
            val nick = runCatching { data.cellUserInfo?.user?.nickName }.getOrNull().orEmpty()
            val likes = runCatching { data.cellLikeInfo?.likeNum }.getOrNull() ?: 0
            val comments = runCatching {
                data.cellCommentInfo?.c.orEmpty().joinToString(",") { comment ->
                    "${comment.commentid}:${comment.user?.uin}:${comment.comment}:${comment.replies?.size ?: 0}"
                }
            }.getOrNull().orEmpty()
            val pictures = runCatching {
                data.cellPictureInfo?.pics.orEmpty().joinToString(",") {
                    it.currentUrl?.url ?: it.bigUrl?.url ?: it.originUrl?.url.orEmpty()
                }
            }.getOrNull().orEmpty()
            val video = runCatching { data.cellVideoInfo?.videoUrl?.url }.getOrNull().orEmpty()
            val original = runCatching {
                data.originalInfo?.let { originalData ->
                    "${originalData.cellUserInfo?.user?.nickName}:${originalData.getCellSummaryV2()?.summary}:${originalData.cellTitleInfo?.title}"
                }
            }.getOrNull().orEmpty()
            "$id:$time:$nick:$summary:$title:$likes:$comments:$pictures:$video:$original"
        }

    private fun probeStrings(obj: Any?, depth: Int = 0): String {
        if (obj == null || depth > 2) return ""
        val results = mutableListOf<String>()
        try {
            for (field in obj.javaClass.declaredFields) {
                if (field.name == "Companion" || field.name == "INSTANCE" || field.name.contains("$")) continue
                field.isAccessible = true
                val v = runCatching { field.get(obj) }.getOrNull() ?: continue
                when (v) {
                    is String -> if (v.isNotBlank() && v.length > 2) results.add(
                        "${field.name}='${
                            v.take(
                                100
                            )
                        }'"
                    )

                    is Number -> if (v.toLong() != 0L) results.add("${field.name}=$v")
                    is Collection<*> -> {
                        if (v.isNotEmpty()) {
                            results.add("${field.name}[${v.size}]")
                            v.forEachIndexed { i, item ->
                                if (item != null && i < 2) {
                                    val sub = probeStrings(item, depth + 1)
                                    if (sub.isNotBlank()) results.add("  [$i]: $sub")
                                }
                            }
                        }
                    }

                    else -> {
                        if (depth < 2) {
                            val sub = probeStrings(v, depth + 1)
                            if (sub.isNotBlank()) results.add("${field.name}{$sub}")
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return results.joinToString("; ")
    }

    fun avatarUrl(uin: String): String = "$AVATAR_BASE$uin"

    override fun onCleared() {
        cancelFeedRetry()
        cancelEmptyRefreshRetry()
        qZoneFeedRepository.close()
        super.onCleared()
    }
}
