package com.jarvis.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Prefs(c: Context) {
    private val p = c.applicationContext.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    private fun s(k: String, d: String): String = p.getString(k, d) ?: d
    private fun putS(k: String, v: String) { p.edit().putString(k, v).apply() }
    private fun putI(k: String, v: Int) { p.edit().putInt(k, v).apply() }
    private fun putB(k: String, v: Boolean) { p.edit().putBoolean(k, v).apply() }
    private fun putF(k: String, v: Float) { p.edit().putFloat(k, v).apply() }

    var provider: String
        get() = s("provider", "groq")
        set(v) { putS("provider", v) }
    var apiKey: String
        get() = s("key", "")
        set(v) { putS("key", v.trim()) }
    var model: String
        get() = s("model", "")
        set(v) { putS("model", v.trim()) }
    var sttModel: String
        get() = s("sttmodel", "")
        set(v) { putS("sttmodel", v.trim()) }
    var voice: String
        get() = s("voice", "")
        set(v) { putS("voice", v) }
    var rate: Float
        get() = p.getFloat("rate", 1.0f)
        set(v) { putF("rate", v) }
    var pitch: Float
        get() = p.getFloat("pitch", 1.0f)
        set(v) { putF("pitch", v) }
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) { putI("theme", v) }
    var style: Int
        get() = p.getInt("style", 0)
        set(v) { putI("style", v) }
    var lang: String
        get() = s("lang", "pt-BR")
        set(v) { putS("lang", v) }
    var userName: String
        get() = s("user", "")
        set(v) { putS("user", v.trim()) }

    // Etit em segundo plano (serviço + botão flutuante)
    var service: Boolean
        get() = p.getBoolean("service", true)
        set(v) { putB("service", v) }
    // microfone ligado (escutando a palavra de chamada)
    var micOn: Boolean
        get() = p.getBoolean("micon", true)
        set(v) { putB("micon", v) }
    // 0 = normal, 1 = paciente, 2 = muito paciente
    var patience: Int
        get() = p.getInt("patience", 1)
        set(v) { putI("patience", v) }
    // 0 = nuvem (Whisper/Gemini), 1 = reconhecimento do Google no aparelho
    var stt: Int
        get() = p.getInt("stt", 0)
        set(v) { putI("stt", v) }
    var confirm: Boolean
        get() = p.getBoolean("confirm", true)
        set(v) { putB("confirm", v) }
    var wakeExtra: String
        get() = s("wakeextra", "")
        set(v) { putS("wakeextra", v) }
    var bubbleX: Int
        get() = p.getInt("bx", -1)
        set(v) { putI("bx", v) }
    var bubbleY: Int
        get() = p.getInt("by", -1)
        set(v) { putI("by", v) }

    var countryCode: String
        get() = s("cc", "258")
        set(v) { putS("cc", v.filter { it.isDigit() }) }
    var readMsgs: Boolean
        get() = p.getBoolean("readmsgs", false)
        set(v) { putB("readmsgs", v) }
    var sosContact: String
        get() = s("sos", "")
        set(v) { putS("sos", v.trim()) }
    var sosPhrase: String
        get() = s("sosphrase", "socorro etit")
        set(v) { putS("sosphrase", v.trim()) }

    fun silenceMs(): Int {
        return when (patience) {
            0 -> 1800
            2 -> 4500
            else -> 3000
        }
    }

    fun modelOrDefault(): String {
        val m = model.trim()
        if (m.isNotEmpty()) return m
        return if (provider == "gemini") "gemini-3.5-flash-lite" else "openai/gpt-oss-20b"
    }

    fun sttModelOrDefault(): String {
        val m = sttModel.trim()
        if (m.isNotEmpty()) return m
        return if (provider == "gemini") modelOrDefault() else "whisper-large-v3"
    }

    private fun readMap(key: String): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        try {
            val o = JSONObject(s(key, "{}"))
            val ks = o.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                m[k] = o.optString(k)
            }
        } catch (e: Exception) {
        }
        return m
    }

    private fun putMap(key: String, k: String, v: String) {
        val m = LinkedHashMap<String, String>(readMap(key))
        m[k] = v
        putS(key, JSONObject().apply { m.forEach { (name, value) -> put(name, value) } }.toString())
    }

    private fun delMap(key: String, k: String) {
        val m = LinkedHashMap<String, String>(readMap(key))
        m.remove(k)
        putS(key, JSONObject().apply { m.forEach { (name, value) -> put(name, value) } }.toString())
    }

    // apelidos: "zap" -> "WhatsApp"
    fun aliasMap(): Map<String, String> = readMap("aliases")
    fun setAlias(word: String, means: String) = putMap("aliases", word, means)
    fun clearAliases() = putS("aliases", "{}")

    // correções de fala aprendidas: "abli" -> "abrir"
    fun fixMap(): Map<String, String> = readMap("fixes")
    fun setFix(heard: String, meant: String) = putMap("fixes", heard, meant)

    // rotinas: nome -> lista de ações (JSON)
    fun routineMap(): Map<String, String> = readMap("routines")
    fun setRoutine(name: String, json: String) = putMap("routines", name, json)
    fun deleteRoutine(name: String) = delMap("routines", name)

    fun routine(name: String): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        val js = readMap("routines")[name] ?: return out
        try {
            val arr = JSONArray(js)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i)
                if (o != null) out.add(o)
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun clearLearned() {
        putS("aliases", "{}")
        putS("fixes", "{}")
        putS("routines", "{}")
    }
}
