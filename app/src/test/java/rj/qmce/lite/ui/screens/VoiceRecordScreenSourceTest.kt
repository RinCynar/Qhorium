package rj.qmce.lite.ui.screens

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VoiceRecordScreenSourceTest {
    @Test
    fun unavailableVadLeavesAudioAndDraftReadyForRecovery() {
        val source = File("src/main/java/rj/qmce/lite/ui/screens/VoiceRecordScreen.kt").readText()
        val translation = source.substringAfter("fun startTranslation(state: VoiceRecordState.Ready)")
            .substringBefore("fun sendReadyVoice(")
        val missingVad = translation.substringAfter("if (!vadAvailable()) {")
            .substringBefore("        val service = translationService()")

        assertTrue(missingVad.contains("state.copy(errorMessage = null, errorResId = R.string.voice_record_convert_failed)"))
        assertTrue(missingVad.contains("return"))
        assertTrue(!missingVad.contains("state.file.delete()"))
        assertTrue(!missingVad.contains("state.pcmFile.delete()"))
        assertTrue(source.contains("Class.forName(\"com.wx.voice.vad.WXVad\", false, context.classLoader)"))
    }
}
