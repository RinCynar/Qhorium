package rj.qmce.lite.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import rj.qmce.lite.R
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import rj.qmce.lite.viewmodel.QZoneViewModel
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.data.reporting.OfficialReportTargetBox
import rj.qmce.lite.ui.theme.LocalQmceAdaptive

@Composable
fun QZoneComposerScreen(
    draft: String,
    selectedUris: List<Uri>,
    publishState: QZoneViewModel.PublishState,
    onDraftChange: (String) -> Unit,
    onPickMedia: () -> Unit,
    onPublish: () -> Unit,
    onPublishSucceeded: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    BackHandler(enabled = publishState is QZoneViewModel.PublishState.Publishing) {}
    LaunchedEffect(publishState) {
        if (publishState is QZoneViewModel.PublishState.Succeeded) onPublishSucceeded()
    }

    val scheme = MaterialTheme.colorScheme
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val canPublish = draft.isNotBlank() || selectedUris.isNotEmpty()
    QmceScreenScaffold(
        scrollState = listState,
        edgeButton = {
            val params = mapOf("have_picture" to if (selectedUris.isEmpty()) "0" else "1")
            OfficialReportTargetBox(
                key = "qzone:publish",
                elementId = OfficialReportBridge.ElementIds.PUBLISH,
                params = params,
            ) { reportTarget ->
                EdgeButton(
                    onClick = {
                        OfficialReportBridge.reportElementClick(
                            target = reportTarget,
                            elementId = OfficialReportBridge.ElementIds.PUBLISH,
                            params = params,
                        )
                        onPublish()
                    },
                    enabled = canPublish && publishState !is QZoneViewModel.PublishState.Publishing,
                    buttonSize = EdgeButtonSize.Medium,
                ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.qzone_publish)) }
            }
        },
        edgeButtonSpacing = LocalQmceAdaptive.current.edgeButtonSpacing,
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            if (publishState is QZoneViewModel.PublishState.Failed) {
                item(key = "qzone-composer-error") {
                    Text(
                        stringResource(R.string.qzone_publish_failed, publishState.message),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .padding(horizontal = 14.dp),
                    )
                }
            }
            item(key = "qzone-composer-input") {
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 10.dp)
                        .defaultMinSize(minHeight = 80.dp)
                        .background(scheme.surfaceContainerHigh, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    minLines = 2,
                    maxLines = 4,
                    decorationBox = { innerTextField ->
                        if (draft.isBlank()) {
                            Text(
                                stringResource(R.string.qzone_compose_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.outline,
                            )
                        }
                        innerTextField()
                    },
                )
            }
            item(key = "qzone-composer-media") {
                Button(
                    onClick = onPickMedia,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    transformation = SurfaceTransformation(transformationSpec),
                    contentPadding = ButtonDefaults.ButtonWithLargeIconContentPadding,
                    icon = {
                        Icon(
                            Icons.Default.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.qzone_select_image),
                            modifier = Modifier.size(ButtonDefaults.LargeIconSize),
                        )
                    },
                ) {
                    Text(if (selectedUris.isEmpty()) stringResource(R.string.qzone_add_image) else stringResource(R.string.qzone_selected_images, selectedUris.size))
                }
            }
        }
    }
}
