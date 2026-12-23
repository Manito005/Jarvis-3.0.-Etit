package com.jarvis.assistant

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Comandos simples entendidos no próprio celular: funcionam sem internet e sem gastar a IA.
object Local {
    class Cmd(val say: String, val actions: List<JSONObject>)

    private fun j(type: String, vararg kv: Pair<String, Any>): JSONObject {
        val o = JSONObject()
        o.put("type", type)
        for ((k, v) in kv) o.put(k, v)
        return o
    }

    private fun one(say: String, a: JSONObject): Cmd = Cmd(say, listOf(a))

    private fun has(n: String, vararg words: String): Boolean {
        for (w in words) if (n.contains(w)) return true
        return false
    }

    fun parse(text: String, actions: Actions, prefs: Prefs): Cmd? {
        val n = Wake.norm(text)
        if (n.isEmpty()) return null

        // rotinas salvas
        for ((name, _) in prefs.routineMap()) {
            if (n == name || n == "ativar $name" || n == "ativa $name" || n == "executar $name" ||
                n == "rotina $name" || n == "modo $name") {
                return Cmd("Certo.", prefs.routine(name))
            }
        }

        if (has(n, "que horas") || n == "horas") {
            val c = Calendar.getInstance()
            return Cmd(String.format(Locale("pt", "BR"), "São %02d:%02d.", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)), emptyList())
        }
        if (has(n, "que dia e hoje", "data de hoje", "que data")) {
            val d = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", Locale("pt", "BR")).format(Date())
            return Cmd("Hoje é $d.", emptyList())
        }

        if (has(n, "lanterna")) {
            val off = has(n, "apaga", "apagar", "desliga", "desligar")
            val on = has(n, "liga", "ligar", "acende", "acender", "ativa", "ativar")
            return if (off) one("Lanterna desligada.", j("flashlight", Pair("on", false)))
            else if (on) one("Lanterna ligada.", j("flashlight", Pair("on", true)))
            else one("Certo.", j("flashlight", Pair("toggle", true)))
        }

        if (has(n, "volume")) {
            if (has(n, "maximo")) return one("Volume no máximo.", j("volume", Pair("mode", "max")))
            if (has(n, "mudo", "silencio")) return one("Mudo.", j("volume", Pair("mode", "mute")))
            if (has(n, "mais", "aumenta", "aumentar", "sobe", "subir", "alto")) return one("Aumentando.", j("volume", Pair("mode", "up")))
            if (has(n, "menos", "diminui", "diminuir", "abaixa", "abaixar", "baixa", "baixar", "baixo")) return one("Diminuindo.", j("volume", Pair("mode", "down")))
            return null
        }

        if (has(n, "ler a tela", "le a tela", "ler tela")) return one("", j("ui_read"))
        if (has(n, "minhas mensagens", "ler mensagens", "le as mensagens", "ler as mensagens")) return one("", j("read_messages"))

        if (n == "voltar" || n == "volta") return one("Voltando.", j("system", Pair("do", "back")))
        if (n == "inicio" || n == "tela inicial" || n == "ir para o inicio") return one("Tela inicial.", j("system", Pair("do", "home")))
        if (has(n, "bloquear a tela", "bloqueia a tela", "bloquear o celular", "bloqueia o celular")) return one("Bloqueando.", j("system", Pair("do", "lock")))
        if (has(n, "captura de tela", "tirar print", "tira print", "screenshot")) return one("Tirando print.", j("system", Pair("do", "screenshot")))

        val openVerb = Regex("^(abre|abrir|abra|abri|inicia|iniciar|executa|executar|vai para|ir para) (o |a |os |as )?(.+)$")
        val m = openVerb.find(n)
        if (m != null) {
            val name = m.groupValues[3]
            if (has(name, "wi fi", "wifi")) return one("Abrindo o Wi-Fi.", j("settings", Pair("page", "wifi")))
            if (has(name, "bluetooth")) return one("Abrindo o Bluetooth.", j("settings", Pair("page", "bluetooth")))
            if (name == "configuracoes" || name == "ajustes") return one("Abrindo as configurações.", j("settings", Pair("page", "main")))
            if (!name.contains(" e ") && name.split(" ").size <= 3 && actions.hasApp(name)) {
                return one("Abrindo.", j("open_app", Pair("name", name)))
            }
            return null
        }
        val closeVerb = Regex("^(fecha|fechar|feche|encerra|encerrar) (o |a |os |as )?(.+)$")
        val c = closeVerb.find(n)
        if (c != null) {
            val name = c.groupValues[3]
            if (!name.contains(" e ") && name.split(" ").size <= 3 && actions.hasApp(name)) {
                return one("Fechando.", j("close_app", Pair("name", name)))
            }
        }
        return null
    }
}
