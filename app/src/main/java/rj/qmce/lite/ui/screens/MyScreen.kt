package rj.qmce.lite.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import coil3.compose.AsyncImage
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.data.reporting.OfficialReportTargetBox
import rj.qmce.lite.ui.MyUiCopy
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import rj.qmce.lite.viewmodel.MyViewModel
import java.io.File

@Composable
fun MyScreen(
    uin: String,
    onOpenProfileEdit: () -> Unit,
    onOpenAccountManagement: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLogoutConfirmation: () -> Unit,
    onForceExit: () -> Unit,
    vm: MyViewModel = viewModel(),
) {
    val profile by vm.profile.collectAsState()
    val savedAccounts by vm.savedAccounts.collectAsState()
    val operationStatus by vm.operationStatus.collectAsState()
    var avatarIndex by remember(profile.uin, profile.avatarPath) { mutableIntStateOf(0) }
    val avatarModel = profile.avatarPath.takeIf { it.isNotBlank() }?.let(::File)
        ?: profile.avatarUrls.getOrNull(avatarIndex)
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val scheme = MaterialTheme.colorScheme

    LaunchedEffect(uin) {
        vm.load(uin)
    }

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            // 1. User Profile Card (tappable)
            item(key = "my-profile-card") {
                Card(
                    onClick = onOpenProfileEdit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = scheme.surfaceContainerHigh,
                    ),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    ProfileHeader(
                        profile = profile,
                        avatarModel = avatarModel,
                        onAvatarError = {
                            if (profile.avatarPath.isBlank() && avatarIndex < profile.avatarUrls.lastIndex) avatarIndex++
                        },
                    )
                }
            }

            // 2. Account Management Card
            item(key = "my-account-management") {
                Button(
                    onClick = onOpenAccountManagement,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = { Icon(Icons.Default.AccountCircle, contentDescription = null) },
                    secondaryLabel = {
                        Text(
                            MyUiCopy.accountManagementSubtitle(savedAccounts.size.coerceAtLeast(1)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                ) {
                    Text(MyUiCopy.accountManagementTitle(), fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }

            // 3. Settings Card
            item(key = "my-settings") {
                val params = mapOf("function_name" to "设置")
                OfficialReportTargetBox(
                    key = "my:settings",
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    elementId = OfficialReportBridge.ElementIds.FEATURE_ENTRY,
                    params = params,
                ) { reportTarget ->
                    Button(
                        onClick = {
                            OfficialReportBridge.reportElementClick(
                                target = reportTarget,
                                elementId = OfficialReportBridge.ElementIds.FEATURE_ENTRY,
                                params = params,
                            )
                            onOpenSettings()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        secondaryLabel = {
                            Text(
                                MyUiCopy.settingsSubtitle(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    ) {
                        Text(MyUiCopy.settingsTitle(), fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            // 4. Bottom row of three icon buttons (matching Contacts top-button size)
            item(key = "my-bottom-actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Refresh profile
                    Button(
                        onClick = {
                            OfficialReportBridge.reportElementClick(
                                target = "my:refresh-profile",
                                elementId = OfficialReportBridge.ElementIds.FEATURE_ENTRY,
                                params = mapOf("function_name" to "刷新资料"),
                            )
                            vm.load(uin, forceRefresh = true)
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = MyUiCopy.refreshProfile(),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    // Force exit
                    Button(
                        onClick = {
                            OfficialReportBridge.reportElementClick(
                                target = "my:force-exit",
                                elementId = OfficialReportBridge.ElementIds.FEATURE_ENTRY,
                                params = mapOf("function_name" to "强制退出"),
                            )
                            onForceExit()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = MyUiCopy.forceExit(),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    // Log out
                    Button(
                        onClick = {
                            OfficialReportBridge.reportElementClick(
                                target = "my:logout",
                                elementId = OfficialReportBridge.ElementIds.FEATURE_ENTRY,
                                params = mapOf("function_name" to "退出登录"),
                            )
                            onOpenLogoutConfirmation()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = MyUiCopy.logout(),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            if (operationStatus.isNotBlank()) {
                item(key = "my-operation-status") {
                    Text(
                        operationStatus,
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(
    profile: MyViewModel.Profile,
    avatarModel: Any?,
    onAvatarError: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (avatarModel != null) {
                AsyncImage(
                    model = avatarModel,
                    contentDescription = MyUiCopy.editAvatar(),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { onAvatarError() },
                )
            } else {
                Text(
                    profile.nickname.take(1).ifBlank { "Q" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    profile.nickname,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (profile.refreshing) {
                    Spacer(Modifier.width(6.dp))
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                }
            }
            Text(
                MyUiCopy.accountId(profile.uin),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            if (profile.signature.isNotBlank()) {
                Text(
                    profile.signature,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    MyUiCopy.noSignature(),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
