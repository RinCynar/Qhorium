package rj.qmce.lite.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.tencent.qqnt.kernel.nativeinterface.RecentContactInfo
import kotlinx.coroutines.delay
import mqq.app.AppRuntime
import rj.qmce.lite.R
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.ui.components.ChatItem
import rj.qmce.lite.ui.components.NetworkErrorBannerCard
import rj.qmce.lite.ui.wear.QmceEmptyOrErrorState
import rj.qmce.lite.ui.wear.QmceLoadingState
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import rj.qmce.lite.util.PerfTrace
import rj.qmce.lite.viewmodel.ChatListStatusType
import rj.qmce.lite.viewmodel.ChatListViewModel

private const val KERNEL_INIT_ACTION = "com.tencent.mobileqq.action.ON_KERNEL_INIT_COMPLETE"

@Composable
fun ChatListScreen(
    uin: String,
    runtime: AppRuntime?,
    isPageVisible: Boolean,
    onLogout: () -> Unit,
    onOpenChat: (RecentContactInfo) -> Unit,
    onRetryKernel: () -> Unit,
    onOpenNotificationCenter: () -> Unit = {},
    vm: ChatListViewModel = viewModel()
) {
    val context = LocalContext.current
    val contactsSnapshot by vm.contacts.collectAsState()
    val contacts = contactsSnapshot.contacts
    val statusState by vm.statusState.collectAsState()
    val listState = rememberScalingLazyListState()
    val reportUid = runCatching { runtime?.currentUid.orEmpty() }.getOrDefault("")

    LaunchedEffect(Unit) {
        PerfTrace.mark("ChatListScreen", "ChatListScreen first composed")
    }

    LaunchedEffect(uin) {
        if (uin.isNotBlank()) {
            vm.attachAccount(context, uin)
        }
    }

    // Scroll-gating: freeze ViewModel emission during gesture
    LaunchedEffect(listState.isScrollInProgress) {
        vm.onScrollStateChanged(listState.isScrollInProgress)
    }

    DisposableEffect(runtime) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                Log.d("QMCE", "ChatList: ON_KERNEL_INIT_COMPLETE received, loading contacts")
                vm.loadContacts(runtime)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(KERNEL_INIT_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // Exposure tracking executed strictly when scroll is stationary
    LaunchedEffect(listState.isScrollInProgress, isPageVisible, contacts) {
        if (!isPageVisible || listState.isScrollInProgress || contacts.isEmpty()) return@LaunchedEffect
        delay(400L)
        if (listState.isScrollInProgress) return@LaunchedEffect
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        for (item in visibleItems) {
            val contactIndex = item.index - 1
            val contact = contacts.getOrNull(contactIndex) ?: continue
            OfficialReportBridge.reportChatListItemExposure(
                contact = contact,
                homeUin = uin,
                uid = reportUid,
                firstExposure = false,
            )
        }
    }

    val hasContacts = contacts.isNotEmpty()
    val isNetworkError = statusState.type == ChatListStatusType.Error
    Crossfade(
        targetState = hasContacts,
        animationSpec = tween(durationMillis = 200),
        label = "ChatListTransition",
    ) { showList ->
        if (showList) {
            val listBody: @Composable BoxScope.(androidx.compose.foundation.layout.PaddingValues) -> Unit =
                { contentPadding ->
                    ScalingLazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = contentPadding,
                        autoCentering = AutoCenteringParams(itemIndex = 1),
                    ) {
                        if (isNetworkError) {
                            item(key = "network-error-banner") {
                                NetworkErrorBannerCard(
                                    message = stringResource(R.string.chat_list_network_error_banner),
                                    onRetry = onRetryKernel,
                                )
                            }
                        }
                        item(key = "notification-bell") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Button(
                                    onClick = onOpenNotificationCenter,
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
                                            imageVector = Icons.Outlined.Notifications,
                                            contentDescription = stringResource(R.string.chat_list_cd_notifications),
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
                        }
                        items(
                            items = contacts,
                            key = { contact ->
                                "chat:${chatListExposureKey(contact) ?: contact.hashCode()}"
                            },
                        ) { contact ->
                            val exposureKey = remember(contact) { chatListExposureKey(contact) }
                            val elementParams = remember(contact, uin, reportUid) {
                                OfficialReportBridge.chatListItemElementParams(
                                    contact = contact,
                                    homeUin = uin,
                                    uid = reportUid,
                                )
                            }
                            ChatItem(
                                contact = contact,
                                reportParams = elementParams,
                                reuseIdentifier = exposureKey,
                                isScrolling = listState.isScrollInProgress,
                                onClick = {
                                    OfficialReportBridge.reportChatListItemClick(
                                        target = null,
                                        contact = contact,
                                        homeUin = uin,
                                        uid = reportUid,
                                    )
                                    onOpenChat(contact)
                                },
                            )
                        }
                    }
                }
            QmceScreenScaffold(
                scrollState = listState,
                content = listBody,
            )
        } else {
            val statusMessage = if (statusState.countArg > 0) {
                stringResource(statusState.messageRes, statusState.countArg)
            } else {
                stringResource(statusState.messageRes)
            }
            when (statusState.type) {
                ChatListStatusType.Error -> {
                    QmceEmptyOrErrorState(
                        message = statusMessage.ifBlank { stringResource(R.string.chat_list_status_load_failed) },
                        actionLabel = stringResource(R.string.common_retry),
                        onAction = onRetryKernel,
                        isError = true,
                    )
                }

                ChatListStatusType.Loading -> {
                    QmceLoadingState(message = "")
                }

                ChatListStatusType.Empty, ChatListStatusType.Success -> {
                    QmceEmptyOrErrorState(
                        message = statusMessage.ifBlank { stringResource(R.string.chat_list_status_empty) },
                        actionLabel = stringResource(R.string.common_refresh),
                        onAction = { vm.refreshContacts() },
                    )
                }
            }
        }
    }
}

private fun chatListExposureKey(contact: RecentContactInfo): String? {
    return contact.contactId.takeIf { it > 0L }?.toString()
        ?: contact.id?.takeIf { it.isNotBlank() }
        ?: contact.peerUid?.takeIf { it.isNotBlank() }
}
