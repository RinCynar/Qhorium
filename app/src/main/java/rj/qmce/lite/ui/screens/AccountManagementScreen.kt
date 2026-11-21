package rj.qmce.lite.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import coil3.compose.AsyncImage
import rj.qmce.lite.ui.MyUiCopy
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import rj.qmce.lite.viewmodel.MyViewModel
import java.io.File

@Composable
fun AccountManagementScreen(
    currentUin: String,
    vm: MyViewModel,
    onOpenAddAccount: () -> Unit,
    onSwitchAccount: (String) -> Unit,
) {
    val context = LocalContext.current
    val savedAccounts by vm.savedAccounts.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    LaunchedEffect(Unit) {
        vm.refreshSavedAccounts(context)
    }

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "account-manage-header") {
                Text(
                    text = MyUiCopy.accountManagementTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // Saved accounts list
            items(
                items = savedAccounts,
                key = { it.uin },
            ) { account ->
                val isCurrent = account.isCurrent || account.uin == currentUin
                val avatarFile = account.avatarPath.takeIf { it.isNotBlank() }?.let(::File)
                val fallbackUrl = "https://q1.qlogo.cn/g?b=qq&nk=${account.uin}&s=100"
                val avatarModel = avatarFile ?: fallbackUrl

                Card(
                    onClick = {
                        if (!isCurrent) {
                            onSwitchAccount(account.uin)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCurrent) scheme.surfaceContainerHigh else scheme.surfaceContainer,
                    ),
                    contentPadding = PaddingValues(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(scheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = avatarModel,
                                contentDescription = account.nickname,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.nickname.ifBlank { account.uin },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = MyUiCopy.accountId(account.uin),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(scheme.primary)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = MyUiCopy.currentBadge(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        } else {
                            Button(
                                onClick = { onSwitchAccount(account.uin) },
                                modifier = Modifier.height(32.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(MyUiCopy.switchAccount())
                            }
                        }
                    }
                }
            }

            // Add account button
            item(key = "account-manage-add") {
                Button(
                    onClick = onOpenAddAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    secondaryLabel = {
                        Text(MyUiCopy.addAccountSubtitle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                ) {
                    Text(MyUiCopy.addAccount(), fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}
