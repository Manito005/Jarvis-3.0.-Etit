package com.jarvis.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.abs

// Etit em segundo plano: ouve a palavra "Etit" e mostra o botão flutuante (liga/desliga).
class ListenService : Service() {
    companion object {
        @Volatile
        var instance: ListenService? = null

        // a tela principal se registra aqui para mostrar o que acontece em segundo plano
        @Volatile
        var hook: Core.Ui? = null

        fun start(c: Context) {
            try {
                val i = Intent(c, ListenService::class.java)
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            } catch (e: Exception) {
            }
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, ListenService::class.java))
        }

        fun refresh() {
            instance?.updateBubble()
        }

        // liga/desliga a Etit (usado pelo widget e pelo painel rápido)
        fun toggle(c: Context) {
            try {
                val i = Intent(c, ListenService::class.java).setAction("TOGGLE")
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            } catch (e: Exception) {
            }
        }
    }

    private lateinit var core: Core
    private lateinit var prefs: Prefs
    private lateinit var listener: Listener
    private val h = Handler(Looper.getMainLooper())
    private var on = true
    private var paused = false
    private var busy = false
    private var mode = 1
    private var wm: WindowManager? = null
    private var bubble: BubbleView? = null
    private var justStarted = true

    val isOn: Boolean
        get() = on

    private val svcUi = object : Core.Ui {
        override fun log(role: String, text: String) {
            hook?.log(role, text)
        }

        override fun state(s: Int) {
            setMode(if (s == 1) 2 else if (s == 2 || s == 3) 3 else (if (on) 1 else 0))
            hook?.state(s)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        on = prefs.micOn
        mode = if (on) 1 else 0
        core = Core(this, svcUi)
        listener = Listener(this) { prefs.lang }
        if (!startFg()) {
            stopSelf()
            return
        }
        updateBubble()
        if (on) loop(800)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null && intent.action == "TOGGLE") {
            // se o serviço acabou de nascer por um toque no widget/painel, a intenção é ligar
            if (justStarted) setOn(true, false) else setOn(!on, false)
        }
        justStarted = false
        return START_STICKY
    }

    override fun onDestroy() {
        instance = null
        h.removeCallbacksAndMessages(null)
        removeBubble()
        if (::listener.isInitialized) listener.stop()
        if (::core.isInitialized) core.release()
        super.onDestroy()
    }

    // ---------- notificação ----------

    private fun notif(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("etit", "Etit", NotificationManager.IMPORTANCE_LOW))
        }
        val fl = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), fl)
        val tog = PendingIntent.getService(this, 1, Intent(this, ListenService::class.java).setAction("TOGGLE"), fl)
        val nb = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "etit") else Notification.Builder(this)
        nb.setContentTitle(if (on) "Etit ligada" else "Etit desligada")
            .setContentText(if (on) "Diga \"Etit\" e o comando" else "Não estou ouvindo nada")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_media_pause, if (on) "Desligar" else "Ligar", tog)
        return nb.build()
    }

    private fun startFg(): Boolean {
        return try {
            val n = notif()
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(1, n)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun refreshNotif() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(1, notif())
        } catch (e: Exception) {
        }
    }

    // ---------- liga/desliga ----------

    fun setOn(v: Boolean, capture: Boolean) {
        on = v
        prefs.micOn = v
        h.removeCallbacksAndMessages(null)
        if (!v) {
            listener.stop()
            core.cancelRecording()
            core.speaker.stop()
            busy = false
            setMode(0)
        } else {
            setMode(1)
            if (capture) captureCommand() else loop(300)
        }
        refreshNotif()
        EtitWidget.refresh(this)
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                android.service.quicksettings.TileService.requestListeningState(this, android.content.ComponentName(this, EtitTile::class.java))
            }
        } catch (e: Exception) {
        }
    }

    fun pause() {
        if (paused) return
        paused = true
        h.removeCallbacksAndMessages(null)
        listener.stop()
    }

    fun resume() {
        if (!paused) return
        paused = false
        if (on && !busy) loop(800)
    }

    // ---------- escuta da palavra de chamada ----------

    private fun loop(d: Long) {
        h.removeCallbacksAndMessages(null)
        h.postDelayed({ listenOnce() }, d)
    }

    private fun listenOnce() {
        if (!on) return
        if (paused || busy) {
            loop(1500)
            return
        }
        listener.start({ }, { txt -> onHeard(txt) }, { code ->
            if (code == 9) {
                setOn(false, false)
            } else {
                loop(if (code == 7 || code == 6) 200L else 1500L)
            }
        })
    }

    private fun emergency() {
        busy = true
        listener.stop()
        h.removeCallbacksAndMessages(null)
        core.ui = svcUi
        core.say(Emergency.trigger(this)) { afterTurn() }
    }

    // chegou uma mensagem: lê em voz alta e oferece responder
    fun onIncoming(m: Inbox.Msg) {
        if (!prefs.readMsgs || !on || busy || paused) return
        busy = true
        listener.stop()
        h.removeCallbacksAndMessages(null)
        core.ui = svcUi
        val body = m.text.take(220)
        if (m.action == null) {
            core.say("Mensagem de " + m.sender + ": " + body) { afterTurn() }
            return
        }
        core.askConfirm("Mensagem de " + m.sender + ": " + body + ". Quer responder?",
            { d ->
                core.askText("Pode falar a sua resposta.",
                    { text, d2 ->
                        core.askConfirm("Vou responder: " + text + ". Confirma?",
                            { d3 ->
                                val ok = Inbox.reply(this, m, text)
                                core.say(if (ok) "Resposta enviada." else "Não consegui enviar a resposta.", d3)
                            },
                            { d3 -> core.say("Cancelado.", d3) },
                            d2)
                    },
                    d)
            },
            { d -> core.say("Ok, não vou responder.", d) },
            { afterTurn() })
    }

    private fun onHeard(txt: String) {
        val sp = Wake.norm(prefs.sosPhrase)
        if (prefs.sosContact.isNotBlank() && sp.isNotEmpty() && Wake.norm(txt).contains(sp)) {
            emergency()
            return
        }
        val rest = Wake.find(txt, prefs.wakeExtra)
        if (rest == null) {
            loop(150)
            return
        }
        if (rest.length >= 3) runText(rest) else captureCommand()
    }

    private fun runText(t: String) {
        busy = true
        core.ui = svcUi
        core.handle(t) { afterTurn() }
    }

    private fun captureCommand() {
        busy = true
        listener.stop()
        cue()
        core.ui = svcUi
        setMode(2)
        h.postDelayed({
            if (!on) {
                busy = false
            } else {
                core.capture(null) { afterTurn() }
            }
        }, 450)
    }

    private fun afterTurn() {
        busy = false
        setMode(if (on) 1 else 0)
        if (!on) return
        if (core.needsAnswer) captureCommand() else loop(400)
    }

    private fun cue() {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70).startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        } catch (e: Exception) {
        }
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                v.vibrate(60L)
            }
        } catch (e: Exception) {
        }
    }

    // ---------- botão flutuante ----------

    private fun canOverlay(): Boolean = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)

    private fun setMode(m: Int) {
        mode = m
        bubble?.mode = m
    }

    fun updateBubble() {
        val want = prefs.service && AppState.started == 0 && canOverlay()
        if (want && bubble == null) addBubble()
        if (!want && bubble != null) removeBubble()
    }

    private fun onBubbleTap() {
        if (on) setOn(false, false) else setOn(true, true)
    }

    private fun addBubble() {
        try {
            val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val dm = resources.displayMetrics
            val size = (58 * dm.density).toInt()
            val type = if (Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val l = WindowManager.LayoutParams(size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT)
            l.gravity = Gravity.TOP or Gravity.START
            l.x = if (prefs.bubbleX >= 0) prefs.bubbleX else dm.widthPixels - size - 16
            l.y = if (prefs.bubbleY >= 0) prefs.bubbleY else dm.heightPixels / 3
            val b = BubbleView(this)
            b.mode = mode
            val slop = ViewConfiguration.get(this).scaledTouchSlop
            var sx = 0f
            var sy = 0f
            var px = 0
            var py = 0
            var moved = false
            b.setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = e.rawX
                        sy = e.rawY
                        px = l.x
                        py = l.y
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - sx
                        val dy = e.rawY - sy
                        if (abs(dx) > slop || abs(dy) > slop) moved = true
                        if (moved) {
                            l.x = px + dx.toInt()
                            l.y = py + dy.toInt()
                            try {
                                w.updateViewLayout(b, l)
                            } catch (ex: Exception) {
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) {
                            prefs.bubbleX = l.x
                            prefs.bubbleY = l.y
                        } else {
                            onBubbleTap()
                        }
                        true
                    }
                    else -> false
                }
            }
            w.addView(b, l)
            wm = w
            bubble = b
        } catch (e: Exception) {
            bubble = null
        }
    }

    private fun removeBubble() {
        try {
            val b = bubble
            if (b != null) wm?.removeView(b)
        } catch (e: Exception) {
        }
        bubble = null
    }
}
