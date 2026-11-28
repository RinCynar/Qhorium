package rj.qmce.lite.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import rj.qmce.lite.data.chat.PttMediaRef
import rj.qmce.lite.ui.screens.MessageStatusIndicator
import rj.qmce.lite.ui.screens.VoiceIdleStatus
import rj.qmce.lite.ui.screens.isTextOnlyMessage
import rj.qmce.lite.ui.screens.messageStatusIndicator
import rj.qmce.lite.ui.screens.voiceIdleStatus
import rj.qmce.lite.viewmodel.ChatDetailViewModel.MessageContent
import rj.qmce.lite.viewmodel.ChatDetailViewModel.UiMsg

/**
 * Behavioral tests for the send-lifecycle status mapping and voice progress
 * decisions rendered by [rj.qmce.lite.ui.screens.MessageBubble] and
 * [rj.qmce.lite.ui.screens.VoiceMessageContent]. Messages are instantiated as
 * real [UiMsg] / [MessageContent] values so the four cases are exercised
 * through the production decision logic, not by reading source text.
 */
class SendLifecycleSourceTest {

    private fun text(value: String) = MessageContent.Text(value)

    private fun image() = MessageContent.Image(
        elementId = 101L,
        localPaths = emptyList(),
        sourcePath = null,
        thumbnailPaths = emptyList(),
        width = 120,
        height = 120,
        transferStatus = null,
        isLoading = false,
        loadError = null,
    )

    private fun video() = MessageContent.Video(
        elementId = 102L,
        filePath = null,
        thumbnailPaths = emptyList(),
        width = 120,
        height = 120,
        durationSeconds = 6,
        progress = null,
        transferStatus = null,
    )

    private fun voice(progress: Int?) = MessageContent.Voice(
        media = PttMediaRef(
            messageId = 103L,
            elementId = 104L,
            filePath = null,
            md5Hex = "voice-md5",
            fileName = "voice",
            importRichMediaContext = null,
            fileUuid = null,
            durationSeconds = 3,
            playState = null,
        ),
        progress = progress,
        transferStatus = null,
        transcript = null,
    )

    private fun message(
        status: Int,
        contents: List<MessageContent>,
        isSelf: Boolean = true,
    ): UiMsg = UiMsg(
        stableKey = "key-${contents.size}",
        msgId = 1L,
        msgSeq = 1L,
        senderUid = if (isSelf) "self" else "peer",
        senderNick = "",
        time = 0L,
        peerUid = "peer",
        chatType = 1,
        guildId = "",
        dmFlag = 0,
        contents = contents,
        text = contents.filterIsInstance<MessageContent.Text>().joinToString("") { it.value },
        isSelf = isSelf,
        status = status,
    )

    // --- Case 1: completed pure text ---

    @Test
    fun completedPureTextMessageMapsToSentIndicator() {
        val msg = message(status = 2, contents = listOf(text("hello")))

        assertTrue(isTextOnlyMessage(msg.contents))
        assertEquals(MessageStatusIndicator.SENT, messageStatusIndicator(msg))
    }

    @Test
    fun pureTextMessageStatusTransitionsAcrossSendLifecycle() {
        val contents = listOf(text("hello"))

        assertEquals(MessageStatusIndicator.SENDING, messageStatusIndicator(message(1, contents)))
        assertEquals(MessageStatusIndicator.SENT, messageStatusIndicator(message(2, contents)))
        assertEquals(MessageStatusIndicator.FAILED, messageStatusIndicator(message(3, contents)))
        assertEquals(MessageStatusIndicator.FAILED, messageStatusIndicator(message(9, contents)))
    }

    // --- Case 2: mixed text + image/video does not show the sent badge ---

    @Test
    fun completedMixedTextAndImageDoesNotMapToSentIndicator() {
        val msg = message(status = 2, contents = listOf(text("hi"), image()))

        assertFalse(isTextOnlyMessage(msg.contents))
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(msg))
    }

    @Test
    fun completedMixedTextAndVideoDoesNotMapToSentIndicator() {
        val msg = message(status = 2, contents = listOf(text("hi"), video()))

        assertFalse(isTextOnlyMessage(msg.contents))
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(msg))
    }

    // --- Case 3: media-only messages are unchanged (no sent badge) ---

    @Test
    fun completedImageOnlyMessageDoesNotMapToSentIndicator() {
        val msg = message(status = 2, contents = listOf(image()))

        assertFalse(isTextOnlyMessage(msg.contents))
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(msg))
    }

    @Test
    fun completedVideoOnlyMessageDoesNotMapToSentIndicator() {
        val msg = message(status = 2, contents = listOf(video()))

        assertFalse(isTextOnlyMessage(msg.contents))
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(msg))
    }

    @Test
    fun completedVoiceMessageDoesNotMapToSentIndicator() {
        val msg = message(status = 2, contents = listOf(voice(progress = null)))

        assertFalse(isTextOnlyMessage(msg.contents))
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(msg))
    }

    @Test
    fun incomingMessageNeverMapsToASelfIndicator() {
        val msg = message(status = 2, contents = listOf(text("hi")), isSelf = false)

        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(msg))
    }

    @Test
    fun emptyContentsIsNotTextOnly() {
        assertFalse(isTextOnlyMessage(emptyList()))
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(message(2, emptyList())))
    }

    // --- Case 4: late voice progress after completion (production completion lookup route) ---

    @Test
    fun completedVoiceWithClearedProgressFallsBackToTapToPlay() {
        // After a voice message completes its md5 is registered in the production
        // completion lookup and its progress is cleared to null, so a late progress
        // notify arriving afterwards must not resurrect a stale progress label. Drive the
        // actual ChatDetailViewModel completion lookup and message-progress notification
        // route through VoiceProgressTracker, the route applyRichMediaNotify uses.
        val tracker = VoiceProgressTracker()
        tracker.markVoiceComplete("voice-md5-completed")
        val completed = voice(progress = null)

        // A late notify arrives after completion, carrying a stale progress value.
        val lateNotifyProgress = 60

        val resultingProgress = tracker.progressAfterNotify(
            voiceMd5 = "voice-md5-completed",
            currentProgress = completed.progress,
            notifyProgress = lateNotifyProgress,
        )

        assertEquals(null, resultingProgress)
        assertEquals(VoiceIdleStatus.TapToPlay, voiceIdleStatus(resultingProgress, error = null))
    }

    @Test
    fun voiceProgressNotifyBeforeCompletionAppliesNotifyProgress() {
        // Before completion the voice md5 is absent from the production completion
        // lookup, so a notify's progress is applied and the progress label is shown.
        val tracker = VoiceProgressTracker()
        val pending = voice(progress = 0)

        val resultingProgress = tracker.progressAfterNotify(
            voiceMd5 = "voice-md5-pending",
            currentProgress = pending.progress,
            notifyProgress = 40,
        )

        assertEquals(40, resultingProgress)
        assertEquals(VoiceIdleStatus.Progress(40), voiceIdleStatus(resultingProgress, error = null))
    }

    @Test
    fun lateVoiceProgressNotifyCannotRestoreTransferringZeroAfterCompletion() {
        // Core production scenario: a voice completes send, then a late notify carrying
        // progress 0 arrives. The actual completion lookup must keep progress null so the
        // voice does not fall back to a transferring 0% label.
        val tracker = VoiceProgressTracker()
        tracker.markVoiceComplete("voice-md5-completed")

        val afterCompletion = tracker.progressAfterNotify(
            voiceMd5 = "voice-md5-completed",
            currentProgress = null,
            notifyProgress = 0,
        )

        assertEquals(null, afterCompletion)
        assertEquals(VoiceIdleStatus.TapToPlay, voiceIdleStatus(afterCompletion, error = null))
    }

    @Test
    fun voiceProgressNotifyWithoutProgressLeavesUncompletedUnchanged() {
        // A notify that carries no progress leaves an uncompleted voice's progress
        // unchanged; a completed voice is still cleared to null.
        val tracker = VoiceProgressTracker()

        val unchanged = tracker.progressAfterNotify(
            voiceMd5 = "voice-md5-pending",
            currentProgress = 30,
            notifyProgress = null,
        )
        assertEquals(30, unchanged)
        assertEquals(VoiceIdleStatus.Progress(30), voiceIdleStatus(unchanged, error = null))

        tracker.markVoiceComplete("voice-md5-completed")
        val cleared = tracker.progressAfterNotify(
            voiceMd5 = "voice-md5-completed",
            currentProgress = 30,
            notifyProgress = null,
        )
        assertEquals(null, cleared)
        assertEquals(VoiceIdleStatus.TapToPlay, voiceIdleStatus(cleared, error = null))
    }

    @Test
    fun voiceWithPendingProgressStillShowsProgressLabel() {
        // Before completion a non-null progress still drives the progress label.
        val pending = voice(progress = 0)
        assertEquals(VoiceIdleStatus.Progress(0), voiceIdleStatus(pending.progress, error = null))

        val half = voice(progress = 40)
        assertEquals(VoiceIdleStatus.Progress(40), voiceIdleStatus(half.progress, error = null))
    }

    @Test
    fun voiceWithErrorShowsErrorLabelRegardlessOfProgress() {
        val failed = voice(progress = null)

        assertEquals(
            VoiceIdleStatus.ErrorLabel("boom"),
            voiceIdleStatus(failed.progress, error = "boom"),
        )
    }
}
