package rj.qmce.lite.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.material3.ArcProgressIndicator
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ButtonGroup
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.KeepScreenOn
import androidx.wear.compose.material3.MaterialTheme
import rj.qmce.lite.R
import rj.qmce.lite.ui.wear.QmceScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.touchTargetAwareSize
import com.tencent.mobileqq.ptt.IQQRecorder
import com.tencent.mobileqq.ptt.IQQRecorderUtils
import com.tencent.mobileqq.qroute.QRoute
import com.tencent.mobileqq.utils.RecordParams
import com.tencent.mobileqq.utils.RecordParams.RecorderParam
import com.tencent.qqnt.watch.ptt.AudioFileWriterNT
import com.tencent.qqnt.watch.ptt.PttRecordCallback
import com.tencent.qqnt.watch.ptt.api.ITranslateTextService
import rj.qmce.lite.data.chat.TranslateTextCallbackBridge
import kotlinx.coroutines.delay
import mqq.app.MobileQQ
import rj.qmce.lite.data.emotion.EmotionSdkAccess
import java.io.File

private sealed interface VoiceRecordState {
    data object Idle : VoiceRecordState
    data object Recording : VoiceRecordState
    data object Finalizing : VoiceRecordState
    data class Ready(
        val file: File,
        val pcmFile: File,
        val durationMillis: Long,
        val formatType: Int,
        val errorMessage: String? = null,
        val errorResId: Int? = null,
    ) : VoiceRecordState

    data class Translating(
        val file: File,
        val pcmFile: File,
        val durationMillis: Long,
        val formatType: Int,
        val text: String,
    ) : VoiceRecordState

    data class Transcribed(
        val file: File,
        val pcmFile: File,
        val durationMillis: Long,
        val formatType: Int,
        val text: String,
    ) : VoiceRecordState

    data class Error(val message: String? = null, val messageResId: Int? = null) : VoiceRecordState
}

@Composable
fun VoiceRecordScreen(
    onSendVoice: (File, Long, Int) -> Unit,
    onBack: () -> Unit,
    onTranscribedText: (String) -> Unit = {},
    isGroup: Boolean = false,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var recorder by remember { mutableStateOf<IQQRecorder?>(null) }
    var recordState by remember { mutableStateOf<VoiceRecordState>(VoiceRecordState.Idle) }
    var elapsedMillis by remember { mutableLongStateOf(0L) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var discardWhenFinished by remember { mutableStateOf(false) }
    var translationTaskKey by remember { mutableStateOf<String?>(null) }
    var translationRequestId by remember { mutableLongStateOf(0L) }

    fun beginRecording() {
        if (recordState !is VoiceRecordState.Idle && recordState !is VoiceRecordState.Error) return
        runCatching {
            val recorderParam = RecordParams.b(MobileQQ.sMobileQQ.peekAppRuntime(), false)
            val baseDir = context.getExternalFilesDir("audio") ?: File(context.cacheDir, "audio")
            val recordingDir = File(baseDir, if (recorderParam.d == 1) "silk" else "amr")
            recordingDir.mkdirs()
            val outputPath = File(recordingDir, "voice_${System.currentTimeMillis()}").absolutePath
            val pcmPath = File(baseDir, "pcmforvad.pcm").absolutePath

            val callback = object : IQQRecorder.OnQQRecorderListener {
                override fun a() = Unit
                override fun b(path: String?, recorderParam: RecorderParam?) = Unit
                override fun c(): Int = 250
                override fun d(state: Int) = Unit

                override fun e(
                    path: String?,
                    slice: ByteArray?,
                    size: Int,
                    maxAmplitude: Int,
                    time: Double,
                    recorderParam: RecorderParam?,
                ) = Unit

                override fun f(path: String?, recorderParam: RecorderParam?) = Unit
                override fun g(path: String?, recorderParam: RecorderParam?) = Unit

                override fun h(path: String?, recorderParam: RecorderParam?, totalTime: Double) {
                    mainHandler.post {
                        recorder = null
                        val file = path?.let(::File)
                        if (discardWhenFinished) {
                            file?.delete()
                            discardWhenFinished = false
                            recordState = VoiceRecordState.Idle
                            elapsedMillis = 0L
                        } else if (file?.isFile == true && file.length() > 0L) {
                            recordState = VoiceRecordState.Ready(
                                file = file,
                                pcmFile = File(pcmPath),
                                durationMillis = totalTime.toLong().coerceAtLeast(0L),
                                formatType = if (recorderParam?.d == 1) 1 else 0,
                            )
                        } else {
                            recordState = VoiceRecordState.Error(messageResId = R.string.voice_record_file_failed)
                        }
                    }
                }

                override fun i(path: String?, recorderParam: RecorderParam?, error: String?) {
                    mainHandler.post {
                        if (recordState is VoiceRecordState.Recording || recordState is VoiceRecordState.Finalizing) {
                            recorder = null
                            recordState = if (error.isNullOrBlank()) {
                                VoiceRecordState.Error(messageResId = R.string.voice_record_failed)
                            } else {
                                VoiceRecordState.Error(message = error)
                            }
                        }
                    }
                }

                override fun j(path: String?, recorderParam: RecorderParam?): Int = -1
            }
            val pttCallback = PttRecordCallback(null, AudioFileWriterNT(null)).also { callbackHolder ->
                EmotionSdkAccess.setPttRecordPanel(callbackHolder, callback)
            }
            val newRecorder = QRoute.api(IQQRecorderUtils::class.java).createQQRecorder(context)
            newRecorder.d(recorderParam)
            newRecorder.c(pcmPath)
            newRecorder.f(pttCallback)
            newRecorder.a(outputPath)
            recorder = newRecorder
            discardWhenFinished = false
            startedAt = SystemClock.elapsedRealtime()
            elapsedMillis = 0L
            recordState = VoiceRecordState.Recording
        }.onFailure {
            recorder = null
            recordState = VoiceRecordState.Error(
                message = context.getString(
                    R.string.voice_record_cannot_start,
                    it.message ?: context.getString(R.string.voice_record_unknown_error),
                )
            )
        }
    }

    fun stopRecording(discard: Boolean) {
        if (recordState !is VoiceRecordState.Recording) return
        discardWhenFinished = discard
        recordState = VoiceRecordState.Finalizing
        val activeRecorder = recorder
        recorder = null
        runCatching { activeRecorder?.stop() }.onFailure {
            recordState = VoiceRecordState.Error(
                message = context.getString(
                    R.string.voice_record_cannot_stop,
                    it.message ?: context.getString(R.string.voice_record_unknown_error),
                )
            )
        }
    }

    fun translationService(): ITranslateTextService? = runCatching {
        MobileQQ.sMobileQQ.peekAppRuntime()
            .getRuntimeService(ITranslateTextService::class.java, "")
    }.getOrNull()

    fun vadAvailable(): Boolean = runCatching {
        Class.forName("com.wx.voice.vad.WXVad", false, context.classLoader)
    }.isSuccess

    fun cancelTranslation() {
        translationRequestId++
        translationTaskKey?.let { key ->
            runCatching { translationService()?.cancelTask(key) }
        }
        translationTaskKey = null
        val state = recordState as? VoiceRecordState.Translating ?: return
        recordState = VoiceRecordState.Ready(
            file = state.file,
            pcmFile = state.pcmFile,
            durationMillis = state.durationMillis,
            formatType = state.formatType,
        )
    }

    fun startTranslation(state: VoiceRecordState.Ready) {
        if (!state.pcmFile.isFile || state.pcmFile.length() <= 0L) {
            recordState = state.copy(errorMessage = null, errorResId = R.string.voice_record_pcm_missing)
            return
        }
        if (!vadAvailable()) {
            recordState = state.copy(errorMessage = null, errorResId = R.string.voice_record_convert_failed)
            return
        }
        val service = translationService()
        if (service == null) {
            recordState = state.copy(errorMessage = null, errorResId = R.string.voice_record_service_unavailable)
            return
        }
        val requestId = translationRequestId + 1L
        translationRequestId = requestId
        translationTaskKey = null
        recordState = VoiceRecordState.Translating(
            file = state.file,
            pcmFile = state.pcmFile,
            durationMillis = state.durationMillis,
            formatType = state.formatType,
            text = "",
        )
        runCatching {
            service.translateText(
                isGroup,
                state.pcmFile,
                state.file,
                object : TranslateTextCallbackBridge() {
                    override fun onTranslate(
                        isSuccess: Boolean,
                        isLast: Boolean,
                        text: String,
                        curKey: String,
                    ) {
                        mainHandler.post {
                            if (requestId != translationRequestId) return@post
                            val current = recordState as? VoiceRecordState.Translating
                                ?: return@post
                            if (!isSuccess) {
                                translationTaskKey = null
                                recordState = VoiceRecordState.Ready(
                                    file = current.file,
                                    pcmFile = current.pcmFile,
                                    durationMillis = current.durationMillis,
                                    formatType = current.formatType,
                                    errorMessage = null,
                                    errorResId = R.string.voice_record_convert_failed,
                                )
                                return@post
                            }
                            val updatedText = text.trim()
                            if (isLast) {
                                translationTaskKey = null
                                recordState = if (updatedText.isBlank()) {
                                    VoiceRecordState.Ready(
                                        file = current.file,
                                        pcmFile = current.pcmFile,
                                        durationMillis = current.durationMillis,
                                        formatType = current.formatType,
                                        errorMessage = null,
                                        errorResId = R.string.voice_record_empty_result,
                                    )
                                } else {
                                    VoiceRecordState.Transcribed(
                                        file = current.file,
                                        pcmFile = current.pcmFile,
                                        durationMillis = current.durationMillis,
                                        formatType = current.formatType,
                                        text = updatedText,
                                    )
                                }
                            } else {
                                recordState = current.copy(text = updatedText)
                            }
                        }
                    }
                },
            ).also { key -> translationTaskKey = key }
        }.onFailure {
            if (requestId == translationRequestId) {
                translationTaskKey = null
                recordState = VoiceRecordState.Ready(
                    file = state.file,
                    pcmFile = state.pcmFile,
                    durationMillis = state.durationMillis,
                    formatType = state.formatType,
                    errorMessage = null,
                    errorResId = R.string.voice_record_convert_failed,
                )
            }
        }
    }

    fun sendReadyVoice(state: VoiceRecordState.Ready) {
        onSendVoice(state.file, state.durationMillis, state.formatType)
        state.pcmFile.delete()
        onBack()
    }

    fun cancelReadyVoice(file: File, pcmFile: File) {
        translationRequestId++
        file.delete()
        pcmFile.delete()
        onBack()
    }

    BackHandler(
        enabled = recordState is VoiceRecordState.Ready ||
            recordState is VoiceRecordState.Translating ||
            recordState is VoiceRecordState.Transcribed,
    ) {
        when (val state = recordState) {
            is VoiceRecordState.Ready -> cancelReadyVoice(state.file, state.pcmFile)
            is VoiceRecordState.Translating -> cancelTranslation()
            is VoiceRecordState.Transcribed -> cancelReadyVoice(state.file, state.pcmFile)
            else -> Unit
        }
    }

    fun useTranscribedText(state: VoiceRecordState.Transcribed) {
        state.file.delete()
        state.pcmFile.delete()
        onTranscribedText(state.text)
        onBack()
    }

    fun resetReadyState(state: VoiceRecordState.Ready) {
        state.file.delete()
        state.pcmFile.delete()
        recordState = VoiceRecordState.Idle
        elapsedMillis = 0L
    }

    fun resetTranscribedState(state: VoiceRecordState.Transcribed) {
        state.file.delete()
        state.pcmFile.delete()
        recordState = VoiceRecordState.Idle
        elapsedMillis = 0L
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) beginRecording()
        else recordState = VoiceRecordState.Error(messageResId = R.string.voice_record_no_permission)
    }

    LaunchedEffect(recordState, startedAt) {
        while (recordState is VoiceRecordState.Recording) {
            elapsedMillis = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
            if (elapsedMillis >= 60_000L) {
                stopRecording(discard = false)
                break
            }
            delay(100)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            translationRequestId++
            translationTaskKey?.let { key ->
                runCatching { translationService()?.cancelTask(key) }
            }
            translationTaskKey = null
            if (recordState is VoiceRecordState.Recording || recordState is VoiceRecordState.Finalizing) {
                discardWhenFinished = true
                val activeRecorder = recorder
                recorder = null
                runCatching { activeRecorder?.stop() }
            }
            when (val state = recordState) {
                is VoiceRecordState.Ready -> state.pcmFile.delete()
                is VoiceRecordState.Translating -> state.pcmFile.delete()
                is VoiceRecordState.Transcribed -> state.pcmFile.delete()
                else -> Unit
            }
        }
    }

    fun requestOrStartRecording() {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            beginRecording()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val stateLabel = when (val state = recordState) {
        VoiceRecordState.Idle -> stringResource(R.string.voice_record_status_idle)
        VoiceRecordState.Recording -> stringResource(R.string.voice_record_status_recording)
        VoiceRecordState.Finalizing -> stringResource(R.string.voice_record_status_finalizing)
        is VoiceRecordState.Ready -> state.errorMessage ?: state.errorResId?.let { stringResource(it) } ?: stringResource(R.string.voice_record_status_ready)
        is VoiceRecordState.Translating -> stringResource(R.string.voice_record_status_translating)
        is VoiceRecordState.Transcribed -> stringResource(R.string.voice_record_status_transcribed)
        is VoiceRecordState.Error -> state.message ?: state.messageResId?.let { stringResource(it) } ?: ""
    }
    val hasError = recordState is VoiceRecordState.Error ||
        (recordState as? VoiceRecordState.Ready)?.let { it.errorMessage != null || it.errorResId != null } == true

    // Prevent the watch screen from sleeping while the user is recording/reviewing a voice message.
    KeepScreenOn()

    QmceScreenScaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = if (recordState is VoiceRecordState.Recording) formatVoiceRecordDuration(
                    elapsedMillis
                ) else stateLabel,
                color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            if (recordState is VoiceRecordState.Recording) {
                Text(
                    stringResource(R.string.voice_record_tap_to_stop),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (recordState is VoiceRecordState.Ready) {
                val state = recordState as VoiceRecordState.Ready
                Text(
                    text = formatVoiceRecordDuration(state.durationMillis),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (recordState is VoiceRecordState.Translating) {
                val state = recordState as VoiceRecordState.Translating
                if (state.text.isNotBlank()) {
                    Text(
                        text = state.text,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (recordState is VoiceRecordState.Transcribed) {
                Text(
                    text = (recordState as VoiceRecordState.Transcribed).text,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(18.dp))
            when (recordState) {
                VoiceRecordState.Idle, is VoiceRecordState.Error -> {
                    FilledIconButton(
                        onClick = ::requestOrStartRecording,
                        modifier = Modifier.touchTargetAwareSize(androidx.wear.compose.material3.IconButtonDefaults.LargeButtonSize),
                        colors = androidx.wear.compose.material3.IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.voice_record_cd_start))
                    }
                }

                VoiceRecordState.Recording -> {
                    FilledIconButton(
                        onClick = { stopRecording(discard = false) },
                        modifier = Modifier.touchTargetAwareSize(androidx.wear.compose.material3.IconButtonDefaults.LargeButtonSize),
                        colors = androidx.wear.compose.material3.IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = stringResource(R.string.voice_record_cd_stop))
                    }
                    Spacer(Modifier.height(8.dp))
                    CompactButton(
                        onClick = { stopRecording(discard = true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        icon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.voice_record_cd_cancel)) },
                    )
                }

                VoiceRecordState.Finalizing -> ArcProgressIndicator(
                    modifier = Modifier.size(48.dp),
                )

                is VoiceRecordState.Ready -> {
                    val state = recordState as VoiceRecordState.Ready
                    ButtonGroup(modifier = Modifier.fillMaxWidth()) {
                        val cancelInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = { cancelReadyVoice(state.file, state.pcmFile) },
                            modifier = Modifier.weight(1f).animateWidth(cancelInteraction),
                            interactionSource = cancelInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            icon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_cancel)) },
                        )
                        val translateInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = { startTranslation(state) },
                            modifier = Modifier.weight(1f).animateWidth(translateInteraction),
                            interactionSource = translateInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            icon = { Icon(Icons.Default.TextFields, contentDescription = stringResource(R.string.voice_record_cd_to_text)) },
                        )
                        val sendInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = { sendReadyVoice(state) },
                            modifier = Modifier.weight(1f).animateWidth(sendInteraction),
                            interactionSource = sendInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            icon = {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.common_send),
                                )
                            },
                        )
                    }
                }

                is VoiceRecordState.Translating -> {
                    val state = recordState as VoiceRecordState.Translating
                    ArcProgressIndicator(
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    ButtonGroup(modifier = Modifier.fillMaxWidth()) {
                        val cancelInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = { cancelTranslation() },
                            modifier = Modifier.weight(1f).animateWidth(cancelInteraction),
                            interactionSource = cancelInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            icon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_cancel)) },
                        )
                        CompactButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.weight(1f),
                            icon = { Icon(Icons.Default.TextFields, contentDescription = stringResource(R.string.voice_record_cd_to_text)) },
                        )
                        val sendOriginalInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = {
                                sendReadyVoice(
                                    VoiceRecordState.Ready(
                                        file = state.file,
                                        pcmFile = state.pcmFile,
                                        durationMillis = state.durationMillis,
                                        formatType = state.formatType,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f).animateWidth(sendOriginalInteraction),
                            interactionSource = sendOriginalInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.common_send)) },
                        )
                    }
                }

                is VoiceRecordState.Transcribed -> {
                    val state = recordState as VoiceRecordState.Transcribed
                    ButtonGroup(modifier = Modifier.fillMaxWidth()) {
                        val cancelInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = { cancelReadyVoice(state.file, state.pcmFile) },
                            modifier = Modifier.weight(1f).animateWidth(cancelInteraction),
                            interactionSource = cancelInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            icon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_cancel)) },
                        )
                        val useTextInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = { useTranscribedText(state) },
                            modifier = Modifier.weight(1f).animateWidth(useTextInteraction),
                            interactionSource = useTextInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            icon = { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.voice_record_cd_to_text)) },
                        )
                        val sendOriginalInteraction = remember { MutableInteractionSource() }
                        CompactButton(
                            onClick = {
                                sendReadyVoice(
                                    VoiceRecordState.Ready(
                                        file = state.file,
                                        pcmFile = state.pcmFile,
                                        durationMillis = state.durationMillis,
                                        formatType = state.formatType,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f).animateWidth(sendOriginalInteraction),
                            interactionSource = sendOriginalInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.common_send)) },
                        )
                    }
                }
            }
        }
    }
}

private fun formatVoiceRecordDuration(durationMillis: Long): String {
    val totalSeconds = (durationMillis / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
