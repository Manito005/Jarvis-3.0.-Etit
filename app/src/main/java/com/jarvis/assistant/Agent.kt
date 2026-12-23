package com.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

// Cumpre tarefas dentro de qualquer app: olha a tela, decide um passo, executa, repete.
class Agent(private val core: Core, private val brain: Brain, private val actions: Actions) {
    companion object {
        private val IRREV = setOf("enviar", "send", "pagar", "comprar", "excluir", "apagar", "deletar",
            "delete", "publicar", "postar", "transferir", "finalizar", "assinar", "ligar", "call")
    }

    private val main = Handler(Looper.getMainLooper())
    private var approved = false
    private var curDone: (() -> Unit)? = null

    fun run(goal: String, done: (() -> Unit)?, finish: (String, (() -> Unit)?) -> Unit) {
        if (JarvisAccess.instance == null) {
            finish("✗ Ative a acessibilidade da Etit nas configurações para eu mexer em outros apps", done)
            return
        }
        approved = false
        curDone = done
        step(goal, 0, ArrayList(), finish)
    }

    private fun irreversible(label: String): Boolean {
        val w = Wake.norm(label).split(" ")
        return w.any { IRREV.contains(it) }
    }

    private fun next(goal: String, n: Int, hist: MutableList<String>, finish: (String, (() -> Unit)?) -> Unit, delay: Long) {
        main.postDelayed({ step(goal, n, hist, finish) }, delay)
    }

    private fun step(goal: String, n: Int, hist: MutableList<String>, finish: (String, (() -> Unit)?) -> Unit) {
        val acc = JarvisAccess.instance
        if (acc == null) {
            finish("✗ A acessibilidade da Etit foi desligada", curDone)
            return
        }
        if (n >= 14) {
            finish("✗ Não consegui terminar a tarefa a tempo", curDone)
            return
        }
        if (hist.size >= 4 && hist.takeLast(3).toSet().size == 1) {
            finish("✗ Fiquei preso nessa tela. Tente de outro jeito", curDone)
            return
        }
        val screen = acc.describe()
        val copy = ArrayList<String>(hist)
        core.ui?.state(2)
        Thread {
            var raw = ""
            var err = ""
            try {
                raw = brain.agentStep(goal, screen, copy)
            } catch (e: Exception) {
                err = e.message ?: "falha de conexão"
            }
            val r2 = raw
            val e2 = err
            main.post { act(goal, n, hist, r2, e2, finish) }
        }.start()
    }

    private fun parseObj(raw: String): JSONObject? {
        val s = raw.indexOf('{')
        val e = raw.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return try {
            JSONObject(raw.substring(s, e + 1))
        } catch (x: Exception) {
            null
        }
    }

    // pergunta ao usuário; se disser sim, marca aprovado e continua no mesmo passo
    private fun ask(q: String, goal: String, n: Int, hist: MutableList<String>, finish: (String, (() -> Unit)?) -> Unit, advance: Int) {
        core.askConfirm(q,
            { d ->
                curDone = d
                approved = true
                hist.add("usuário confirmou")
                step(goal, n + advance, hist, finish)
            },
            { d ->
                curDone = d
                finish("Cancelado.", d)
            },
            curDone)
    }

    private fun act(goal: String, n: Int, hist: MutableList<String>, raw: String, err: String, finish: (String, (() -> Unit)?) -> Unit) {
        val acc = JarvisAccess.instance
        if (acc == null) {
            finish("✗ A acessibilidade da Etit foi desligada", curDone)
            return
        }
        if (err.isNotEmpty()) {
            finish(("✗ " + err).take(160), curDone)
            return
        }
        val o = parseObj(raw)
        if (o == null) {
            hist.add("resposta inválida")
            next(goal, n + 1, hist, finish, 600L)
            return
        }
        when (o.optString("step")) {
            "click" -> {
                val id = o.optInt("id", -1)
                val label = acc.labelOf(id)
                if (!approved && irreversible(label)) {
                    ask("Vou tocar em \"" + label + "\". Confirma?", goal, n, hist, finish, 0)
                    return
                }
                approved = false
                val ok = acc.clickId(id)
                hist.add("tocou em " + id + " (" + label + "): " + (if (ok) "ok" else "falhou"))
                next(goal, n + 1, hist, finish, 1600L)
            }
            "type" -> {
                val id = o.optInt("id", -1)
                val txt = o.optString("text")
                val ok = acc.typeId(id, txt)
                hist.add("digitou \"" + txt + "\" no campo " + id + ": " + (if (ok) "ok" else "falhou"))
                next(goal, n + 1, hist, finish, 1000L)
            }
            "scroll" -> {
                val ok = acc.scroll(o.optString("dir") != "up")
                hist.add("rolou a tela " + o.optString("dir") + ": " + (if (ok) "ok" else "nada para rolar"))
                next(goal, n + 1, hist, finish, 900L)
            }
            "back" -> {
                acc.global(AccessibilityService.GLOBAL_ACTION_BACK)
                hist.add("voltou")
                next(goal, n + 1, hist, finish, 900L)
            }
            "home" -> {
                acc.global(AccessibilityService.GLOBAL_ACTION_HOME)
                hist.add("foi para a tela inicial")
                next(goal, n + 1, hist, finish, 900L)
            }
            "open_app" -> {
                val r = actions.run(JSONObject().put("type", "open_app").put("name", o.optString("name")))
                hist.add(r)
                next(goal, n + 1, hist, finish, 2200L)
            }
            "wait" -> {
                hist.add("esperou a tela carregar")
                next(goal, n + 1, hist, finish, 1500L)
            }
            "confirm" -> {
                val q = o.optString("say").ifBlank { "Posso continuar?" }
                ask(q, goal, n, hist, finish, 1)
            }
            "done" -> finish("✓ " + o.optString("say"), curDone)
            "fail" -> finish("✗ " + o.optString("say"), curDone)
            else -> {
                hist.add("passo desconhecido")
                next(goal, n + 1, hist, finish, 600L)
            }
        }
    }
}
