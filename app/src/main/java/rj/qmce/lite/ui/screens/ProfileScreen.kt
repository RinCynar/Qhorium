package rj.qmce.lite.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.ClipData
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
import androidx.compose.material.icons.automirrored.filled.Message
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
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
import rj.qmce.lite.data.media.MediaStoreSaver
import rj.qmce.lite.R
import rj.qmce.lite.viewmodel.ContactsViewModel
import java.io.File

@Composable
fun ProfileScreen(
    buddy: ContactsViewModel.UiBuddy,
    onOpenChat: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val saveScope = rememberCoroutineScope()
    val mediaStoreSaver = remember { MediaStoreSaver() }
    var avatarTarget by remember(buddy.uid, buddy.uin) { mutableStateOf<AvatarPreviewTarget?>(null) }
    val save = context.getString(R.string.group_info_save)
    val saving = context.getString(R.string.group_info_saving)
    val saved = context.getString(R.string.group_info_saved)
    val saveFailed = context.getString(R.string.group_info_save_failed)
    val unknown = context.getString(R.string.group_info_unknown)
    var saveLabel by remember { mutableStateOf(save) }
    val localAvatar = rj.qmce.lite.ui.components.AvatarUtils.resolveLocalAvatarFile(buddy.avatarPath)
    val avatarModel: Any? = localAvatar ?: buddy.avatarUrls.firstOrNull()
    val avatarSource = localAvatar?.absolutePath ?: buddy.avatarUrls.firstOrNull()
    val displayName = buddy.displayName()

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
                            mediaStoreSaver.saveImage(context, target.source)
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
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "profile-header:${buddy.uid}") {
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
                                                    key = "profile-avatar:${buddy.uid}:${buddy.uin}",
                                                    model = avatarModel,
                                                    description = context.getString(R.string.profile_avatar, displayName),
                                                ),
                                                source = avatarSource,
                                            )
                                        }
                                    } else Modifier,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                displayName.firstOrNull()?.toString() ?: "?",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (avatarModel != null) {
                                AsyncImage(
                                    model = avatarModel,
                                    contentDescription = context.getString(R.string.profile_avatar, displayName),
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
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
                        if (buddy.nick.isNotBlank() && buddy.nick != displayName) {
                            Text(
                                context.getString(R.string.profile_nickname, buddy.nick),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            item(key = "profile-chat:${buddy.uid}") {
                Button(
                    onClick = onOpenChat,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledVariantButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = { Icon(Icons.AutoMirrored.Filled.Message, contentDescription = null) },
                ) { Text(context.getString(R.string.profile_message)) }
            }
            item(key = "profile-copy:${buddy.uid}") {
                Button(
                    onClick = { copyProfileValue(context, context.getString(R.string.profile_qq), buddy.uin.toString()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                ) { Text(context.getString(R.string.profile_copy_qq)) }
            }
            item(key = "profile-field:QQ号") {
                ProfileField(
                    transformationSpec = transformationSpec,
                    label = context.getString(R.string.profile_qq),
                    value = buddy.uin.takeIf { it > 0L }?.toString() ?: unknown,
                )
            }
            item(key = "profile-field:UID") {
                ProfileField(
                    transformationSpec = transformationSpec,
                    label = context.getString(R.string.profile_uid),
                    value = buddy.uid.ifBlank { unknown },
                )
            }
            item(key = "profile-field:分组") {
                ProfileField(
                    transformationSpec = transformationSpec,
                    label = context.getString(R.string.profile_category),
                    value = buddy.categoryName.ifBlank { context.getString(R.string.profile_uncategorized) },
                )
            }
            if (buddy.remark.isNotBlank()) {
                item(key = "profile-field:备注") {
                    ProfileField(
                        transformationSpec = transformationSpec,
                        label = context.getString(R.string.profile_remark),
                        value = buddy.remark,
                    )
                }
            }
        }
    }
}

private fun copyProfileValue(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
}

@Composable
private fun androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope.ProfileField(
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
        Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
