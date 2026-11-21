package rj.qmce.lite.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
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
fun ProfileEditScreen(
    uin: String,
    vm: MyViewModel,
    onOpenAvatarPicker: () -> Unit,
) {
    val profile by vm.profile.collectAsState()
    val operationStatus by vm.operationStatus.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val context = LocalContext.current

    var isEditingNick by remember { mutableStateOf(false) }
    var nickInput by remember(profile.nickname) { mutableStateOf(profile.nickname) }

    var isEditingSig by remember { mutableStateOf(false) }
    var sigInput by remember(profile.signature) { mutableStateOf(profile.signature) }

    val avatarModel = profile.avatarPath.takeIf { it.isNotBlank() }?.let(::File)
        ?: profile.avatarUrls.firstOrNull()

    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "profile-edit-header") {
                Text(
                    text = MyUiCopy.profileTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // 1. Avatar edit
            item(key = "profile-edit-avatar") {
                Button(
                    onClick = onOpenAvatarPicker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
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
                                )
                            } else {
                                Icon(Icons.Default.AccountCircle, contentDescription = null)
                            }
                        }
                    },
                    secondaryLabel = {
                        Text(MyUiCopy.selectFromGallery(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                ) {
                    Text(MyUiCopy.editAvatar(), fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }

            // 2. Nickname edit
            item(key = "profile-edit-nickname") {
                if (!isEditingNick) {
                    Button(
                        onClick = {
                            nickInput = profile.nickname
                            isEditingNick = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        secondaryLabel = {
                            Text(profile.nickname, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                    ) {
                        Text(MyUiCopy.editNickname(), fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                } else {
                    Card(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(MyUiCopy.editNickname(), style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                            Spacer(Modifier.height(4.dp))
                            BasicTextField(
                                value = nickInput,
                                onValueChange = { nickInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                                cursorBrush = SolidColor(scheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(scheme.surfaceContainer, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                decorationBox = { inner ->
                                    if (nickInput.isBlank()) {
                                        Text(MyUiCopy.enterNicknameHint(), color = scheme.outline, style = MaterialTheme.typography.bodySmall)
                                    }
                                    inner()
                                },
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Button(
                                    onClick = { isEditingNick = false },
                                    modifier = Modifier.height(36.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    icon = { Icon(Icons.Default.Close, contentDescription = MyUiCopy.cancel(), modifier = Modifier.size(16.dp)) },
                                ) { Text(MyUiCopy.cancel()) }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        vm.updateNickname(uin, nickInput) { ok, _ ->
                                            if (ok) isEditingNick = false
                                        }
                                    },
                                    modifier = Modifier.height(36.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    icon = { Icon(Icons.Default.Check, contentDescription = MyUiCopy.save(), modifier = Modifier.size(16.dp)) },
                                ) { Text(MyUiCopy.save()) }
                            }
                        }
                    }
                }
            }

            // 3. Signature edit
            item(key = "profile-edit-signature") {
                if (!isEditingSig) {
                    Button(
                        onClick = {
                            sigInput = profile.signature
                            isEditingSig = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        secondaryLabel = {
                            Text(profile.signature.ifBlank { MyUiCopy.noSignature() }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                    ) {
                        Text(MyUiCopy.editSignature(), fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                } else {
                    Card(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(MyUiCopy.editSignature(), style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                            Spacer(Modifier.height(4.dp))
                            BasicTextField(
                                value = sigInput,
                                onValueChange = { sigInput = it },
                                maxLines = 3,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                                cursorBrush = SolidColor(scheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(scheme.surfaceContainer, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                decorationBox = { inner ->
                                    if (sigInput.isBlank()) {
                                        Text(MyUiCopy.enterSignatureHint(), color = scheme.outline, style = MaterialTheme.typography.bodySmall)
                                    }
                                    inner()
                                },
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Button(
                                    onClick = { isEditingSig = false },
                                    modifier = Modifier.height(36.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    icon = { Icon(Icons.Default.Close, contentDescription = MyUiCopy.cancel(), modifier = Modifier.size(16.dp)) },
                                ) { Text(MyUiCopy.cancel()) }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        vm.updateSignature(uin, sigInput) { ok, _ ->
                                            if (ok) isEditingSig = false
                                        }
                                    },
                                    modifier = Modifier.height(36.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    icon = { Icon(Icons.Default.Check, contentDescription = MyUiCopy.save(), modifier = Modifier.size(16.dp)) },
                                ) { Text(MyUiCopy.save()) }
                            }
                        }
                    }
                }
            }

            // 4. Status
            if (operationStatus.isNotBlank()) {
                item(key = "profile-edit-status") {
                    Text(
                        text = operationStatus,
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
