package rj.qmce.lite.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import rj.qmce.lite.R
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppCard
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import coil3.compose.AsyncImage
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.data.reporting.OfficialReportTargetBox
import rj.qmce.lite.ui.components.AvatarUtils
import rj.qmce.lite.ui.components.NetworkErrorBannerCard
import rj.qmce.lite.viewmodel.QZoneViewModel
import rj.qmce.lite.util.TimeUtils

@Composable
fun QZoneScreen(
    vm: QZoneViewModel,
    uin: String = "",
    onOpenComposer: () -> Unit,
    onOpenDetail: (QZoneViewModel.FeedItem) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val feeds by vm.feeds.collectAsState()
    val statusText by vm.statusText.collectAsState()
    val loading by vm.loading.collectAsState()
    val feedError by vm.feedError.collectAsState()
    val isLoadingMore by vm.loadingMoreFlow.collectAsState()
    val loadMoreError by vm.loadMoreError.collectAsState()
    val noMoreData by vm.noMoreData.collectAsState()
    val operationStatus by vm.operationStatus.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val isFeedError = feedError != null
    val userFilter by vm.userFilter.collectAsState()
    val displayedFeeds = remember(feeds, userFilter) {
        val filter = userFilter
        if (filter == null) feeds else feeds.filter { it.uin == filter.first }
    }
    var activeGallery by remember { mutableStateOf<List<ViewerMedia>>(emptyList()) }
    var activeGalleryIndex by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    LaunchedEffect(uin) {
        if (uin.isNotBlank()) {
            vm.attachAccount(context, uin)
        }
    }

    LaunchedEffect(listState.canScrollForward, feeds.isNotEmpty(), loading, isLoadingMore) {
        if (!listState.canScrollForward && feeds.isNotEmpty() && !loading && !isLoadingMore && vm.hasMoreData()) {
            vm.loadMore()
        }
    }

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding,
        ) {
            item(key = "qzone-compose") {
                OfficialReportTargetBox(
                    key = "qzone-compose",
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    elementId = OfficialReportBridge.ElementIds.RELEASE_DYNAMIC,
                ) { reportTarget ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Button(
                            onClick = {
                                OfficialReportBridge.reportElementClick(
                                    target = reportTarget,
                                    elementId = OfficialReportBridge.ElementIds.RELEASE_DYNAMIC,
                                )
                                onOpenComposer()
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            modifier = Modifier.size(width = 56.dp, height = 48.dp),
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = stringResource(R.string.qzone_publish),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (feeds.isNotEmpty() && isFeedError) {
                item(key = "qzone-error-banner") {
                    NetworkErrorBannerCard(
                        message = feedError ?: statusText.ifBlank { context.getString(R.string.qzone_refresh_failed) },
                        onRetry = { vm.loadFeeds(forceRefresh = true) },
                        modifier = Modifier.transformedHeight(this, transformationSpec),
                    )
                }
            } else if (feeds.isEmpty() && isFeedError) {
                item(key = "qzone-retry-feed") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Button(
                            onClick = { vm.loadFeeds(forceRefresh = true) },
                            enabled = !loading,
                            transformation = SurfaceTransformation(transformationSpec),
                        ) {
                            Text(if (loading) stringResource(R.string.qzone_retrying) else stringResource(R.string.qzone_retry))
                        }
                    }
                }
            } else if (feeds.isEmpty() && !loading && statusText == context.getString(R.string.qzone_empty)) {
                item(key = "qzone-retry-feed") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Button(
                            onClick = { vm.loadFeeds(forceRefresh = true) },
                            enabled = !loading,
                            transformation = SurfaceTransformation(transformationSpec),
                        ) {
                            Text(if (loading) stringResource(R.string.qzone_retrying) else stringResource(R.string.qzone_retry))
                        }
                    }
                }
            }
            if (!isFeedError && statusText.isNotEmpty() && statusText != context.getString(R.string.qzone_empty)) {
                item(key = "qzone-status") {
                    QZoneListNotice(
                        statusText,
                        scheme.outline,
                        transformationSpec,
                    )
                }
            }
            if (operationStatus.isNotEmpty()) {
                item(key = "qzone-operation") {
                    QZoneListNotice(operationStatus, scheme.primary, transformationSpec)
                }
            }
            when {
                loading && feeds.isEmpty() -> {
                    item(key = "qzone-initial-loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }
                }

                feeds.isEmpty() && !isFeedError -> {
                    item(key = "qzone-empty") {
                        QZoneListNotice(
                            stringResource(R.string.qzone_empty),
                            scheme.outline,
                            transformationSpec,
                            verticalPadding = 16.dp
                        )
                    }
                }

                displayedFeeds.isNotEmpty() -> {
                    if (userFilter != null) {
                        item(key = "qzone-user-filter") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec)
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.qzone_friend_posts, userFilter?.second.orEmpty()),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.primary,
                                )
                                CompactButton(
                                    onClick = { vm.clearUserFilter() },
                                    colors = ButtonDefaults.filledTonalButtonColors(),
                                     label = { Text(stringResource(R.string.qzone_all_posts)) },
                                )
                            }
                        }
                    }
                    displayedFeeds.forEach { feed ->
                        item(key = "feed:${feed.feedId}") {
                            OfficialReportTargetBox(
                                key = "qzone-feed:${feed.feedId}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec),
                                elementId = OfficialReportBridge.ElementIds.DYNAMIC_ENTRY,
                                params = mapOf(
                                    "dynamic_id" to feed.feedId,
                                    "touin" to feed.uin,
                                ),
                                reuseIdentifier = OfficialReportBridge.ElementIds.dynamicEntryReuse(
                                    feed.feedId,
                                ),
                                reportAllExposures = true,
                            ) { reportTarget ->
                                FeedPreviewCard(
                                    feed = feed,
                                    avatarUrl = vm.avatarUrl(feed.uin),
                                    onOpenDetail = {
                                        OfficialReportBridge.reportElementClick(
                                            target = reportTarget,
                                            elementId = OfficialReportBridge.ElementIds.DYNAMIC_ENTRY,
                                            params = mapOf(
                                                "dynamic_id" to feed.feedId,
                                                "touin" to feed.uin,
                                            ),
                                            reuseIdentifier = OfficialReportBridge.ElementIds.dynamicEntryReuse(
                                                feed.feedId,
                                            ),
                                        )
                                        onOpenDetail(feed)
                                    },
                                    onOpenMedia = { imageIndex ->
                                        activeGallery = feed.picUrls.mapIndexed { i, picUrl ->
                                            ViewerMedia("qzone:${feed.feedId}:$i", picUrl, context.getString(R.string.qzone_image))
                                        }
                                        activeGalleryIndex = imageIndex
                                    },
                                    onOpenAuthorSpace = {
                                        vm.filterByUser(feed.uin, feed.nick)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    transformation = SurfaceTransformation(transformationSpec),
                                )
                            }
                        }
                    }
                }
            }
            if (isLoadingMore) {
                item(key = "qzone-loading-more") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.qzone_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.outline
                        )
                    }
                }
            } else if (loadMoreError != null) {
                item(key = "qzone-load-more-error") {
                    QZoneListNotice(loadMoreError.orEmpty(), scheme.error, transformationSpec)
                }
                item(key = "qzone-retry-load-more") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CompactButton(
                            onClick = vm::loadMore,
                            transformation = SurfaceTransformation(transformationSpec),
                            label = { Text(stringResource(R.string.qzone_retry_load)) },
                        )
                    }
                }
            } else if (feeds.isNotEmpty() && noMoreData) {
                item(key = "qzone-end") {
                    QZoneListNotice(
                        stringResource(R.string.qzone_end),
                        scheme.outline,
                        transformationSpec,
                        verticalPadding = 8.dp
                    )
                }
            }
        }
    }

    if (activeGallery.isNotEmpty()) {
        FullscreenMediaGallery(
            media = activeGallery,
            initialPage = activeGalleryIndex,
            onDismiss = { activeGallery = emptyList<ViewerMedia>() },
        )
    }
}

@Composable
private fun TransformingLazyColumnItemScope.QZoneListNotice(
    text: String,
    color: Color,
    transformationSpec: TransformationSpec,
    verticalPadding: Dp = 4.dp,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, transformationSpec)
            .padding(horizontal = 12.dp, vertical = verticalPadding),
    )
}

@Composable
private fun FeedPreviewCard(
    feed: QZoneViewModel.FeedItem,
    avatarUrl: String,
    onOpenDetail: () -> Unit,
    onOpenMedia: (Int) -> Unit = {},
    onOpenAuthorSpace: () -> Unit = {},
    modifier: Modifier,
    transformation: SurfaceTransformation,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val formattedTime = remember(
        feed.displayTime,
        feed.time
    ) { feed.displayTime.ifBlank { TimeUtils.formatMonthDayHourMinute(feed.time) } }
    val timeText = formattedTime.ifBlank { stringResource(R.string.qzone_just_now) }
    AppCard(
        onClick = onOpenDetail,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp),
        transformation = transformation,
        appImage = {
            Box(
                modifier = Modifier
                    .size(CardDefaults.AppImageSize)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable { onOpenAuthorSpace() },
                contentAlignment = Alignment.Center,
            ) {
                val avatarRequest = remember(avatarUrl) {
                    AvatarUtils.buildAvatarImageRequest(context, avatarUrl)
                }
                AsyncImage(
                    model = avatarRequest,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        },
        appName = { Text(feed.nick, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        time = { Text(timeText) },
        title = {
            Text(
                feed.content.ifBlank { androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_no_text) },
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            feed.forward?.let {
                Spacer(Modifier.height(6.dp))
                ForwardFeedContent(it, hasMedia = feed.picUrls.isNotEmpty())
            }
            if (feed.picUrls.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    feed.picUrls.take(3).forEachIndexed { index, url ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(scheme.surfaceContainerHigh)
                                .clickable { onOpenMedia(index) }
                        ) {
                            val feedImageRequest = remember(url) {
                                AvatarUtils.buildFeedImageRequest(context, url)
                            }
                            AsyncImage(
                                model = feedImageRequest,
                                contentDescription = androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_image),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                    if (feed.picUrls.size > 3) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(scheme.surfaceContainerHigh)
                                .clickable { onOpenMedia(3) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "+${feed.picUrls.size - 3}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.outline
                            )
                        }
                    }
                }
            }
            if (feed.videoUrl != null) {
                Spacer(Modifier.height(6.dp))
                Text(androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_video_post), style = MaterialTheme.typography.bodySmall, color = scheme.primary)
            }
            Spacer(Modifier.height(7.dp))
            Text(
                androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_counts, feed.likeCount, feed.commentCount),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun feedTimeText(time: Long): String =
    TimeUtils.formatMonthDayHourMinute(time).ifBlank { stringResource(R.string.qzone_just_now) }

@Composable
internal fun ForwardFeedContent(
    forward: QZoneViewModel.ForwardInfo,
    hasMedia: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val author = forward.author.ifBlank { androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_original_author) }
    val body = when {
        forward.content.isNotBlank() -> forward.content
        forward.isUnavailable -> androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_original_unavailable)
        hasMedia -> androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_image_post)
        else -> androidx.compose.ui.res.stringResource(rj.qmce.lite.R.string.qzone_no_text)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = "@$author",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = scheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
