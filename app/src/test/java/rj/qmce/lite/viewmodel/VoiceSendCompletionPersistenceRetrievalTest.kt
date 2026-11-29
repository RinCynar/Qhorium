package rj.qmce.lite.viewmodel

import android.app.Application
import com.tencent.qqnt.kernel.api.IMsgService
import com.tencent.qqnt.kernel.nativeinterface.FileTransNotifyInfo
import com.tencent.qqnt.kernel.nativeinterface.IGetAioFirstViewLatestMsgCallback
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernel.nativeinterface.PicElement
import com.tencent.qqnt.kernel.nativeinterface.PttElement
import com.tencent.qqnt.kernel.nativeinterface.TextElement
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import rj.qmce.lite.ui.screens.MessageStatusIndicator
import rj.qmce.lite.ui.screens.messageStatusIndicator
import java.lang.reflect.Field
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicLong

/**
 * Test-only simulated Android runtime. The JVM unit-test stub [Application] resolves
 * every resource lookup to a null string, which makes the production
 * [ChatDetailViewModel.uiString] path (used by [ChatDetailViewModel.toUiMsg]) throw a
 * non-null contract violation. This subclass resolves each resource id to a stable
 * non-null string, so the production reopen/merge routes can run on the JVM without a
 * device. It is a test fixture only and does not touch production behavior.
 */
private class PersistenceResourceStubApplication : Application() {
    override fun getString(resId: Int): String = "res:$resId"
    override fun getString(resId: Int, vararg formatArgs: Any): String = "res:$resId"
}

/**
 * Drives the actual [ChatDetailViewModel.loadMessagesFromService] reopen/reload path:
 * persisted records are retrieved through the real [IMsgService.getAioFirstViewLatestMsgs]
 * retrieval entry point that [rj.qmce.lite.data.chat.ChatRepository.loadLatest] calls, then
 * merged through the production [ChatDetailViewModel.mergeMessages] route. This verifies
 * that a completed self-sent voice keeps its completion across a real persistence
 * retrieval and reopen, instead of falling back to a stale transferring label, and that
 * text and media presentation are unchanged.
 *
 * The private members and methods the route reads and runs are reached through reflection,
 * so no production source is changed beyond the fix under test.
 */
class VoiceSendCompletionPersistenceRetrievalTest {

    private lateinit var viewModel: ChatDetailViewModel

    private fun field(target: Any, name: String): Field =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }

    private fun method(name: String, vararg paramTypes: Class<*>): Method =
        ChatDetailViewModel::class.java.getDeclaredMethod(name, *paramTypes).apply { isAccessible = true }

    @Before
    fun setUp() {
        viewModel = ChatDetailViewModel(PersistenceResourceStubApplication())
        field(viewModel, "selfUin").setLong(viewModel, 1000L)
        field(viewModel, "contact").set(viewModel, Contact(1, "peer", ""))
    }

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

    private fun textRecord(msgId: Long): MsgRecord = MsgRecord().apply {
        this.msgId = msgId
        chatType = 1
        peerUid = "peer"
        senderUid = "self"
        senderUin = 1000L
        sendStatus = 2
        elements = arrayListOf(
            MsgElement().apply {
                elementType = 1
                elementId = msgId * 10
                textElement = TextElement().apply { content = "done" }
            },
        )
    }

    private fun imageRecord(msgId: Long): MsgRecord = MsgRecord().apply {
        this.msgId = msgId
        chatType = 1
        peerUid = "peer"
        senderUid = "self"
        senderUin = 1000L
        sendStatus = 2
        elements = arrayListOf(
            MsgElement().apply {
                elementType = 2
                elementId = msgId * 10
                picElement = PicElement()
            },
        )
    }

    /**
     * A fake [IMsgService] implemented as a dynamic proxy. It serves the persisted records
     * through the real [IMsgService.getAioFirstViewLatestMsgs] retrieval entry point that
     * [rj.qmce.lite.data.chat.ChatRepository.loadLatest] calls, so the test exercises the
     * actual persistence retrieval path rather than handing records straight to
     * [ChatDetailViewModel.mergeMessages]. Every other method returns a default value and
     * never reaches native code.
     */
    private fun fakeMsgService(persistedRecords: ArrayList<MsgRecord>): IMsgService {
        val handler = InvocationHandler { _, method, args ->
            if (method.name == "getAioFirstViewLatestMsgs") {
                val callback = args.firstOrNull { it is IGetAioFirstViewLatestMsgCallback }
                    as IGetAioFirstViewLatestMsgCallback
                callback.onResult(0, null, persistedRecords, false)
                null
            } else {
                defaultReturnValue(method.returnType)
            }
        }
        return Proxy.newProxyInstance(
            IMsgService::class.java.classLoader,
            arrayOf(IMsgService::class.java),
            handler,
        ) as IMsgService
    }

    private fun defaultReturnValue(returnType: Class<*>): Any? = when {
        returnType == java.lang.Void.TYPE -> null
        returnType == java.lang.Boolean.TYPE -> false
        returnType == java.lang.Integer.TYPE -> 0
        returnType == java.lang.Long.TYPE -> 0L
        returnType == java.lang.Double.TYPE -> 0.0
        returnType == java.lang.Float.TYPE -> 0f
        returnType == java.lang.Byte.TYPE -> 0.toByte()
        returnType == java.lang.Short.TYPE -> 0.toShort()
        returnType == java.lang.Character.TYPE -> '\u0000'
        else -> null
    }

    /**
     * Wires a fake [IMsgService] into the ViewModel's [rj.qmce.lite.data.chat.ChatRepository]
     * and runs the production [ChatDetailViewModel.loadMessagesFromService] reopen path, the
     * route a reload or reopen takes: it clears the list, retrieves persisted records through
     * [rj.qmce.lite.data.chat.ChatRepository.loadLatest], and merges them.
     */
    private fun reopenWithPersistedRecords(persistedRecords: ArrayList<MsgRecord>) {
        val chatRepository = field(viewModel, "chatRepository").get(viewModel)
        field(chatRepository, "service").set(chatRepository, fakeMsgService(persistedRecords))
        val session = 1L
        (field(viewModel, "chatSession").get(viewModel) as AtomicLong).set(session)
        method("loadMessagesFromService", java.lang.Long.TYPE)
            .invoke(viewModel, session)
    }

    @Suppress("UNCHECKED_CAST")
    private fun msgList(): List<MsgRecord> =
        (field(viewModel, "msgList").get(viewModel) as ArrayList<MsgRecord>).toList()

    private fun voiceProgressOf(record: MsgRecord): Int? =
        record.elements?.firstOrNull()?.pttElement?.progress

    private fun uiMessage(record: MsgRecord): ChatDetailViewModel.UiMsg =
        method("toUiMsg", MsgRecord::class.java, Long::class.javaObjectType)
            .invoke(viewModel, record, 0L) as ChatDetailViewModel.UiMsg

    private fun applyRichMediaNotify(notify: FileTransNotifyInfo): Boolean =
        method("applyRichMediaNotify", FileTransNotifyInfo::class.java)
            .invoke(viewModel, notify) as Boolean

    // --- Actual persistence retrieval / reopen ---

    @Test
    fun completedVoiceCompletionSurvivesActualPersistenceRetrievalAndReopen() {
        // A self-sent voice is persisted with send status SENT (2) but a stale transfer
        // progress of 0. The reopen path must retrieve it through the real
        // getAioFirstViewLatestMsgs retrieval and re-derive completion on merge, so the
        // stale progress is cleared instead of showing a transferring 0% label after reopen.
        val persisted = voiceRecord(msgId = 1L, elementId = 11L, md5 = "voice-md5-reopen", progress = 0)
        reopenWithPersistedRecords(arrayListOf(persisted))

        val retrieved = msgList().single()
        assertNull(voiceProgressOf(retrieved))
        // The completion lookup now holds the md5, so a late notify on this voice stays complete.
        val lateNotify = FileTransNotifyInfo().apply {
            msgId = 1L
            msgElementId = 11L
            fileProgress = 0L
            totalSize = 100L
        }
        applyRichMediaNotify(lateNotify)
        assertNull(voiceProgressOf(retrieved))
    }

    @Test
    fun uncompletedSelfSentVoiceKeepsProgressAcrossRetrieval() {
        // A self-sent voice still sending (status 1) must keep its progress after retrieval;
        // the completion normalization only applies to a completed send.
        val persisted = voiceRecord(msgId = 2L, elementId = 21L, md5 = "voice-md5-sending", progress = 40)
        persisted.sendStatus = 1
        reopenWithPersistedRecords(arrayListOf(persisted))

        assertEquals(40, voiceProgressOf(msgList().single()))
    }

    // --- Later progress notification after completion ---

    @Test
    fun lateProgressNotifyAfterRetrievalCompletionCannotRestoreStaleProgress() {
        val persisted = voiceRecord(msgId = 3L, elementId = 31L, md5 = "voice-md5-late", progress = 0)
        reopenWithPersistedRecords(arrayListOf(persisted))
        assertNull(voiceProgressOf(msgList().single()))

        // A late notify carrying a stale progress value must not resurrect the transferring label.
        val staleNotify = FileTransNotifyInfo().apply {
            msgId = 3L
            msgElementId = 31L
            fileProgress = 80L
            totalSize = 100L
        }
        applyRichMediaNotify(staleNotify)

        assertNull(voiceProgressOf(msgList().single()))
    }

    // --- Regressions: text completion and media presentation unchanged ---

    @Test
    fun selfSentCompletedTextKeepsSentBadgeAfterRetrieval() {
        val persisted = textRecord(msgId = 4L)
        reopenWithPersistedRecords(arrayListOf(persisted))

        val message = uiMessage(msgList().single())
        assertEquals(2, message.status)
        assertTrue(message.text.contains("done"))
        assertEquals(MessageStatusIndicator.SENT, messageStatusIndicator(message))
    }

    @Test
    fun selfSentCompletedImageKeepsNoBadgeAfterRetrieval() {
        val persisted = imageRecord(msgId = 5L)
        reopenWithPersistedRecords(arrayListOf(persisted))

        val message = uiMessage(msgList().single())
        assertEquals(2, message.status)
        assertTrue(message.contents.single() is ChatDetailViewModel.MessageContent.Image)
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(message))
    }

    @Test
    fun selfSentCompletedVoiceKeepsNoBadgeAndVoiceContentAfterRetrieval() {
        val persisted = voiceRecord(msgId = 6L, elementId = 61L, md5 = "voice-md5-media-only", progress = null)
        reopenWithPersistedRecords(arrayListOf(persisted))

        val message = uiMessage(msgList().single())
        assertEquals(2, message.status)
        assertTrue(message.contents.single() is ChatDetailViewModel.MessageContent.Voice)
        assertTrue(message.contents.none { it is ChatDetailViewModel.MessageContent.Text })
        assertEquals(MessageStatusIndicator.NONE, messageStatusIndicator(message))
    }
}
