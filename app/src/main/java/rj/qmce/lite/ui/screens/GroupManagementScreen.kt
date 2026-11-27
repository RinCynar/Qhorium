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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.SolidColor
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
import rj.qmce.lite.R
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
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.group_manage_refresh_permissions))
                }
            }
            item(key = "group-management-header") {
                QmceListHeader(
                    text = stringResource(R.string.group_manage_title),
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
                        stringResource(R.string.group_manage_number, groupCode.takeIf { it > 0L }?.toString() ?: stringResource(R.string.group_manage_unknown)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.group_manage_current_role, state.roleLabel),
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
                            state.error ?: stringResource(R.string.group_manage_load_failed),
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = { vm.load(groupCode, forceRefresh = true) },
                            modifier = Modifier.padding(top = 4.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(),
                        ) { Text(stringResource(R.string.group_manage_retry)) }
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
                        secondaryLabel = { Text(stringResource(R.string.group_manage_mute_permission)) },
                    ) { Text(stringResource(R.string.group_manage_read_only)) }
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
                        label = { Text(stringResource(R.string.group_manage_mute_all)) },
                        secondaryLabel = {
                            Text(stringResource(if (state.allMuted) R.string.group_manage_mute_enabled else R.string.group_manage_mute_disabled))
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
                        secondaryLabel = { Text(stringResource(R.string.group_manage_remove_confirmation)) },
                    ) { Text(stringResource(R.string.group_manage_members)) }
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
                            Text(stringResource(if (state.bulletins.isEmpty()) R.string.group_manage_bulletin_empty_subtitle else R.string.group_manage_bulletin_edit_subtitle))
                        },
                    ) { Text(stringResource(R.string.group_manage_bulletin)) }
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
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.group_manage_members_refresh))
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
                    Text(stringResource(R.string.group_manage_members), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.group_manage_members_guidance),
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
                                stringResource(R.string.group_manage_members_search_hint),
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
                        stringResource(R.string.group_manage_members_empty),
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
                                    targetProtected -> stringResource(R.string.group_manage_member_protected)
                                    member.uid.isBlank() -> stringResource(R.string.group_manage_member_uid_unavailable)
                                    busyUid == member.uid -> stringResource(R.string.group_manage_member_processing)
                                    else -> stringResource(R.string.group_manage_member_kick_hint)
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
        title = stringResource(R.string.group_manage_member_kick_title, member.displayName),
        detail = stringResource(R.string.group_manage_member_kick_detail),
        confirmLabel = stringResource(if (busy) R.string.group_manage_member_processing else R.string.group_manage_member_kick_confirm),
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
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.group_manage_bulletin_refresh))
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
                    Text(stringResource(R.string.group_manage_bulletin_edit_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.group_manage_bulletin_edit_guidance),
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
                                stringResource(R.string.group_manage_bulletin_input_hint),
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
                    label = { Text(stringResource(R.string.group_manage_bulletin_pin)) },
                    secondaryLabel = { Text(stringResource(if (pinned) R.string.group_manage_bulletin_pin_after else R.string.group_manage_bulletin_no_pin_after)) },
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
                ) { Text(stringResource(if (state.bulletinSaving) R.string.group_manage_bulletin_submitting else R.string.group_manage_bulletin_publish)) }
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
                        stringResource(R.string.group_manage_bulletin_current),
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
                            stringResource(if (bulletin.pinned) R.string.group_manage_bulletin_pin else R.string.group_manage_bulletin),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(bulletin.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                item(key = "bulletin-editor-empty") {
                    Text(
                        stringResource(R.string.group_manage_bulletin_empty_subtitle),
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
        title = stringResource(if (enabled) R.string.group_manage_mute_enable_title else R.string.group_manage_mute_disable_title),
        detail = stringResource(if (enabled) R.string.group_manage_mute_enable_detail else R.string.group_manage_mute_disable_detail),
        confirmLabel = stringResource(if (busy) R.string.group_manage_member_processing else R.string.group_manage_confirm),
        confirmEnabled = !busy,
        backEnabled = !busy,
        onConfirm = onConfirm,
        onBack = onCancel,
    )
}
