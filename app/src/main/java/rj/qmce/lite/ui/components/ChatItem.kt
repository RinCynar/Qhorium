package rj.qmce.lite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import rj.qmce.lite.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.tencent.qqnt.kernel.nativeinterface.AvatarSize
import com.tencent.qqnt.kernel.nativeinterface.RecentContactInfo
import rj.qmce.lite.kernel.KernelBridge
import rj.qmce.lite.util.TimeUtils
import java.io.File
import java.util.Calendar

private val UnreadBadgeShape = RoundedCornerShape(50)

@Volatile
private var cachedMidnightMillis: Long = 0L

private fun getMidnightMillis(): Long {
    val now = System.currentTimeMillis()
    if (now >= cachedMidnightMillis + 86_400_000L || now < cachedMidnightMillis) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        cachedMidnightMillis = cal.timeInMillis
    }
    return cachedMidnightMillis
}

/** Recent-contact row for the chat list (Wear M3 Button). */
@Composable
fun ChatItem(
    contact: RecentContactInfo,
    reportParams: Map<String, *> = emptyMap<String, Any?>(),
    reuseIdentifier: String? = null,
    isScrolling: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isGroup = contact.chatType == 2
    val pinned = contact.topFlag.toInt() == 1
    val muted = contact.isMsgDisturb ||
        (contact.shieldFlag != 0L && contact.shieldFlag != 1L)
    val unreadCount = contact.unreadCnt.coerceAtLeast(0L)

    val effectiveId = if (contact.peerUin > 0L) {
        contact.peerUin.toString()
    } else {
        contact.id?.takeIf { it.isNotBlank() } ?: contact.peerUid.orEmpty()
    }

    val avatarNumericId: Long = remember(contact.chatType, contact.peerUin, contact.id, contact.peerUid) {
        val uin = contact.peerUin.takeIf { it > 0L }
            ?: contact.id?.toLongOrNull()?.takeIf { it > 0L }
            ?: contact.peerUid?.toLongOrNull()?.takeIf { it > 0L }
        if (uin != null && uin > 0L) {
            uin
        } else {
            val uid = contact.peerUid?.takeIf { it.isNotBlank() } ?: contact.id?.takeIf { it.isNotBlank() }
            if (!uid.isNullOrBlank() && !isGroup) {
                runCatching {
                    KernelBridge.getKernelService()
                        ?.getProfileService()
                        ?.getUinByUid("ChatItem", arrayListOf(uid))
                        ?.get(uid)
                }.getOrNull()?.takeIf { it > 0L } ?: 0L
            } else {
                0L
            }
        }
    }

    val unknownGroup = stringResource(R.string.chat_item_unknown_group)
    val unknownPeer = stringResource(R.string.chat_item_unknown_peer)
    val name = remember(contact.chatType, contact.peerName, contact.remark, contact.memberName, effectiveId, unknownGroup, unknownPeer) {
        if (isGroup) {
            contact.peerName?.takeIf { it.isNotBlank() } ?: effectiveId.ifBlank { unknownGroup }
        } else {
            contact.remark?.takeIf { it.isNotBlank() }
                ?: contact.peerName?.takeIf { it.isNotBlank() }
                ?: contact.memberName?.takeIf { it.isNotBlank() }
                ?: effectiveId.ifBlank { unknownPeer }
        }
    }

    val draftPrefix = stringResource(R.string.chat_item_prefix_draft)
    val preview = remember(contact.chatType, contact.abstractContent, contact.draft, contact.sendRemarkName, contact.sendMemberName, contact.sendNickName, contact.senderUin, draftPrefix) {
        val draft = contact.draft
            ?.joinToString("") { it.content ?: it.customContent ?: it.mdSummary ?: it.fileName.orEmpty() }
            ?.takeIf { it.isNotBlank() }
        if (draft != null) return@remember "$draftPrefix $draft"
        val abstract = contact.abstractContent
            ?.joinToString("") { it.content ?: "" }
            ?.takeIf { it.isNotBlank() }
            .orEmpty()
        buildMessagePreview(isGroup = isGroup, contact = contact, abstract = abstract)
    }

    val timeStr = remember(contact.msgTime) {
        formatTime(contact.msgTime)
    }

    val avatarModel = remember(contact.chatType, avatarNumericId, contact.avatarPath, contact.avatarUrl, contact.peerUid, contact.id) {
        val file = AvatarUtils.resolveLocalAvatarFile(contact.avatarPath)
            ?: run {
                val uid = contact.peerUid?.takeIf { it.isNotBlank() } ?: contact.id?.takeIf { it.isNotBlank() }
                runCatching {
                    val avatarSvc = KernelBridge.getKernelService()?.getAvatarService()
                    val path = if (isGroup && avatarNumericId > 0L) {
                        avatarSvc?.getGroupAvatarPath(avatarNumericId, AvatarSize.BIG)
                    } else if (!isGroup && !uid.isNullOrBlank()) {
                        avatarSvc?.getAvatarPath(uid, AvatarSize.BIG)
                    } else null
                    AvatarUtils.resolveLocalAvatarFile(path)
                }.getOrNull()
            }
        when {
            file != null -> file
            !contact.avatarUrl.isNullOrBlank() -> contact.avatarUrl
            avatarNumericId > 0L -> AvatarUtils.fallbackAvatarUrl(avatarNumericId.toString(), isGroup)
            else -> null
        }
    }

    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (pinned) {
                scheme.primaryContainer
            } else {
                scheme.surfaceContainerHigh
            },
            contentColor = if (pinned) scheme.onPrimaryContainer else scheme.onSurface,
            secondaryContentColor = if (pinned) {
                scheme.onPrimaryContainer.copy(alpha = 0.8f)
            } else {
                scheme.onSurfaceVariant
            },
        ),
        contentPadding = ButtonDefaults.ButtonWithExtraLargeIconContentPadding,
        icon = {
            val context = LocalContext.current
            val avatarRequest = remember(avatarModel) {
                avatarModel?.let { AvatarUtils.buildAvatarImageRequest(context, it) }
            }
            Box {
                if (avatarRequest != null) {
                    AsyncImage(
                        model = avatarRequest,
                        contentDescription = null,
                        modifier = Modifier
                            .size(ButtonDefaults.ExtraLargeIconSize)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainer, CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(ButtonDefaults.ExtraLargeIconSize)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = name.take(1).ifBlank { if (isGroup) stringResource(R.string.chat_item_group_avatar_fallback) else "?" },
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                if (!isGroup && contact.isOnlineMsg) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4CAF50)),
                    )
                }
                if (unreadCount > 0L) {
                    val badgeText = if (unreadCount > 99L) "99+" else unreadCount.toString()
                    val badgeBg = if (muted) scheme.outline else scheme.primary
                    val badgeFg = if (muted) scheme.surfaceContainerHigh else scheme.onPrimary
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .heightIn(min = 14.dp)
                            .widthIn(min = 14.dp)
                            .background(badgeBg, UnreadBadgeShape)
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeFg,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        secondaryLabel = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (contact.atType > 0) {
                    Text(
                        text = stringResource(R.string.chat_item_prefix_at_me) + " ",
                        color = scheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                } else if (contact.specialCareFlag.toInt() == 1) {
                    Text(
                        text = stringResource(R.string.chat_item_prefix_special_care) + " ",
                        color = scheme.tertiary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                if (preview.isNotBlank()) {
                    Text(
                        text = preview,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (pinned) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    Icons.Default.Flag,
                    contentDescription = stringResource(R.string.chat_item_pinned),
                    tint = scheme.primary,
                    modifier = Modifier.size(12.dp),
                )
            }
            if (timeStr.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = timeStr,
                    color = scheme.outline,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Group preview sender order aligns with official MsgSummaryUtil (NT order):
 * sendRemarkName → sendMemberName → sendNickName → senderUin.
 * C2C shows abstract only.
 */
private fun buildMessagePreview(
    isGroup: Boolean,
    contact: RecentContactInfo,
    abstract: String,
): String {
    if (abstract.isBlank()) return ""
    if (!isGroup) return abstract
    val sender = contact.sendRemarkName?.takeIf { it.isNotBlank() }
        ?: contact.sendMemberName?.takeIf { it.isNotBlank() }
        ?: contact.sendNickName?.takeIf { it.isNotBlank() }
        ?: contact.senderUin.takeIf { it > 0L }?.toString()
    return if (sender.isNullOrBlank()) abstract else "$sender: $abstract"
}

private fun formatTime(msgTime: Long): String {
    if (msgTime <= 0) return ""
    val timeMs = msgTime * 1000L
    val midnight = getMidnightMillis()
    val isToday = timeMs >= midnight && timeMs < midnight + 86_400_000L
    return if (isToday) TimeUtils.formatHourMinute(msgTime) else TimeUtils.formatMonthDay(msgTime)
}
