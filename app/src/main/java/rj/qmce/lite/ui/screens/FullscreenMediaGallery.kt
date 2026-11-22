package rj.qmce.lite.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import rj.qmce.lite.R
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rj.qmce.lite.data.media.MediaStoreSaver
import rj.qmce.lite.ui.theme.LocalQmceAdaptive
import java.io.File
import kotlin.math.abs

@Composable
fun FullscreenMediaGallery(
    media: List<ViewerMedia>,
    initialPage: Int = 0,
    onDismiss: () -> Unit,
) {
    if (media.isEmpty()) return
    BackHandler(onBack = onDismiss)
    val safeInitialPage = initialPage.coerceIn(0, (media.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeInitialPage,
        pageCount = { media.size },
    )
    val topInset = LocalQmceAdaptive.current.screenContentPadding.calculateTopPadding()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val mediaStoreSaver = remember { MediaStoreSaver() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            GalleryMediaPage(
                media = media[page],
                onDismiss = onDismiss,
                onSave = { target ->
                    val sourceStr = when (val m = target.model) {
                        is File -> m.absolutePath
                        is String -> m
                        else -> target.key
                    }
                    coroutineScope.launch {
                        val result = withContext(Dispatchers.IO) {
                            mediaStoreSaver.saveImage(context, sourceStr)
                        }
                        result.fold(
                            onSuccess = {
                                Toast.makeText(context, context.getString(R.string.common_saved_to_album), Toast.LENGTH_SHORT).show()
                            },
                            onFailure = {
                                Toast.makeText(context, context.getString(R.string.common_save_failed), Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                },
            )
        }
        if (media.size > 1) {
            Text(
                text = "${pagerState.currentPage + 1}/${media.size}",
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topInset),
            )
        }
    }
}

@Composable
private fun GalleryMediaPage(
    media: ViewerMedia,
    onDismiss: () -> Unit,
    onSave: (ViewerMedia) -> Unit,
) {
    var scale by remember(media.key) { mutableFloatStateOf(1f) }
    var offsetX by remember(media.key) { mutableFloatStateOf(0f) }
    var offsetY by remember(media.key) { mutableFloatStateOf(0f) }
    var loaded by remember(media.key) { mutableStateOf(false) }
    var dismissDrag by remember(media.key) { mutableFloatStateOf(0f) }
    val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 4f)
        if (scale <= 1.01f) {
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        } else {
            offsetX += panChange.x
            offsetY += panChange.y
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(media.key) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            scale = 2f
                        }
                    },
                    onTap = {
                        onDismiss()
                    },
                    onLongPress = {
                        onSave(media)
                    },
                )
            }
            .pointerInput(media.key, scale) {
                if (scale > 1.05f) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (abs(dismissDrag) > 96f) onDismiss()
                        dismissDrag = 0f
                    },
                    onDragCancel = { dismissDrag = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dismissDrag += dragAmount
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = media.model,
            contentDescription = media.description,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY + (if (scale <= 1.01f) dismissDrag * 0.35f else 0f)
                }
                .transformable(transformState),
            contentScale = ContentScale.Fit,
            onSuccess = { loaded = true },
            onError = { loaded = true },
        )
        if (!loaded) {
            CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
        }
    }
}
