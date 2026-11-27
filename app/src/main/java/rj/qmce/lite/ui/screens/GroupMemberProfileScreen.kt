package rj.qmce.lite.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.runtime.Composable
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
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rj.qmce.lite.data.chat.GroupMemberRepository
import rj.qmce.lite.R
import rj.qmce.lite.data.media.MediaStoreSaver
import java.io.File
import java.util.Locale

@Composable
fun GroupMemberProfileScreen(
    groupCode: Long,
    member: GroupMemberRepository.Member,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val saveScope = rememberCoroutineScope()
    val saver = remember { MediaStoreSaver() }
    var avatarTarget by remember(member.entryIndex, member.uid, member.uin) {
        mutableStateOf<AvatarPreviewTarget?>(null)
    }
    val save = stringResource(R.string.group_info_save)
    val saving = stringResource(R.string.group_info_saving)
    val saved = stringResource(R.string.group_info_saved)
    val saveFailed = stringResource(R.string.group_info_save_failed)
    val unknown = stringResource(R.string.group_info_unknown)
    val qqLabel = stringResource(R.string.profile_qq)
    val uidLabel = stringResource(R.string.profile_uid)
    val cardLabel = stringResource(R.string.group_info_card)
    val unset = stringResource(R.string.group_info_unset)
    val nicknameLabel = stringResource(R.string.member_profile_nickname)
    val levelLabel = stringResource(R.string.member_profile_level)
    val groupCodeLabel = stringResource(R.string.member_profile_group_code)
    var saveLabel by remember { mutableStateOf(save) }
    val localAvatar = rj.qmce.lite.ui.components.AvatarUtils.resolveLocalAvatarFile(member.avatarPath)
    val avatarUrls = remember(member.uin) {
        member.uin.takeIf { it > 0L }?.let { uin ->
            listOf(
                "https://q1.qlogo.cn/g?b=qq&nk=$uin&s=100",
                "https://q2.qlogo.cn/headimg_dl?dst_uin=$uin&spec=100",
                "https://qlogo2.store.qq.com/qzone/$uin/$uin/100",
            )
        }.orEmpty()
    }
    val avatarModel: Any? = localAvatar ?: avatarUrls.firstOrNull()
    val avatarSource = localAvatar?.absolutePath ?: avatarUrls.firstOrNull()

    avatarTarget?.let { target ->
        FullscreenMediaViewer(
            media = target.media,
            onDismiss = {
                avatarTarget = null
                saveLabel = save
            },
            onSave = {
                if (saveLabel != saving) {
                    saveScope.launch {
                        saveLabel = saving
                        val result = withContext(Dispatchers.IO) {
                            saver.saveImage(context, target.source)
                        }
                        saveLabel = result.fold(
                            onSuccess = { saved },
                            onFailure = { saveFailed },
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
    val displayName = member.displayName.ifBlank { context.getString(R.string.group_info_members) }
    val avatarDescription = stringResource(R.string.profile_avatar, displayName)

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "member-profile-header:${member.entryIndex}") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = {
                        if (avatarModel != null && avatarSource != null) {
                            avatarTarget = AvatarPreviewTarget(
                                media = ViewerMedia(
                                    key = "group-member-avatar:${member.uid}:${member.uin}:${member.entryIndex}",
                                    model = avatarModel,
                                    description = avatarDescription,
                                ),
                                source = avatarSource,
                            )
                        }
                    },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                displayName.firstOrNull()?.toString() ?: "?",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (avatarModel != null) {
                                AsyncImage(
                                    model = avatarModel,
                                    contentDescription = avatarDescription,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            member.roleLabelForUi(context),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "member-profile-copy:${member.entryIndex}") {
                Button(
                    onClick = {
                        copyMemberValue(
                            context,
                            qqLabel,
                            member.uin.takeIf { it > 0L }?.toString() ?: member.uid,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                ) { Text(stringResource(R.string.member_profile_copy_qq)) }
            }
            memberProfileField(
                key = "member-profile-uin:${member.entryIndex}",
                label = qqLabel,
                value = member.uin.takeIf { it > 0L }?.toString() ?: unknown,
                transformationSpec = transformationSpec,
            )
            memberProfileField(
                key = "member-profile-uid:${member.entryIndex}",
                label = uidLabel,
                value = member.uid.ifBlank { unknown },
                transformationSpec = transformationSpec,
            )
            memberProfileField(
                key = "member-profile-card:${member.entryIndex}",
                label = cardLabel,
                value = member.cardName.ifBlank { unset },
                transformationSpec = transformationSpec,
            )
            memberProfileField(
                key = "member-profile-nick:${member.entryIndex}",
                label = nicknameLabel,
                value = member.nick.ifBlank { unknown },
                transformationSpec = transformationSpec,
            )
            member.memberLevel?.takeIf { it > 0 }?.let { level ->
                memberProfileField(
                    key = "member-profile-level:${member.entryIndex}",
                    label = levelLabel,
                    value = context.getString(R.string.member_profile_level_value, level),
                    transformationSpec = transformationSpec,
                )
            }
            memberProfileField(
                key = "member-profile-group:${member.entryIndex}",
                label = groupCodeLabel,
                value = groupCode.takeIf { it > 0L }?.toString() ?: unknown,
                transformationSpec = transformationSpec,
            )
        }
    }
}

private fun GroupMemberRepository.Member.roleLabelForUi(context: Context): String = context.getString(
    when (role.uppercase(Locale.ROOT)) {
        "OWNER" -> R.string.member_profile_owner
        "ADMIN" -> R.string.member_profile_admin
        "MEMBER" -> R.string.group_info_member
        "STRANGER" -> R.string.member_profile_stranger
        else -> R.string.group_info_members
    },
)

private fun copyMemberValue(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
}

private fun androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope.memberProfileField(
    transformationSpec: androidx.wear.compose.material3.lazy.TransformationSpec,
    key: String,
    label: String,
    value: String,
) {
    item(key = key) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .padding(horizontal = 16.dp, vertical = 5.dp),
        ) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
