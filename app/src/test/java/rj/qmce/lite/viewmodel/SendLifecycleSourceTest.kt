package rj.qmce.lite.viewmodel

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SendLifecycleSourceTest {
    @Test
    fun emptyChatTimelineStillProvidesScaffoldContentAndInputAction() {
        val source = File("src/main/java/rj/qmce/lite/ui/screens/ChatDetailScreen.kt").readText()
        val chatTimeline = source.substringAfter("TransformingLazyColumn(\n                                modifier = Modifier.fillMaxSize(),")
            .substringBefore("val showScrollToBottom")

        assertTrue(chatTimeline.contains("if (timelineItems.isEmpty())"))
        assertTrue(chatTimeline.contains("item(key = \"empty-chat-timeline\")"))
        assertTrue(chatTimeline.contains("items(\n                                    items = timelineItems"))

        val scaffold = source.substringAfter("QmceScreenScaffold(\n                                scrollState = listState,")
            .substringBefore("val showScrollToBottom")
        assertTrue(scaffold.contains("edgeButton = {"))
        assertTrue(scaffold.contains("onClick = onOpenComposerMenu"))
    }

    @Test
    fun sendAcknowledgementsRefreshOnlyTextAndVoiceInOpenChat() {
        val source = File("src/main/java/rj/qmce/lite/viewmodel/ChatDetailViewModel.kt").readText()

        val textCallback = source.substringAfter("fun sendText(text: String, replyTarget: ReplyTarget?)")
            .substringBefore("private fun createReplyElement")
        assertTrue(textCallback.contains("mergeSentMessageIntoOpenChat(c, rec)"))

        val voiceCallback = source.substringAfter("fun sendVoice(recordedFile: File")
            .substringBefore("fun sendFile(context: Context")
        assertTrue(voiceCallback.contains("ptt.progress = null"))
        assertTrue(voiceCallback.contains("mergeSentMessageIntoOpenChat(c, rec, ptt.md5HexStr)"))

        val imageCallback = source.substringAfter("fun sendImage(context: Context")
            .substringBefore("fun sendVideo(context: Context")
        val videoCallback = source.substringAfter("fun sendVideo(context: Context")
            .substringBefore("private fun seventyPercent()")
        assertTrue(!imageCallback.contains("mergeSentMessageIntoOpenChat"))
        assertTrue(!videoCallback.contains("mergeSentMessageIntoOpenChat"))
    }

    @Test
    fun openChatRefreshIsSessionAndContactScoped() {
        val source = File("src/main/java/rj/qmce/lite/viewmodel/ChatDetailViewModel.kt").readText()
        val refresh = source.substringAfter("private fun mergeSentMessageIntoOpenChat(")
            .substringBefore("private fun sameMessageKey(")

        assertTrue(refresh.contains("isCurrentSession(session)"))
        assertTrue(refresh.contains("belongsToContact(record, expected)"))
        assertTrue(refresh.contains("mergeMessages(listOf(record), expected)"))
        assertTrue(refresh.contains("if (changed && isCurrentSession(session)) emitMessages()"))
    }

    @Test
    fun sendAckShowsTextCompletedStateAndGuardsVoiceProgress() {
        // Text: a successful send acknowledgement marks the already-open chat
        // item as completed, and the screen renders a visible completed label
        // only for pure-text messages.
        val vmSource = File("src/main/java/rj/qmce/lite/viewmodel/ChatDetailViewModel.kt").readText()
        val refresh = vmSource.substringAfter("private fun mergeSentMessageIntoOpenChat(")
            .substringBefore("private fun sameMessageKey(")
        assertTrue(refresh.contains("message.sendStatus = 2"))

        val screen = File("src/main/java/rj/qmce/lite/ui/screens/ChatDetailScreen.kt").readText()
        val statusBlock = screen.substringAfter("if (message.isSelf && message.status == 1)")
            .substringBefore("Column(\n            modifier = Modifier.widthIn(max = MessageBubbleMaxWidth)")
        assertTrue(statusBlock.contains("message.status == 2"))
        assertTrue(statusBlock.contains("isTextOnlyMessage"))
        assertTrue(statusBlock.contains("R.string.chat_msg_status_sent"))
        assertTrue(statusBlock.contains("Box("))

        // The completion badge is limited to pure-text messages: the predicate
        // requires every content to be Text, so mixed text+image/video and
        // media-only messages are excluded from the badge.
        val textOnlyPredicate = screen.substringAfter("val isTextOnlyMessage")
            .substringBefore("Row(")
        assertTrue(textOnlyPredicate.contains("isNotEmpty"))
        assertTrue(textOnlyPredicate.contains(".all"))
        assertTrue(textOnlyPredicate.contains("MessageContent.Text"))

        // Media-only presentation is unchanged: image/video rendering stays.
        assertTrue(screen.contains("LocalMessageImage("))
        assertTrue(screen.contains("VideoMessageContent("))

        val strings = File("src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("chat_msg_status_sent"))

        // Voice: a later rich-media notify that carries msgRecord must not
        // restore permanent progress 0 on a completed voice message.
        val msgRecordBranch = vmSource.substringAfter("notify.msgRecord?.let { record ->")
            .substringBefore("if (notify.msgId <= 0L || notify.msgElementId <= 0L) return false")
        assertTrue(msgRecordBranch.contains("completedVoiceMd5s"))
    }
}
