package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var speaker: Speaker
    private lateinit var box: LinearLayout
    private lateinit var voiceHolder: LinearLayout
    private var accent = Color.CYAN
    private val langs = listOf("pt-BR", "pt-PT", "en-US", "en-GB", "es-ES", "fr-FR", "it-IT", "de-DE")

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onStart() {
        super.onStart()
        AppState.started++
        ListenService.refresh()
    }

    override fun onStop() {
        AppState.started = maxOf(0, AppState.started - 1)
        ListenService.refresh()
        super.onStop()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this)
        val th = Themes.resolve(prefs.theme, prefs.style)
        accent = th.c1
        val sv = ScrollView(this)
        sv.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(th.bg1, th.bg2))
        box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(18), dp(40), dp(18), dp(40))
        sv.addView(box)
        setContentView(sv)
        window.statusBarColor = th.bg1

        voiceHolder = LinearLayout(this)
        voiceHolder.orientation = LinearLayout.VERTICAL
        speaker = Speaker(this) { fillVoices() }

        head("Configurações da Etit")

        head("1. Inteligência (IA)")
        label("Provedor")
        box.addView(spin(listOf("Groq", "Gemini"), if (prefs.provider == "gemini") 1 else 0) {
            val p = if (it == 1) "gemini" else "groq"
            if (p != prefs.provider) {
                prefs.provider = p
                prefs.model = ""
                prefs.sttModel = ""
                recreate()
            }
        })
        label("Chave de API (cole aqui)")
        edit("cole sua chave", prefs.apiKey, true) { prefs.apiKey = it }
        label(if (prefs.provider == "gemini") "Chave grátis: aistudio.google.com/apikey" else "Chave grátis: console.groq.com/keys")
        label("Modelo (vazio = padrão: " + prefs.modelOrDefault() + ")")
        edit("modelo opcional", prefs.model, false) { prefs.model = it }
        button("Escolher na lista de modelos da minha chave") { pickModel() }
        button("Testar conexão com a IA") { testAi() }
        label("Como devo te chamar? (opcional)")
        edit("ex.: senhor", prefs.userName, false) { prefs.userName = it }

        head("2. Entender a minha fala")
        label("Reconhecimento de voz")
        box.addView(spin(listOf("Nuvem (Whisper/Gemini): melhor qualidade", "Google do aparelho"), prefs.stt.coerceIn(0, 1)) {
            prefs.stt = it
        })
        label("Paciência ao ouvir (espera antes de cortar a frase)")
        box.addView(spin(listOf("Normal (1,8 s)", "Paciente (3 s)", "Muito paciente (4,5 s)"), prefs.patience.coerceIn(0, 2)) {
            prefs.patience = it
        })
        sw("Pedir confirmação antes de ligar ou enviar mensagem", prefs.confirm) { prefs.confirm = it }
        label("Outras formas de me chamar (separe por vírgula)")
        edit("ex.: eti, é tit", prefs.wakeExtra, false) { prefs.wakeExtra = it }
        button("Apagar apelidos, correções e rotinas que aprendi") {
            prefs.clearLearned()
            toast("Apagado")
        }

        head("3. Voz da Etit")
        label("Idioma da voz e do reconhecimento")
        box.addView(spin(langs, langs.indexOf(prefs.lang).coerceAtLeast(0)) {
            prefs.lang = langs[it]
            prefs.voice = ""
            speaker.apply()
            fillVoices()
        })
        label("Voz")
        box.addView(voiceHolder)
        seek("Velocidade", prefs.rate) { prefs.rate = it }
        seek("Tom", prefs.pitch) { prefs.pitch = it }
        button("Testar voz") {
            speaker.speak("Olá, eu sou a Etit. Esta é a minha voz.")
        }

        head("4. Interface")
        label("Tema de cores")
        box.addView(spin(Themes.list.map { it.name }, prefs.theme.coerceIn(0, Themes.list.size - 1)) {
            if (it != prefs.theme) {
                prefs.theme = it
                recreate()
            }
        })
        label("Estilo da Etit")
        box.addView(spin(Themes.styles, prefs.style.coerceIn(0, Themes.styles.size - 1)) {
            if (it != prefs.style) {
                prefs.style = it
                recreate()
            }
        })

        head("5. Mensagens e emergência")
        label("Código do país para números sem código (258 = Moçambique)")
        edit("258", prefs.countryCode, false) { prefs.countryCode = it }
        sw("Ler mensagens do WhatsApp em voz alta e responder por voz", prefs.readMsgs) { prefs.readMsgs = it }
        button("Permitir acesso às notificações (para ler mensagens)") {
            open(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }
        label("Contato de emergência (nome da agenda ou número)")
        edit("ex.: Mamã ou 84xxxxxxx", prefs.sosContact, false) { prefs.sosContact = it }
        label("Frase de emergência (a Etit pede ajuda quando ouvir)")
        edit("socorro etit", prefs.sosPhrase, false) { prefs.sosPhrase = it }
        button("Permitir SMS, localização e ligação") { requestSos() }
        button("Testar emergência agora (envia SMS e liga de verdade)") { confirmSosTest() }

        head("6. Poderes da Etit")
        sw("Etit em segundo plano (botão flutuante)", prefs.service) { on ->
            prefs.service = on
            if (on) {
                if (hasMic()) {
                    ListenService.start(this)
                } else {
                    requestMic()
                    toast("Permita o microfone e ative de novo")
                }
            } else {
                ListenService.stop(this)
            }
        }
        label("Para o botão flutuante aparecer sobre outros apps:")
        button("Permitir exibir sobre outros apps") {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        label("Para mexer em outros apps (enviar mensagem, tocar, digitar, fechar apps, ler a tela):")
        button("Ativar acessibilidade da Etit") { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        label("Para não ser fechada pelo Android:")
        button("Desativar otimização de bateria") {
            open(Intent("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"))
        }
        button("Abrir informações do app (permissões)") {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun requestSos() {
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(arrayOf(
                Manifest.permission.SEND_SMS,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS
            ), 6)
        }
    }

    private fun confirmSosTest() {
        if (prefs.sosContact.isBlank()) {
            toast("Preencha o contato de emergência primeiro")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Testar emergência")
            .setMessage("Isto vai mandar um SMS de verdade e ligar para " + prefs.sosContact + ". Continuar?")
            .setPositiveButton("Sim") { _, _ -> toast(Emergency.trigger(this)) }
            .setNegativeButton("Não", null)
            .show()
    }

    override fun onDestroy() {
        speaker.shutdown()
        super.onDestroy()
    }

    private fun hasMic(): Boolean =
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestMic() {
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 5)
    }

    private fun fillVoices() {
        val lang = Locale.forLanguageTag(prefs.lang).language
        val vs = speaker.voices().sortedWith(compareBy({ it.locale.language != lang }, { it.name }))
        voiceHolder.removeAllViews()
        if (vs.isEmpty()) {
            val t = TextView(this)
            t.text = "Nenhuma voz encontrada. Instale um motor de texto-para-voz (ex.: Google) nas configurações do Android."
            t.setTextColor(Color.WHITE)
            voiceHolder.addView(t)
            return
        }
        val labels = vs.map { it.name + " — " + it.locale.displayName + (if (it.isNetworkConnectionRequired) " ☁" else "") }
        val idx = vs.indexOfFirst { it.name == prefs.voice }.coerceAtLeast(0)
        voiceHolder.addView(spin(labels, idx) {
            prefs.voice = vs[it].name
            speaker.apply()
        })
    }

    private fun pickModel() {
        if (prefs.apiKey.isBlank()) {
            toast("Cole a chave de API primeiro")
            return
        }
        toast("Buscando modelos…")
        Thread {
            try {
                val ms = Brain(prefs).listModels()
                runOnUiThread {
                    if (ms.isEmpty()) {
                        toast("Nenhum modelo encontrado para essa chave")
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("Escolha o modelo")
                            .setItems(ms.toTypedArray()) { _, i ->
                                prefs.model = ms[i]
                                recreate()
                            }
                            .show()
                    }
                }
            } catch (e: Exception) {
                val m = e.message ?: "falha"
                runOnUiThread { toast("Erro: $m") }
            }
        }.start()
    }

    private fun testAi() {
        if (prefs.apiKey.isBlank()) {
            toast("Cole a chave de API primeiro")
            return
        }
        toast("Testando…")
        Thread {
            try {
                val r = Brain(prefs).ping()
                runOnUiThread { toast("Funcionou! A Etit disse: $r") }
            } catch (e: Exception) {
                val m = e.message ?: "falha"
                runOnUiThread { toast("Falhou: $m") }
            }
        }.start()
    }

    // ---------- componentes ----------

    private fun head(t: String) {
        val v = TextView(this)
        v.text = t
        v.textSize = 18f
        v.setTextColor(accent)
        v.setPadding(0, dp(22), 0, dp(6))
        box.addView(v)
    }

    private fun label(t: String) {
        val v = TextView(this)
        v.text = t
        v.setTextColor(Color.WHITE)
        v.setPadding(0, dp(8), 0, dp(2))
        box.addView(v)
    }

    private fun edit(hint: String, value: String, secret: Boolean, onChange: (String) -> Unit) {
        val e = EditText(this)
        e.hint = hint
        e.setText(value)
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(Color.GRAY)
        e.setSingleLine(true)
        if (secret) e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                onChange(s.toString())
            }
        })
        box.addView(e)
    }

    private fun spin(items: List<String>, sel: Int, onSel: (Int) -> Unit): Spinner {
        val s = Spinner(this)
        s.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        s.setSelection(sel, false)
        s.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                onSel(pos)
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        return s
    }

    private fun sw(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val s = Switch(this)
        s.text = text
        s.setTextColor(Color.WHITE)
        s.isChecked = checked
        s.setPadding(0, dp(8), 0, dp(8))
        s.setOnCheckedChangeListener { _, on -> onChange(on) }
        box.addView(s)
    }

    private fun seek(name: String, value: Float, onChange: (Float) -> Unit) {
        label(name)
        val s = SeekBar(this)
        s.max = 150
        s.progress = ((value - 0.5f) * 100).toInt().coerceIn(0, 150)
        s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) onChange(0.5f + p / 100f)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        box.addView(s)
    }

    private fun button(t: String, click: () -> Unit) {
        val b = Button(this)
        b.text = t
        b.isAllCaps = false
        b.setOnClickListener { click() }
        box.addView(b)
    }

    private fun open(i: Intent) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            toast("Não consegui abrir essa tela neste aparelho")
        }
    }

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    }
}
