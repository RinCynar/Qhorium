package rj.qmce.lite.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import rj.qmce.lite.R
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import rj.qmce.lite.data.reporting.OfficialReportBridge
import rj.qmce.lite.data.reporting.OfficialReportTargetBox
import rj.qmce.lite.ui.wear.QmceListHeader
import rj.qmce.lite.viewmodel.ChatDetailViewModel
import java.io.File
import java.net.URLConnection

data class MessageAction(
    val id: String,
    val label: String,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val icon: ImageVector? = null,
    val labelRes: Int = 0,
)

data class MessageActionContext(
    val isLastMessage: Boolean = false,
    val previousMessage: ChatDetailViewModel.UiMsg? = null,
)

object MessageActionResolver {
    fun resolve(
        message: ChatDetailViewModel.UiMsg,
        context: MessageActionContext = MessageActionContext()
    ): List<MessageAction> = buildList {
        val contents = message.contents

        if (message.msgId > 0L) {
            add(MessageAction("quote", "Quote", icon = Icons.Default.FormatQuote, labelRes = R.string.chat_action_quote))
            add(MessageAction("reply", "Reply", icon = Icons.AutoMirrored.Filled.Reply, labelRes = R.string.chat_action_reply))
        }

        val mediaFile = message.firstLocalMediaFile()
        if (mediaFile != null) {
            add(MessageAction("save_media", "Save", icon = Icons.Default.Save, labelRes = R.string.chat_action_save_media))
            add(MessageAction("save_sticker", "Save as Sticker", icon = Icons.Default.Favorite, labelRes = R.string.chat_action_save_sticker))
            add(MessageAction("share_media", "Share", icon = Icons.Default.Share, labelRes = R.string.chat_action_share_media))
        }

        val copyable = contents.copyableText()
        if (copyable.isNotBlank()) {
            add(MessageAction("repeat", "+1", icon = Icons.Default.Repeat, labelRes = R.string.chat_action_repeat))
            add(MessageAction("copy", "Copy All", icon = Icons.Default.ContentCopy, labelRes = R.string.chat_action_copy))
            if (copyable.length > 8) {
                add(MessageAction("read_text", "Segmented Select", icon = Icons.Default.TextFields, labelRes = R.string.chat_action_read_text))
            }
            add(MessageAction("share_text", "System Share", icon = Icons.Default.Share, labelRes = R.string.chat_action_share_text))
        }

        if (message.isSelf && copyable.isNotBlank()) {
            add(MessageAction("edit", "Edit", labelRes = R.string.chat_action_edit))
        }

        val hasForwardableContent = copyable.isNotBlank() ||
                contents.any {
                    it is ChatDetailViewModel.MessageContent.Image ||
                            it is ChatDetailViewModel.MessageContent.Video
                }
        if (hasForwardableContent) {
            add(MessageAction("forward", "Forward", labelRes = R.string.chat_action_forward))
        }
        add(MessageAction("multi_select", "Select Multiple", icon = Icons.AutoMirrored.Filled.FormatListBulleted, labelRes = R.string.chat_action_multi_select))

        val hasMedia = contents.any {
            it is ChatDetailViewModel.MessageContent.Image ||
                    it is ChatDetailViewModel.MessageContent.Video
        }
        if (hasMedia) add(MessageAction("view_media", "View Media", labelRes = R.string.chat_action_view_media))

        if (contents.any { it is ChatDetailViewModel.MessageContent.Forward }) {
            add(MessageAction("forward_detail", "View History", labelRes = R.string.chat_action_forward_detail))
        }

        contents.filterIsInstance<ChatDetailViewModel.MessageContent.Voice>()
            .firstOrNull()
            ?.let { voice ->
                val ptt = voice.media.pttElement
                if (voice.transcript.isNullOrBlank() && ptt?.canConvert2Text == true) {
                    add(MessageAction("translate_text", "To Text", icon = Icons.Default.TextFields, labelRes = R.string.chat_action_translate_text))
                }
            }

        if (message.isSelf && message.status == 2) {
            add(MessageAction("recall", "Recall", destructive = true, icon = Icons.AutoMirrored.Filled.Undo, labelRes = R.string.chat_action_recall))
        }

        add(MessageAction("delete", "Delete", destructive = true, icon = Icons.Default.Delete, labelRes = R.string.chat_action_delete))
    }

    fun copyableText(message: ChatDetailViewModel.UiMsg): String = message.contents.copyableText()
}

private fun List<ChatDetailViewModel.MessageContent>.copyableText(): String =
    filterIsInstance<ChatDetailViewModel.MessageContent.Text>()
        .joinToString("") { it.value }
        .ifBlank {
            filterIsInstance<ChatDetailViewModel.MessageContent.Card>()
                .joinToString("\n") {
                    listOf(it.title, it.description).filter(String::isNotBlank).joinToString("\n")
                }
        }
        .ifBlank {
            buildList {
                filterIsInstance<ChatDetailViewModel.MessageContent.Wallet>().forEach {
                    add(
                        listOf(it.title, it.description, it.notice).filterNotNull()
                            .filter(String::isNotBlank).joinToString("\n")
                    )
                }
            }.filter(String::isNotBlank).joinToString("\n")
        }
        .ifBlank {
            filterIsInstance<ChatDetailViewModel.MessageContent.File>()
                .firstOrNull()?.name.orEmpty()
        }

@Composable
fun MessageActionsScreen(
    message: ChatDetailViewModel.UiMsg,
    context: MessageActionContext = MessageActionContext(),
    onBack: () -> Unit,
    onAction: (MessageAction, android.view.View) -> Unit,
) {
    val actions = MessageActionResolver.resolve(message, context)
    BackHandler(onBack = onBack)

    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val scheme = MaterialTheme.colorScheme
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.background),
            contentPadding = contentPadding,
        ) {
            item(key = "message-actions-header") {
                QmceListHeader(
                    text = stringResource(R.string.chat_action_title),
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            actions.forEachIndexed { index, action ->
                item(key = "message-action:$index:${action.id}") {
                    OfficialReportTargetBox(
                        key = "long-action:${message.stableKey}:$index:${action.id}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        elementId = action.officialElementId(),
                        params = mapOf("msg_id" to message.msgId.toString()),
                        reuseIdentifier = message.stableKey,
                    ) { reportTarget ->
                        Button(
                            onClick = { onAction(action, reportTarget) },
                            enabled = action.enabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            colors = if (action.destructive) ButtonDefaults.buttonColors(
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                            ) else ButtonDefaults.filledTonalButtonColors(),
                            transformation = SurfaceTransformation(transformationSpec),
                            icon = action.icon?.let { actionIcon ->
                                { Icon(actionIcon, contentDescription = null) }
                            },
                        ) {
                            Text(if (action.labelRes != 0) stringResource(action.labelRes) else action.label)
                        }
                    }
                }
            }
        }
    }
}

private fun MessageAction.officialElementId(): String? = when (id) {
    "read_text" -> OfficialReportBridge.ElementIds.TO_TEXT
    "delete" -> OfficialReportBridge.ElementIds.DELETED
    "recall" -> OfficialReportBridge.ElementIds.REVOCATION
    else -> null
}

fun copyMessageText(context: Context, text: String) {
    if (text.isBlank()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.chat_action_clip_label), text))
    Toast.makeText(context, context.getString(R.string.common_copied), Toast.LENGTH_SHORT).show()
}

fun shareMessageText(context: Context, text: String) {
    if (text.isBlank()) return
    runCatching {
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text),
                context.getString(R.string.chat_action_share_message),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.chat_action_no_share_app), Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun MessageTextReaderScreen(
    text: String,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    BackHandler(onBack = onDismiss)
    QmceScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = contentPadding,
        ) {
            item(key = "reader-text") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { copyMessageText(context, text) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.chat_action_copy_all))
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        Text(stringResource(R.string.common_back))
                    }
                }
            }
        }
    }
}

fun openHttpLink(context: Context, url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    if (uri.scheme !in setOf("http", "https")) return false
    return runCatching {
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                uri
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)
}

fun shareLocalMedia(context: Context, file: File) {
    if (!file.isFile) return
    Thread {
        runCatching {
            val sharedFile = copyForExternalAccess(context, file)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                sharedFile
            )
            postOnMain {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND)
                            .setType(contentTypeFor(sharedFile))
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        context.getString(R.string.chat_action_share_media_title),
                    ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            }
        }.onFailure {
            postOnMain { Toast.makeText(context, context.getString(R.string.chat_action_share_failed), Toast.LENGTH_SHORT).show() }
        }
    }.start()
}

fun shareMessageBatch(context: Context, text: String, files: List<File>) {
    val sourceFiles = files.filter { file -> file.isFile }.distinctBy { file -> file.absolutePath }
    if (sourceFiles.isEmpty()) {
        shareMessageText(context, text)
        return
    }
    Thread {
        val sharedUris = sourceFiles.mapNotNull { source ->
            runCatching {
                val sharedFile = copyForExternalAccess(context, source)
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    sharedFile,
                )
            }.getOrNull()
        }
        postOnMain {
            if (sharedUris.isEmpty()) {
                if (text.isNotBlank()) shareMessageText(context, text)
                else Toast.makeText(context, context.getString(R.string.chat_action_no_cached_media), Toast.LENGTH_SHORT).show()
                return@postOnMain
            }
            runCatching {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND_MULTIPLE)
                            .setType("*/*")
                            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(sharedUris))
                            .putExtra(Intent.EXTRA_TEXT, text.takeIf(String::isNotBlank))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        context.getString(R.string.chat_action_share_message),
                    ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.chat_action_no_share_app), Toast.LENGTH_SHORT).show()
            }
            if (sharedUris.size != sourceFiles.size) {
                Toast.makeText(context, context.getString(R.string.chat_action_media_skipped), Toast.LENGTH_SHORT).show()
            }
        }
    }.start()
}

fun openLocalFile(context: Context, file: File) {
    if (!file.isFile) return
    Thread {
        runCatching {
            val sharedFile = copyForExternalAccess(context, file)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                sharedFile
            )
            postOnMain {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, contentTypeFor(sharedFile))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            }
        }.onFailure {
            postOnMain { Toast.makeText(context, context.getString(R.string.chat_action_open_failed), Toast.LENGTH_SHORT).show() }
        }
    }.start()
}

private fun postOnMain(action: () -> Unit) {
    Handler(Looper.getMainLooper()).post(action)
}

private fun copyForExternalAccess(context: Context, source: File): File {
    val sharedDir = File(context.cacheDir, "shared-media").apply { mkdirs() }
    val suffix = source.extension.takeIf { it.isNotBlank() }?.let { ".${it.take(12)}" }.orEmpty()
    val sharedFile = File(sharedDir, "media_${System.currentTimeMillis()}$suffix")
    source.inputStream().use { input -> sharedFile.outputStream().use(input::copyTo) }
    return sharedFile
}

private fun contentTypeFor(file: File): String =
    URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream"

fun ChatDetailViewModel.UiMsg.firstLocalMediaFile(): File? =
    localMediaFiles().firstOrNull()

fun ChatDetailViewModel.UiMsg.localMediaFiles(): List<File> =
    contents.flatMap { content ->
        when (content) {
            is ChatDetailViewModel.MessageContent.Image -> {
                (content.localPaths + content.thumbnailPaths + listOfNotNull(content.sourcePath))
                    .map { File(it.removePrefix("file://")) }
                    .filter(File::isFile)
            }

            is ChatDetailViewModel.MessageContent.Video -> {
                listOfNotNull(content.filePath)
                    .map { File(it.removePrefix("file://")) }
                    .filter(File::isFile)
            }

            else -> emptyList()
        }
    }.distinctBy { file -> file.absolutePath }
