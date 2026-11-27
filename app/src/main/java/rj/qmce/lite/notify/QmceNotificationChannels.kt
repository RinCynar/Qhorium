package rj.qmce.lite.notify

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import rj.qmce.lite.R

object QmceNotificationChannels {
    const val GROUP_MESSAGES = "qmce_group_messages"
    const val C2C = "qmce_msg_c2c"
    const val GROUP = "qmce_msg_group"
    const val CONTACT = "qmce_contact"
    const val KEEPALIVE = "qmce_keepalive"
    const val CALL = "qmce_call"
    const val OTA = "qmce_ota_progress"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_MESSAGES, context.getString(R.string.notification_group_messages)),
        )
        fun channel(id: String, name: String, importance: Int, group: String? = GROUP_MESSAGES) {
            val ch = NotificationChannel(id, name, importance)
            if (group != null) ch.group = group
            nm.createNotificationChannel(ch)
        }
        channel(C2C, context.getString(R.string.notification_channel_private), NotificationManager.IMPORTANCE_DEFAULT)
        channel(GROUP, context.getString(R.string.notification_channel_group), NotificationManager.IMPORTANCE_DEFAULT)
        channel(CONTACT, context.getString(R.string.notification_channel_contact), NotificationManager.IMPORTANCE_DEFAULT)
        channel(CALL, context.getString(R.string.notification_channel_call), NotificationManager.IMPORTANCE_HIGH)
        channel(KEEPALIVE, context.getString(R.string.notification_channel_keepalive), NotificationManager.IMPORTANCE_LOW, group = null)
        channel(OTA, context.getString(R.string.notification_channel_update), NotificationManager.IMPORTANCE_LOW, group = null)
    }
}
