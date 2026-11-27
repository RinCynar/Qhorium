package rj.qmce.lite.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.tencent.qqnt.kernelpublic.nativeinterface.MemberRole
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rj.qmce.lite.R
import rj.qmce.lite.data.media.MediaStoreSaver
import rj.qmce.lite.ui.wear.QmceListHeader
import rj.qmce.lite.viewmodel.GroupInfoState
import rj.qmce.lite.viewmodel.GroupInfoViewModel
import rj.qmce.lite.util.TimeUtils
import java.io.File
import java.util.Locale

@Composable
fun GroupInfoScreen(
    groupCode: Long,
    avatarPath: String,
    avatarUrl: String,
    vm: GroupInfoViewModel,
    onOpenMembers: () -> Unit,
    onOpenManagement: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val saveScope = rememberCoroutineScope()
    val mediaStoreSaver = remember { MediaStoreSaver() }
    var avatarTarget by remember(groupCode) { mutableStateOf<AvatarPreviewTarget?>(null) }
    val saveText = context.getString(R.string.group_info_save)
    val savingText = context.getString(R.string.group_info_saving)
    val avatarDescription = context.getString(R.string.group_info_avatar)
    var saveLabel by remember { mutableStateOf(saveText) }
    val localAvatar = avatarPath.removePrefix("file://")
        .takeIf { it.isNotBlank() }
        ?.let(::File)
        ?.takeIf(File::isFile)
    val avatarUrls = remember(groupCode, avatarUrl) {
        listOfNotNull(
            avatarUrl.takeIf { it.isNotBlank() },
            "https://p.qlogo.cn/gh/$groupCode/$groupCode/100",
        )
    }
    val avatarModel: Any? = localAvatar ?: avatarUrls.firstOrNull()
    val avatarSource = localAvatar?.absolutePath ?: avatarUrls.firstOrNull()

    LaunchedEffect(groupCode) {
        vm.load(groupCode)
    }

    avatarTarget?.let { target ->
        FullscreenMediaViewer(
            media = target.media,
            onDismiss = {
                avatarTarget = null
                saveLabel = saveText
            },
            onSave = {
                if (saveLabel != savingText) {
                    saveScope.launch {
                        saveLabel = savingText
                        val result = withContext(Dispatchers.IO) {
                            mediaStoreSaver.saveImage(context, target.source)
                        }
                        saveLabel = result.fold(
                            onSuccess = { context.getString(R.string.group_info_saved) },
                            onFailure = { context.getString(R.string.group_info_save_failed) },
                        )
                    }
                }
            },
            saveLabel = saveLabel,
        )
        return
    }

    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "group-info-refresh") {
                CompactButton(
                    onClick = { vm.load(groupCode, forceRefresh = true) },
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .padding(vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = context.getString(R.string.group_info_refresh))
                }
            }
            item(key = "group-info-header") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .then(
                                    if (avatarModel != null && avatarSource != null) {
                                        Modifier.clickable {
                                            avatarTarget = AvatarPreviewTarget(
                                                media = ViewerMedia(
                                                    key = "group-avatar:$groupCode",
                                                    model = avatarModel,
                                                    description = avatarDescription,
                                                ),
                                                source = avatarSource,
                                            )
                                        }
                                    } else Modifier,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                state.detail?.groupName?.firstOrNull()?.toString() ?: context.getString(R.string.group_info_fallback),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (avatarModel != null) {
                                AsyncImage(
                                    model = avatarModel,
                                    contentDescription = avatarDescription,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        Text(
                            state.detail?.groupName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.group_info_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            context.getString(R.string.group_info_code, groupCode),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "group-info-actions-header") {
                QmceListHeader(
                    text = context.getString(R.string.group_info_actions),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            item(key = "group-info-members") {
                Button(
                    onClick = onOpenMembers,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledVariantButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = { Icon(Icons.Default.Group, contentDescription = null) },
                ) { Text(context.getString(R.string.group_info_members)) }
            }
            if (state.detail?.cmdUinPrivilege == MemberRole.OWNER ||
                state.detail?.cmdUinPrivilege == MemberRole.ADMIN
            ) {
                item(key = "group-info-management") {
                    Button(
                        onClick = onOpenManagement,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                        icon = { Icon(Icons.Default.Group, contentDescription = null) },
                    ) { Text(context.getString(R.string.group_info_management)) }
                }
            }
            if (state.loading && state.detail == null) {
                item(key = "group-info-loading") {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(12.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            state.error?.let { error ->
                item(key = "group-info-error") {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            state.detail?.let { detail ->
                groupField(transformationSpec, context.getString(R.string.group_info_name), detail.groupName.orEmpty())
                groupField(transformationSpec, context.getString(R.string.group_info_card), detail.remarkName.orEmpty().ifBlank { context.getString(R.string.group_info_unset) })
                groupField(transformationSpec, context.getString(R.string.group_info_member), "${detail.memberNum}/${detail.maxMemberNum}")
                groupField(transformationSpec, context.getString(R.string.group_info_owner_uid), detail.ownerUid.orEmpty().ifBlank { context.getString(R.string.group_info_unknown) })
                groupField(
                    transformationSpec,
                    context.getString(R.string.group_info_privilege),
                    detail.cmdUinPrivilege?.name?.let { groupRoleLabel(context, it) } ?: context.getString(R.string.group_info_unknown),
                )
                groupField(transformationSpec, context.getString(R.string.group_info_mute), context.getString(if (detail.shutUpAllTimestamp > 0) R.string.group_info_enabled else R.string.group_info_disabled))
                if (detail.groupMemo.orEmpty().isNotBlank()) {
                    groupField(transformationSpec, context.getString(R.string.group_info_memo), detail.groupMemo.orEmpty())
                }
            }
            item(key = "group-bulletin-title") {
                QmceListHeader(
                    text = context.getString(R.string.group_info_bulletin),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            if (state.bulletinLoading && state.bulletins.isEmpty()) {
                item(key = "group-bulletin-loading") {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(12.dp),
                        strokeWidth = 2.dp,
                    )
                }
            } else if (state.bulletins.isEmpty()) {
                item(key = "group-bulletin-empty") {
                    Text(
                        state.bulletinError ?: context.getString(R.string.group_info_no_bulletin),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            } else {
                state.bulletins.forEach { bulletin ->
                    item(key = "group-bulletin:${bulletin.feedId}") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            transformation = SurfaceTransformation(transformationSpec),
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    context.getString(if (bulletin.pinned) R.string.group_info_pinned_bulletin else R.string.group_info_bulletin),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    bulletin.text.ifBlank { context.getString(R.string.group_info_empty_bulletin) },
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                                Text(
                                    bulletinTimeText(bulletin.createTime, context.getString(R.string.group_info_unknown_time)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun groupRoleLabel(context: android.content.Context, role: String): String = when (role.uppercase(Locale.ROOT)) {
    "OWNER" -> context.getString(R.string.group_info_owner)
    "ADMIN" -> context.getString(R.string.group_info_admin)
    "MEMBER" -> context.getString(R.string.group_info_member)
    "STRANGER" -> context.getString(R.string.group_info_stranger)
    else -> role
}

private fun androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope.groupField(
    transformationSpec: androidx.wear.compose.material3.lazy.TransformationSpec,
    label: String,
    value: String,
) {
    item(key = "group-field:$label") {
        GroupField(transformationSpec, label, value)
    }
}

@Composable
private fun androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope.GroupField(
    transformationSpec: androidx.wear.compose.material3.lazy.TransformationSpec,
    label: String,
    value: String,
) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .padding(horizontal = 16.dp, vertical = 5.dp),
        ) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Text(value.ifBlank { stringResource(R.string.group_info_unknown) }, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
}

private fun bulletinTimeText(seconds: Int, unknown: String): String = runCatching {
    TimeUtils.formatMonthDayHourMinute(seconds.toLong()).ifBlank { unknown }
}.getOrDefault(unknown)
