package com.jarvis.assistant

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

// Guarda as últimas mensagens recebidas (WhatsApp etc.) e responde direto pela notificação.
object Inbox {
    class Msg(val sender: String, val text: String, val pkg: String, val action: Notification.Action?, val time: Long)

    private val list = ArrayList<Msg>()

    // false se for repetida (a mesma mensagem logo em seguida)
    fun add(m: Msg): Boolean {
        synchronized(list) {
            val last = list.lastOrNull()
            if (last != null && last.sender == m.sender && last.text == m.text && m.time - last.time < 4000L) return false
            list.add(m)
            while (list.size > 20) list.removeAt(0)
            return true
        }
    }

    // mais recentes primeiro
    fun recent(n: Int): List<Msg> {
        synchronized(list) {
            return list.takeLast(n).reversed()
        }
    }

    fun find(name: String): Msg? {
        val q = Wake.norm(name)
        synchronized(list) {
            val rev = list.reversed()
            if (q.isEmpty()) return rev.firstOrNull { it.action != null }
            return rev.firstOrNull { it.action != null && Wake.norm(it.sender).contains(q) }
        }
    }

    fun reply(ctx: Context, m: Msg, text: String): Boolean {
        val a = m.action ?: return false
        val ris = a.remoteInputs ?: return false
        if (ris.isEmpty()) return false
        return try {
            val intent = Intent()
            val b = Bundle()
            for (ri in ris) b.putCharSequence(ri.resultKey, text)
            RemoteInput.addResultsToIntent(ris, intent, b)
            a.actionIntent.send(ctx, 0, intent)
            true
        } catch (e: Exception) {
            false
        }
    }
}

class NotifService : NotificationListenerService() {
    companion object {
        private val PKGS = setOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.facebook.orca",
            "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!PKGS.contains(sbn.packageName)) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        if (title.isBlank() || text.isBlank()) return
        var reply: Notification.Action? = null
        val acts = n.actions
        if (acts != null) {
            for (a in acts) {
                val ris = a.remoteInputs
                if (ris != null && ris.isNotEmpty()) {
                    reply = a
                    break
                }
            }
        }
        val m = Inbox.Msg(title, text, sbn.packageName, reply, System.currentTimeMillis())
        if (!Inbox.add(m)) return
        Handler(Looper.getMainLooper()).post { ListenService.instance?.onIncoming(m) }
    }
}
