package rj.qmce.lite.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import rj.qmce.lite.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import rj.qmce.lite.data.chat.GroupMemberRepository
import rj.qmce.lite.ui.wear.QmceConfirmScreen
import rj.qmce.lite.ui.wear.QmceListHeader
import rj.qmce.lite.viewmodel.GroupManagementState
import rj.qmce.lite.viewmodel.GroupManagementViewModel
import java.util.Locale

@Composable
fun GroupManagementScreen(
    groupCode: Long,
    vm: GroupManagementViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val state by vm.state.collectAsState()
    var pendingMute by remember(groupCode) { mutableStateOf<Boolean?>(null) }
    var showMembers by remember(groupCode) { mutableStateOf(false) }
    var showBulletin by remember(groupCode) { mutableStateOf(false) }

    LaunchedEffect(groupCode) {
        vm.load(groupCode)
    }

    if (showMembers) {
        GroupMemberManagementScreen(
            groupCode = groupCode,
            members = state.members,
            loading = state.membersLoading,
            error = state.membersError ?: state.memberActionError,
            busyUid = state.memberActionUid,
            canManage = state.canManage,
            onRefresh = { vm.load(groupCode, forceRefresh = true) },
            onClearError = {
                vm.clearMemberActionError()
                vm.load(groupCode, forceRefresh = true)
            },
            onKick = vm::kickMember,
            onBack = { showMembers = false },
        )
        return
    }

    if (showBulletin) {
        GroupBulletinEditorScreen(
            groupCode = groupCode,
            state = state,
            onRefresh = vm::refreshBulletins,
            onSave = vm::publishBulletin,
            onClearStatus = vm::clearBulletinStatus,
            onBack = { showBulletin = false },
        )
        return
    }

    val requestedMute = pendingMute
    if (requestedMute != null) {
        GroupManagementConfirmScreen(
            enabled = requestedMute,
            busy = state.busy,
            onConfirm = {
                vm.toggleAllMuted(requestedMute)
                pendingMute = null
            },
            onCancel = { pendingMute = null },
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
            item(key = "group-management-refresh") {
                androidx.wear.compose.material3.CompactButton(
                    onClick = { vm.load(groupCode, forceRefresh = true) },
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .padding(vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "åˆ·æ–°ç¾¤æƒé™")
                }
            }
            item(key = "group-management-header") {
                QmceListHeader(
                    text = "ç¾¤ç®¡ç†",
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            item(key = "group-management-context") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "ç¾¤å·ï¼š${groupCode.takeIf { it > 0L } ?: "æœªçŸ¥"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "å½“å‰èº«ä»½ï¼š${state.roleLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.canManage) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (state.loading && state.detail == null) {
                item(key = "group-management-loading") {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .transformedHeight(this, transformationSpec)
                            .padding(vertical = 8.dp),
                        strokeWidth = 2.dp,
                    )
                }
            } else if (state.error != null && state.detail == null) {
                item(key = "group-management-error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            state.error ?: "ç¾¤ç®¡ç†ä¿¡æ¯åŠ è½½å¤±è´¥",
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = { vm.load(groupCode, forceRefresh = true) },
                            modifier = Modifier.padding(top = 4.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(),
                        ) { Text("é‡è¯•") }
                    }
                }
            } else if (!state.canManage) {
                item(key = "group-management-readonly") {
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Default.Warning, contentDescription = null) },
                        secondaryLabel = { Text("åªæœ‰ç¾¤ä¸»æˆ–ç®¡ç†å‘˜å¯ä»¥ç®¡ç†å…¨å‘˜ç¦è¨€") },
                    ) { Text("åªè¯»") }
                }
            } else {
                item(key = "group-management-all-muted") {
                    SwitchButton(
                        checked = state.allMuted,
                        onCheckedChange = { pendingMute = it },
                        enabled = !state.busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        label = { Text("å…¨å‘˜ç¦è¨€") },
                        secondaryLabel = {
                            Text(if (state.allMuted) "å½“å‰å·²å¼€å¯ï¼Œç‚¹å‡»å¯å…³é—­" else "å…è®¸ç¾¤æˆå‘˜å‘è¨€")
                        },
                    )
                }
                item(key = "group-management-members") {
                    Button(
                        onClick = { showMembers = true },
                        enabled = !state.busy && state.memberActionUid == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        icon = { Icon(Icons.Default.PersonRemove, contentDescription = null) },
                        secondaryLabel = { Text("ç§»å‡ºæˆå‘˜éœ€äºŒæ¬¡ç¡®è®¤") },
                    ) { Text("æˆå‘˜ç®¡ç†") }
                }
                item(key = "group-management-bulletin") {
                    Button(
                        onClick = {
                            vm.clearBulletinStatus()
                            showBulletin = true
                        },
                        enabled = !state.busy && !state.bulletinSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        secondaryLabel = {
                            Text(if (state.bulletins.isEmpty()) "å½“å‰æ²¡æœ‰ç¾¤å…¬å‘Š" else "ç¼–è¾‘æœ€æ–°ç¾¤å…¬å‘Š")
                        },
                    ) { Text("ç¾¤å…¬å‘Š") }
                }
            }
            state.error?.takeIf { state.detail != null }?.let { error ->
                item(key = "group-management-status-error") {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupMemberManagementScreen(
    groupCode: Long,
    members: List<GroupMemberRepository.Member>,
    loading: Boolean,
    error: String?,
    busyUid: String?,
    canManage: Boolean,
    onRefresh: () -> Unit,
    onClearError: () -> Unit,
    onKick: (GroupMemberRepository.Member) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var query by remember(groupCode) { mutableStateOf("") }
    var pendingMember by remember(groupCode) {
        mutableStateOf<GroupMemberRepository.Member?>(null)
    }
    val normalizedQuery = query.trim().lowercase(Locale.ROOT)
    val visibleMembers = remember(members, normalizedQuery) {
        members.filter { member ->
            normalizedQuery.isBlank() || listOf(
                member.displayName,
                member.nick,
                member.cardName,
                member.uid,
                member.uin.toString(),
            ).any { it.contains(normalizedQuery, ignoreCase = true) }
        }
    }

    pendingMember?.let { member ->
        GroupMemberKickConfirmScreen(
            member = member,
            busy = busyUid == member.uid,
            onConfirm = {
                onKick(member)
                pendingMember = null
            },
            onCancel = { pendingMember = null },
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
            item(key = "member-management-refresh") {
                androidx.wear.compose.material3.CompactButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .padding(vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "åˆ·æ–°ç¾¤æˆå‘˜")
                }
            }
            item(key = "member-management-header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("æˆå‘˜ç®¡ç†", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "ç§»å‡ºæˆå‘˜åŽéœ€è¦é‡æ–°åŠ ç¾¤ï¼›ç®¡ç†å‘˜ä¸èƒ½æ“ä½œç¾¤ä¸»æˆ–å…¶ä»–ç®¡ç†å‘˜ã€‚",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item(key = "member-management-search") {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        if (query.isBlank()) {
                            Text(
                                "æœç´¢æ˜µç§°ã€ç¾¤åç‰‡ã€QQå·æˆ– UID",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        inner()
                    },
                )
            }
            if (loading && members.isEmpty()) {
                item(key = "member-management-loading") {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .transformedHeight(this, transformationSpec)
                            .padding(vertical = 12.dp),
                        strokeWidth = 2.dp,
                    )
                }
            } else if (members.isEmpty()) {
                item(key = "member-management-empty") {
                    Text(
                        "æš‚æ— å¯ç®¡ç†æˆå‘˜",
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(16.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(
                    items = visibleMembers,
                    key = { member ->
                        "manage-member:${member.uid.ifBlank { "uin:${member.uin}" }}:${member.entryIndex}"
                    },
                ) { member ->
                    val targetRole = member.role.uppercase(Locale.ROOT)
                    val targetProtected = targetRole == "OWNER" || targetRole == "ADMIN"
                    Button(
                        onClick = { pendingMember = member },
                        enabled = canManage && busyUid == null && !targetProtected && member.uid.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        icon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        secondaryLabel = {
                            Text(
                                when {
                                    targetProtected -> "å—ä¿æŠ¤æˆå‘˜"
                                    member.uid.isBlank() -> "UID ä¸å¯ç”¨"
                                    busyUid == member.uid -> "å¤„ç†ä¸­â€¦"
                                    else -> "ç‚¹å‡»åŽç¡®è®¤ç§»å‡º"
                                },
                            )
                        },
                    ) {
                        Text(member.displayName, maxLines = 1)
                    }
                }
            }
            error?.takeIf(String::isNotBlank)?.let { message ->
                item(key = "member-management-error") {
                    Button(
                        onClick = onClearError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) { Text(message) }
                }
            }
        }
    }
}

@Composable
private fun GroupMemberKickConfirmScreen(
    member: GroupMemberRepository.Member,
    busy: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    QmceConfirmScreen(
        title = "ç§»å‡º ${member.displayName}ï¼Ÿ",
        detail = "æˆå‘˜å°†ç¦»å¼€æœ¬ç¾¤ï¼›æ­¤æ“ä½œç”±æœåŠ¡ç«¯æ‰§è¡Œï¼Œå¤±è´¥ä¸ä¼šä»Žæœ¬åœ°åˆ—è¡¨ç§»é™¤ã€‚",
        confirmLabel = if (busy) "å¤„ç†ä¸­â€¦" else "ç¡®è®¤ç§»å‡º",
        destructive = true,
        confirmEnabled = !busy,
        backEnabled = !busy,
        onConfirm = onConfirm,
        onBack = onCancel,
    )
}

@Composable
private fun GroupBulletinEditorScreen(
    groupCode: Long,
    state: GroupManagementState,
    onRefresh: () -> Unit,
    onSave: (String, String?, Boolean) -> Unit,
    onClearStatus: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val current = state.bulletins.firstOrNull()
    var draft by remember(groupCode, current?.feedId) {
        mutableStateOf(current?.text.orEmpty())
    }
    var pinned by remember(groupCode, current?.feedId) {
        mutableStateOf(current?.pinned == true)
    }
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "bulletin-editor-refresh") {
                androidx.wear.compose.material3.CompactButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .padding(vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "åˆ·æ–°ç¾¤å…¬å‘Š")
                }
            }
            item(key = "bulletin-editor-title") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("ç¼–è¾‘ç¾¤å…¬å‘Š", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "åªæœ‰ç¾¤ä¸»æˆ–ç®¡ç†å‘˜å¯ä»¥å‘å¸ƒï¼›å¤±è´¥æ—¶ä¸ä¼šæ¸…ç©ºè‰ç¨¿ã€‚",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item(key = "bulletin-editor-input") {
                BasicTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        if (state.bulletinError != null || state.bulletinMessage != null) {
                            onClearStatus()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(14.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        if (draft.isBlank()) {
                            Text(
                                "è¾“å…¥ç¾¤å…¬å‘Šå†…å®¹â€¦",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        inner()
                    },
                )
            }
            item(key = "bulletin-editor-pinned") {
                SwitchButton(
                    checked = pinned,
                    onCheckedChange = { pinned = it },
                    enabled = !state.bulletinSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    label = { Text("ç½®é¡¶å…¬å‘Š") },
                    secondaryLabel = { Text(if (pinned) "å‘å¸ƒåŽç½®é¡¶" else "å‘å¸ƒåŽä¸ç½®é¡¶") },
                )
            }
            item(key = "bulletin-editor-save") {
                Button(
                    onClick = { onSave(draft, current?.feedId, pinned) },
                    enabled = draft.isNotBlank() && !state.bulletinSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                ) { Text(if (state.bulletinSaving) "æäº¤ä¸­â€¦" else "å‘å¸ƒç¾¤å…¬å‘Š") }
            }
            state.bulletinMessage?.let { message ->
                item(key = "bulletin-editor-message") {
                    Text(
                        message,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            state.bulletinError?.let { message ->
                item(key = "bulletin-editor-error") {
                    Text(
                        message,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (state.bulletinLoading) {
                item(key = "bulletin-editor-loading") {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .transformedHeight(this, transformationSpec)
                            .padding(vertical = 8.dp),
                        strokeWidth = 2.dp,
                    )
                }
            } else if (state.bulletins.isNotEmpty()) {
                item(key = "bulletin-editor-existing-title") {
                    Text(
                        "å½“å‰å…¬å‘Š",
                        modifier = Modifier
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(
                    items = state.bulletins,
                    key = { bulletin -> "bulletin:${bulletin.feedId}" },
                ) { bulletin ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            if (bulletin.pinned) "ç½®é¡¶å…¬å‘Š" else "ç¾¤å…¬å‘Š",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(bulletin.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                item(key = "bulletin-editor-empty") {
                    Text(
                        "å½“å‰æ²¡æœ‰ç¾¤å…¬å‘Š",
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(14.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupManagementConfirmScreen(
    enabled: Boolean,
    busy: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    QmceConfirmScreen(
        title = if (enabled) "å¼€å¯å…¨å‘˜ç¦è¨€ï¼Ÿ" else "å…³é—­å…¨å‘˜ç¦è¨€ï¼Ÿ",
        detail = if (enabled) "ç¾¤æˆå‘˜å°†æš‚æ—¶ä¸èƒ½å‘è¨€ã€‚" else "ç¾¤æˆå‘˜å°†æ¢å¤å‘è¨€ã€‚",
        confirmLabel = if (busy) "å¤„ç†ä¸­â€¦" else "ç¡®è®¤",
        confirmEnabled = !busy,
        backEnabled = !busy,
        onConfirm = onConfirm,
        onBack = onCancel,
    )
}
