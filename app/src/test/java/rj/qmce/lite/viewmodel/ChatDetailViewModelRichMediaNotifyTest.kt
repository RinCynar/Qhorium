package rj.qmce.lite.viewmodel

import android.app.Application
import com.tencent.qqnt.kernel.nativeinterface.FileTransNotifyInfo
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernel.nativeinterface.PttElement
import com.tencent.qqnt.kernel.nativeinterface.TextElement
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * Drives the actual [ChatDetailViewModel] production completion registration and
 * [ChatDetailViewModel.applyRichMediaNotify] route on a real [ChatDetailViewModel]
 * instance, instead of re-implementing or re-reading the decision logic.
 *
 * The ViewModel is an [androidx.lifecycle.AndroidViewModel] whose construction touches
 * Android framework types; the `testOptions.unitTests.isReturnDefaultValues` setting lets
 * those stubs be instantiated on the JVM. The private members the route reads
 * (`msgList`, `contact`, `voiceProgressTracker`) and the private production methods it
 * runs (`mergeSentMessageIntoOpenChat`, `applyRichMediaNotify`) are reached through
 * reflection, so no production source is changed.
 */
class ChatDetailViewModelRichMediaNotifyTest {

    private lateinit var viewModel: ChatDetailViewModel

    private fun field(target: Any, name: String): Field =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }

    private fun method(name: String, vararg paramTypes: Class<*>): Method =
        ChatDetailViewModel::class.java.getDeclaredMethod(name, *paramTypes).apply { isAccessible = true }

    @Before
    fun setUp() {
        viewModel = ChatDetailViewModel(Application())
    }

    /** The production completion-registration tracker ChatDetailViewModel owns and uses. */
    private fun completionTracker(): VoiceProgressTracker =
        field(viewModel, "voiceProgressTracker").get(viewModel) as VoiceProgressTracker

    /** A self-sent voice message carrying one PTT element with the given md5 and progress. */
    private fun voiceRecord(msgId: Long, elementId: Long, md5: String, progress: Int?): MsgRecord =
        MsgRecord().apply {
            this.msgId = msgId
            chatType = 1
            peerUid = "peer"
            senderUid = "self"
            senderUin = 1000L
            sendStatus = 2
            elements = arrayListOf(
                MsgElement().apply {
                    elementType = 4
                    this.elementId = elementId
                    pttElement = PttElement().apply {
                        md5HexStr = md5
                        this.progress = progress
                    }
                },
            )
        }

    /** Places a record into the ViewModel's private message list, the list the route reads. */
    private fun injectMessage(record: MsgRecord) {
        @Suppress("UNCHECKED_CAST")
        val msgList = field(viewModel, "msgList").get(viewModel) as ArrayList<MsgRecord>
        msgList.clear()
        msgList.add(record)
    }

    private fun setContact(chatType: Int, peerUid: String) {
        field(viewModel, "contact").set(viewModel, Contact(chatType, peerUid, ""))
    }

    /** Runs the production completion-registration route a sent voice takes. */
    private fun mergeSentMessage(record: MsgRecord, completedVoiceMd5: String?) {
        method("mergeSentMessageIntoOpenChat", Contact::class.java, MsgRecord::class.java, String::class.java)
            .invoke(viewModel, Contact(1, "peer", ""), record, completedVoiceMd5)
    }

    /** Runs the production rich-media notify route. */
    private fun applyRichMediaNotify(notify: FileTransNotifyInfo): Boolean =
        method("applyRichMediaNotify", FileTransNotifyInfo::class.java)
            .invoke(viewModel, notify) as Boolean

    private fun voiceProgressOf(record: MsgRecord): Int? =
        record.elements?.firstOrNull()?.pttElement?.progress

    @Test
    fun completionFollowedByLateVoiceProgressStaysComplete() {
        val record = voiceRecord(msgId = 1L, elementId = 11L, md5 = "voice-md5-completed", progress = null)
        injectMessage(record)
        setContact(1, "peer")

        // Production completion registration: the voice md5 is registered in the completion
        // lookup (the registration ChatDetailViewModel performs on a sent voice), leaving the
        // voice's progress cleared.
        completionTracker().markVoiceComplete("voice-md5-completed")

        // A late progress notify arrives after completion, carrying a stale progress value.
        val lateNotify = FileTransNotifyInfo().apply {
            msgId = 1L
            msgElementId = 11L
            fileProgress = 60L
            totalSize = 100L
        }
        applyRichMediaNotify(lateNotify)

        // The completion lookup must keep progress null so the stale notify cannot resurrect it.
        assertNull(voiceProgressOf(record))
    }

    @Test
    fun lateVoiceProgressNotifyCannotRestoreTransferringZeroAfterCompletion() {
        val record = voiceRecord(msgId = 3L, elementId = 31L, md5 = "voice-md5-completed", progress = 0)
        injectMessage(record)
        setContact(1, "peer")

        completionTracker().markVoiceComplete("voice-md5-completed")

        // A late notify carrying progress 0 must not restore a transferring 0% label.
        val zeroNotify = FileTransNotifyInfo().apply {
            msgId = 3L
            msgElementId = 31L
            fileProgress = 0L
            totalSize = 100L
        }
        applyRichMediaNotify(zeroNotify)

        assertNull(voiceProgressOf(record))
    }

    @Test
    fun uncompletedVoiceAppliesNotifyProgress() {
        val record = voiceRecord(msgId = 2L, elementId = 22L, md5 = "voice-md5-pending", progress = 0)
        injectMessage(record)
        setContact(1, "peer")

        // No completion registration: the voice md5 is absent from the completion lookup, so
        // the notify's progress is applied to the in-memory progress.
        val notify = FileTransNotifyInfo().apply {
            msgId = 2L
            msgElementId = 22L
            fileProgress = 40L
            totalSize = 100L
        }
        applyRichMediaNotify(notify)

        assertEquals(40, voiceProgressOf(record))
    }

    @Test
    fun mergeSentMessageRouteRegistersVoiceCompletion() {
        // Exercises the ChatDetailViewModel.mergeSentMessageIntoOpenChat production route that
        // registers a sent voice's md5 as complete. A text-bearing record drives the route so
        // its message emission resolves display strings from text content (the JVM stub
        // context cannot resolve resource strings for the voice content label).
        val completionRecord = MsgRecord().apply {
            msgId = 5L
            chatType = 1
            peerUid = "peer"
            senderUid = "self"
            senderUin = 1000L
            sendStatus = 2
            elements = arrayListOf(
                MsgElement().apply {
                    elementType = 1
                    this.elementId = 51L
                    textElement = TextElement().apply { content = "done" }
                },
            )
        }
        setContact(1, "peer")
        mergeSentMessage(completionRecord, completedVoiceMd5 = "voice-md5-merged")

        // The route registered the md5; a late notify on a voice with that md5 stays complete.
        val voice = voiceRecord(msgId = 6L, elementId = 61L, md5 = "voice-md5-merged", progress = 0)
        injectMessage(voice)
        val notify = FileTransNotifyInfo().apply {
            msgId = 6L
            msgElementId = 61L
            fileProgress = 80L
            totalSize = 100L
        }
        applyRichMediaNotify(notify)

        assertNull(voiceProgressOf(voice))
    }
}
