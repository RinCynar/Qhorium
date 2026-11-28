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
    fun sendAckUpdatesOpenChatByContentAndGuardsVoiceProgress() {
        val source = File("src/main/java/rj/qmce/lite/viewmodel/ChatDetailViewModel.kt").readText()

        val refresh = source.substringAfter("private fun mergeSentMessageIntoOpenChat(")
            .substringBefore("private fun sameMessageKey(")
        assertTrue(refresh.contains("isSameSentContent"))
        assertTrue(refresh.contains("message.sendStatus = 2"))
        assertTrue(refresh.contains("completedVoiceMd5s"))

        val richMedia = source.substringAfter("private fun applyRichMediaNotify(")
            .substringBefore("private fun runWhenMessageServiceReady")
        assertTrue(richMedia.contains("completedVoiceMd5s"))
    }
}
