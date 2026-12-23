package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity(), Core.Ui {
    companion object {
        private var tipShown = false
    }

    private lateinit var core: Core
    private lateinit var listener: Listener
    private lateinit var root: LinearLayout
    private lateinit var titleV: TextView
    private lateinit var subV: TextView
    private lateinit var gear: TextView
    private lateinit var orb: OrbView
    private lateinit var statusV: TextView
    private lateinit var pill: TextView
    private lateinit var chat: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var send: Button
    private lateinit var mic: Button
    private val chips = ArrayList<TextView>()
    private var th: JTheme = Themes.list[0]
    private var recording = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun has(p: String): Boolean =
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        core = Core(this, this)
        listener = Listener(this) { core.prefs.lang }
        build()
        askPerms()
        if (core.prefs.apiKey.isBlank()) {
            bubble("jarvis", "Oi! Eu sou a Etit. Toque em ⚙ e cole sua chave de API (Groq ou Gemini) para eu começar.")
        } else {
            bubble("jarvis", "Oi! Toque no orbe e fale comigo. Pode tocar de novo para eu parar de ouvir e responder.")
        }
    }

    override fun onStart() {
        super.onStart()
        AppState.started++
        ListenService.hook = this
        ListenService.refresh()
    }

    override fun onStop() {
        AppState.started = maxOf(0, AppState.started - 1)
        if (ListenService.hook === this) ListenService.hook = null
        ListenService.refresh()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        ensureService()
        refreshPill()
        if (!tipShown && core.prefs.service && Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            tipShown = true
            Toast.makeText(this, "Para o botão flutuante aparecer, permita \"exibir sobre outros apps\" em ⚙", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        listener.stop()
        core.release()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        ensureService()
        pill.postDelayed({ refreshPill() }, 800)
    }

    private fun ensureService() {
        if (core.prefs.service && has(Manifest.permission.RECORD_AUDIO) && ListenService.instance == null) {
            ListenService.start(this)
        }
    }

    // ---------- construção da tela ----------

    private fun build() {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(34), dp(16), dp(12))

        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        titleV = TextView(this)
        titleV.text = "E.T.I.T"
        titleV.textSize = 22f
        titleV.typeface = Typeface.MONOSPACE
        titleV.letterSpacing = 0.25f
        titles.addView(titleV)
        subV = TextView(this)
        subV.textSize = 11f
        subV.setTextColor(Color.parseColor("#99FFFFFF"))
        titles.addView(subV)
        bar.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        gear = TextView(this)
        gear.text = "⚙"
        gear.textSize = 28f
        gear.setPadding(dp(12), 0, dp(4), 0)
        gear.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        bar.addView(gear)
        root.addView(bar)

        orb = OrbView(this)
        orb.setOnClickListener { onOrb() }
        root.addView(orb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.3f))

        statusV = TextView(this)
        statusV.gravity = Gravity.CENTER
        statusV.textSize = 15f
        root.addView(statusV, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        pill = TextView(this)
        pill.gravity = Gravity.CENTER
        pill.textSize = 13f
        pill.typeface = Typeface.DEFAULT_BOLD
        pill.setPadding(dp(14), dp(8), dp(14), dp(8))
        pill.setOnClickListener { togglePill() }
        val plp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        plp.gravity = Gravity.CENTER_HORIZONTAL
        plp.topMargin = dp(8)
        root.addView(pill, plp)

        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this)
        row.setPadding(0, dp(8), 0, dp(4))
        addChip(row, "🔦 Lanterna", "{\"type\":\"flashlight\",\"toggle\":true}")
        addChip(row, "🔊 Volume +", "{\"type\":\"volume\",\"mode\":\"up\"}")
        addChip(row, "🔉 Volume −", "{\"type\":\"volume\",\"mode\":\"down\"}")
        addChip(row, "🔇 Mudo", "{\"type\":\"volume\",\"mode\":\"mute\"}")
        addChip(row, "📷 Câmera", "{\"type\":\"camera\"}")
        addChip(row, "🖼 Fotos", "{\"type\":\"open_media\",\"kind\":\"fotos\"}")
        addChip(row, "🎬 Vídeos", "{\"type\":\"open_media\",\"kind\":\"videos\"}")
        addChip(row, "📶 Wi-Fi", "{\"type\":\"settings\",\"page\":\"wifi\"}")
        addChip(row, "🏠 Início", "{\"type\":\"system\",\"do\":\"home\"}")
        addChip(row, "↩ Voltar", "{\"type\":\"system\",\"do\":\"back\"}")
        addChip(row, "🔒 Bloquear", "{\"type\":\"system\",\"do\":\"lock\"}")
        addChip(row, "📖 Ler tela", "{\"type\":\"ui_read\"}")
        addChip(row, "💬 Mensagens", "{\"type\":\"read_messages\"}")
        val sos = makeChip(row, "🆘 SOS (segure)")
        sos.setOnClickListener {
            Toast.makeText(this, "Segure o botão SOS para pedir ajuda", Toast.LENGTH_SHORT).show()
        }
        sos.setOnLongClickListener {
            core.say(Emergency.trigger(this))
            true
        }
        hs.addView(row)
        root.addView(hs)

        chat = LinearLayout(this)
        chat.orientation = LinearLayout.VERTICAL
        scroll = ScrollView(this)
        scroll.addView(chat)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(170)))

        val inRow = LinearLayout(this)
        inRow.gravity = Gravity.CENTER_VERTICAL
        input = EditText(this)
        input.hint = "Digite um comando…"
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.GRAY)
        input.setSingleLine(true)
        input.imeOptions = EditorInfo.IME_ACTION_SEND
        input.setOnEditorActionListener { _, _, _ ->
            sendText()
            true
        }
        inRow.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        send = Button(this)
        send.text = "➤"
        send.isAllCaps = false
        send.setOnClickListener { sendText() }
        inRow.addView(send, LinearLayout.LayoutParams(dp(52), dp(52)))
        mic = Button(this)
        mic.text = "🎤"
        mic.isAllCaps = false
        mic.setOnClickListener { onOrb() }
        val mp = LinearLayout.LayoutParams(dp(60), dp(60))
        mp.leftMargin = dp(8)
        inRow.addView(mic, mp)
        root.addView(inRow)

        setContentView(root)
        state(0)
    }

    private fun makeChip(row: LinearLayout, label: String): TextView {
        val c = TextView(this)
        c.text = label
        c.textSize = 13f
        c.setTextColor(Color.WHITE)
        c.setPadding(dp(12), dp(7), dp(12), dp(7))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.rightMargin = dp(8)
        row.addView(c, lp)
        chips.add(c)
        return c
    }

    private fun addChip(row: LinearLayout, label: String, json: String) {
        val c = makeChip(row, label)
        c.setOnClickListener { core.quick(json) }
    }

    private fun alpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a shl 24)

    private fun applyTheme() {
        th = Themes.resolve(core.prefs.theme, core.prefs.style)
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(th.bg1, th.bg2))
        titleV.setTextColor(th.c1)
        gear.setTextColor(th.c1)
        statusV.setTextColor(th.c1)
        subV.text = (if (core.prefs.provider == "gemini") "Gemini" else "Groq") + " · " + core.prefs.modelOrDefault()
        orb.theme = th
        orb.style = core.prefs.style
        for (btn in listOf(send, mic)) {
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(th.c2)
            btn.background = g
            btn.setTextColor(Color.WHITE)
        }
        for (c in chips) {
            val g = GradientDrawable()
            g.cornerRadius = dp(18).toFloat()
            g.setColor(alpha(th.c2, 70))
            g.setStroke(dp(1), alpha(th.c1, 160))
            c.background = g
        }
        window.statusBarColor = th.bg1
        window.navigationBarColor = th.bg2
        core.speaker.apply()
    }

    private fun refreshPill() {
        val on = ListenService.instance?.isOn ?: false
        pill.text = if (on) "●  ETIT LIGADA  ·  toque para desligar" else "○  ETIT DESLIGADA  ·  toque para ligar"
        val col = Color.parseColor(if (on) "#00E676" else "#FF5252")
        val g = GradientDrawable()
        g.cornerRadius = dp(20).toFloat()
        g.setColor(alpha(col, 50))
        g.setStroke(dp(2), col)
        pill.background = g
        pill.setTextColor(col)
    }

    private fun togglePill() {
        if (!has(Manifest.permission.RECORD_AUDIO)) {
            askPerms()
            return
        }
        val s = ListenService.instance
        if (s == null) {
            core.prefs.service = true
            core.prefs.micOn = true
            ListenService.start(this)
            pill.postDelayed({ refreshPill() }, 800)
            return
        }
        s.setOn(!s.isOn, false)
        refreshPill()
    }

    private fun askPerms() {
        if (Build.VERSION.SDK_INT < 23) return
        val want = arrayListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= 33) want.add(Manifest.permission.POST_NOTIFICATIONS)
        val need = want.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
    }

    // ---------- conversa ----------

    private fun bubble(role: String, text: String) {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 15f
        tv.setPadding(dp(12), dp(8), dp(12), dp(8))
        tv.maxWidth = (resources.displayMetrics.widthPixels * 0.82f).toInt()
        val g = GradientDrawable()
        g.cornerRadius = dp(16).toFloat()
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(4)
        when (role) {
            "user" -> {
                g.setColor(alpha(th.c2, 150))
                tv.setTextColor(Color.WHITE)
                lp.gravity = Gravity.END
            }
            "jarvis" -> {
                g.setColor(Color.parseColor("#33FFFFFF"))
                tv.setTextColor(Color.WHITE)
                lp.gravity = Gravity.START
            }
            else -> {
                g.setColor(Color.TRANSPARENT)
                tv.setTextColor(Color.parseColor("#AAAAAA"))
                tv.textSize = 12f
                tv.typeface = Typeface.MONOSPACE
                lp.gravity = Gravity.START
            }
        }
        tv.background = g
        chat.addView(tv, lp)
        if (chat.childCount > 60) chat.removeViewAt(0)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun log(role: String, text: String) {
        bubble(role, text)
    }

    override fun state(s: Int) {
        orb.state = s
        statusV.text = when (s) {
            1 -> if (recording && core.prefs.stt == 0) "Ouvindo… toque para enviar" else "Ouvindo…"
            2 -> "Entendendo…"
            3 -> "Falando…"
            else -> "Toque no orbe para falar"
        }
    }

    private fun sendText() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        core.speaker.stop()
        core.handle(t) { afterTurn() }
    }

    private fun onOrb() {
        if (recording) {
            if (core.prefs.stt == 0) {
                core.finishRecording()
            } else {
                listener.stop()
                recording = false
                state(0)
                afterTurn()
            }
            return
        }
        startCapture()
    }

    private fun startCapture() {
        if (!has(Manifest.permission.RECORD_AUDIO)) {
            askPerms()
            return
        }
        core.speaker.stop()
        ListenService.instance?.pause()
        orb.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        recording = true
        if (core.prefs.stt == 0) {
            core.capture({ lvl -> orb.level = lvl }) {
                recording = false
                orb.level = 0f
                afterTurn()
            }
        } else {
            googleCapture()
        }
    }

    // modo alternativo: reconhecimento de voz do Google no aparelho
    private fun googleCapture() {
        if (!listener.available()) {
            recording = false
            bubble("jarvis", "O reconhecimento de voz do aparelho não está disponível. Use o modo Nuvem nas configurações.")
            afterTurn()
            return
        }
        state(1)
        listener.start(
            { statusV.text = it },
            { t ->
                recording = false
                if (t.isNotBlank()) {
                    core.handle(t) { afterTurn() }
                } else {
                    state(0)
                    afterTurn()
                }
            },
            { e ->
                recording = false
                state(0)
                if (e != 7 && e != 6) bubble("jarvis", "Não consegui ouvir (erro $e). Tente de novo.")
                afterTurn()
            }
        )
    }

    private fun afterTurn() {
        if (core.needsAnswer) {
            orb.postDelayed({ startCapture() }, 300)
        } else {
            ListenService.instance?.resume()
        }
    }
}
