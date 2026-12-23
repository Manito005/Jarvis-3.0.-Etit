package com.jarvis.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject

// Continuação de uma pergunta de confirmação; recebe o "done" do turno que trouxe a resposta.
typealias Cont = ((() -> Unit)?) -> Unit

class Core(ctx: Context, var ui: Ui?) {
    interface Ui {
        fun log(role: String, text: String)
        fun state(s: Int)
    }

    companion object {
        private val YES = setOf("sim", "pode", "isso", "confirmo", "confirma", "claro", "ok", "vai", "manda", "certo", "positivo", "faz", "faca")
        private val NO = setOf("nao", "cancela", "cancelar", "para", "deixa", "negativo", "nunca")
        private val SENSITIVE = setOf("call", "whatsapp", "sms", "reply_message")
    }

    val prefs = Prefs(ctx)
    val speaker = Speaker(ctx)
    private val actions = Actions(ctx)
    private val brain = Brain(prefs)
    private val transcriber = Transcriber(prefs)
    private val agent = Agent(this, brain, actions)
    private val main = Handler(Looper.getMainLooper())
    private var recorder: Recorder? = null
    private var pendYes: Cont? = null
    private var pendNo: Cont? = null
    private var pendText: ((String, (() -> Unit)?) -> Unit)? = null
    private var pendAt = 0L
    private var readout = ""
    private var info = ""

    init {
        // avisos que chegam depois (ex.: "mensagem enviada") são falados com a verdade
        actions.notify = { msg ->
            ui?.log("action", msg)
            say(msg.substring(1).trim(), null)
        }
    }

    // true quando a Etit fez uma pergunta e espera uma resposta (sim/não ou um texto)
    val needsAnswer: Boolean
        get() = (pendYes != null || pendText != null) && SystemClock.uptimeMillis() - pendAt < 45000L

    fun say(text: String, done: (() -> Unit)? = null) {
        if (text.isBlank()) {
            ui?.state(0)
            done?.invoke()
            return
        }
        ui?.log("jarvis", text)
        ui?.state(3)
        speaker.speak(text) {
            ui?.state(0)
            done?.invoke()
        }
    }

    fun askConfirm(question: String, yes: Cont, no: Cont, done: (() -> Unit)?) {
        pendYes = yes
        pendNo = no
        pendText = null
        pendAt = SystemClock.uptimeMillis()
        say(question, done)
    }

    // pergunta e espera uma frase livre (ex.: o texto de uma resposta)
    fun askText(prompt: String, onText: (String, (() -> Unit)?) -> Unit, done: (() -> Unit)?) {
        pendText = onText
        pendYes = null
        pendNo = null
        pendAt = SystemClock.uptimeMillis()
        say(prompt, done)
    }

    // ação direta (botões rápidos), sem usar a IA
    fun quick(json: String) {
        val res = try {
            actions.run(JSONObject(json))
        } catch (e: Exception) {
            "✗ erro"
        }
        ui?.log("action", res)
        if (res.startsWith("📖") || res.startsWith("ℹ")) say(res.substring(1).trim(), null)
    }

    private fun applyFixes(t: String): String {
        var out = t
        for ((heard, meant) in prefs.fixMap()) {
            if (heard.isBlank()) continue
            out = out.replace(Regex("(?i)\\b" + Regex.escape(heard) + "\\b"), Regex.escapeReplacement(meant))
        }
        return out
    }

    fun handle(text0: String, done: (() -> Unit)? = null) {
        val text = applyFixes(text0)
        ui?.log("user", text)
        ui?.state(2)

        val pt = pendText
        if (pt != null) {
            val fresh = SystemClock.uptimeMillis() - pendAt < 45000L
            pendText = null
            if (fresh) {
                pt(text, done)
                return
            }
        }
        val py = pendYes
        val pn = pendNo
        if (py != null) {
            val fresh = SystemClock.uptimeMillis() - pendAt < 45000L
            pendYes = null
            pendNo = null
            if (fresh) {
                val w = Wake.norm(text).split(" ")
                if (w.size <= 4 && w.any { NO.contains(it) }) {
                    if (pn != null) pn(done) else say("Cancelado.", done)
                    return
                }
                if (w.size <= 4 && w.any { YES.contains(it) }) {
                    py(done)
                    return
                }
            }
        }

        // comandos simples e rotinas: sem internet e sem gastar a IA
        val loc = Local.parse(text, actions, prefs)
        if (loc != null) {
            execute(loc.actions, loc.say, done)
            return
        }

        if (prefs.apiKey.isBlank()) {
            say("Cole sua chave de API nas configurações.", done)
            return
        }
        Thread {
            try {
                val r = brain.ask(text, actions.appNames())
                main.post {
                    val sensitive = prefs.confirm && r.actions.any { SENSITIVE.contains(it.optString("type")) }
                    if (sensitive) {
                        val q = if (r.say.contains("?")) r.say else (if (r.say.isBlank()) "Posso fazer isso?" else r.say) + " Confirma?"
                        askConfirm(q,
                            { d -> execute(r.actions, "Feito.", d) },
                            { d -> say("Cancelado.", d) },
                            done)
                    } else {
                        execute(r.actions, r.say, done)
                    }
                }
            } catch (e: Exception) {
                val msg = ("Erro. " + (e.message ?: "falha de conexão")).take(160)
                main.post { say(msg, done) }
            }
        }.start()
    }

    // troca "routine_run" pelas ações salvas da rotina
    private fun expand(list: List<JSONObject>): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        for (a in list) {
            if (a.optString("type") == "routine_run") {
                val r = prefs.routine(Wake.norm(a.optString("name")))
                if (r.isEmpty()) {
                    out.add(a)
                } else {
                    for (x in r) {
                        if (x.optString("type") != "routine_run") out.add(x)
                    }
                }
            } else {
                out.add(a)
            }
        }
        return out
    }

    private fun execute(list: List<JSONObject>, sayText: String, done: (() -> Unit)?) {
        runActions(expand(list), 0, ArrayList(), sayText, done)
    }

    private fun runActions(list: List<JSONObject>, i: Int, fails: MutableList<String>, sayText: String, done: (() -> Unit)?) {
        if (i >= list.size) {
            finishList(fails, sayText, done)
            return
        }
        val a = list[i]
        if (a.optString("type") == "agent") {
            if (sayText.isNotBlank()) {
                ui?.log("jarvis", sayText)
                speaker.speak(sayText)
            }
            agent.run(a.optString("goal"), done) { msg, d ->
                ui?.log("action", msg)
                val spoken = if (msg.startsWith("✗")) {
                    "Não consegui. " + msg.removePrefix("✗").trim()
                } else {
                    msg.removePrefix("✓").trim().ifBlank { "Pronto." }
                }
                say(spoken, d)
            }
            return
        }
        val res = actions.run(a)
        ui?.log("action", res)
        if (res.startsWith("✗")) {
            fails.add(res.removePrefix("✗").trim())
        } else if (res.startsWith("📖")) {
            readout = res.removePrefix("📖").trim()
        } else if (res.startsWith("ℹ")) {
            info = res.removePrefix("ℹ").trim()
        } else if (res.startsWith("⏳")) {
            info = "Enviando."
        }
        if (i + 1 < list.size) {
            main.postDelayed({ runActions(list, i + 1, fails, sayText, done) }, 900)
        } else {
            finishList(fails, sayText, done)
        }
    }

    // fala a verdade do que aconteceu, e só usa a frase da IA quando nada contradiz
    private fun finishList(fails: List<String>, sayText: String, done: (() -> Unit)?) {
        val spoken = if (fails.isNotEmpty()) {
            "Não consegui. " + fails[0]
        } else if (readout.isNotBlank()) {
            readout
        } else if (info.isNotBlank()) {
            info
        } else {
            sayText
        }
        readout = ""
        info = ""
        say(spoken, done)
    }

    // Grava a voz (com paciência), transcreve na nuvem e trata o comando.
    // done é chamado quando tudo terminou (inclusive a fala da Etit).
    fun capture(onLevel: ((Float) -> Unit)?, done: () -> Unit) {
        if (prefs.apiKey.isBlank()) {
            say("Cole sua chave de API nas configurações.", done)
            return
        }
        ui?.state(1)
        val r = Recorder(prefs.silenceMs(), { lvl -> onLevel?.invoke(lvl) }) { wav ->
            recorder = null
            if (wav == null) {
                ui?.log("action", "(não ouvi nenhuma fala)")
                ui?.state(0)
                done()
            } else {
                ui?.state(2)
                Thread {
                    var text = ""
                    var err = ""
                    try {
                        text = transcriber.transcribe(wav)
                    } catch (e: Exception) {
                        err = e.message ?: "falha de conexão"
                    }
                    val t2 = text
                    val e2 = err
                    main.post {
                        if (e2.isNotEmpty()) {
                            say(("Não consegui entender o áudio. " + e2).take(160), done)
                        } else if (t2.isBlank()) {
                            ui?.log("action", "(não entendi, tente de novo)")
                            ui?.state(0)
                            done()
                        } else {
                            handle(t2, done)
                        }
                    }
                }.start()
            }
        }
        recorder = r
        r.start()
    }

    fun finishRecording() {
        recorder?.finish()
    }

    fun cancelRecording() {
        recorder?.cancel()
        recorder = null
    }

    fun release() {
        cancelRecording()
        speaker.shutdown()
    }
}
