package com.jarvis.assistant

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale

// Transforma o áudio gravado em texto usando a mesma chave da IA (Groq Whisper ou Gemini).
class Transcriber(private val prefs: Prefs) {
    fun transcribe(wav: ByteArray): String {
        val t = if (prefs.provider == "gemini") gemini(wav) else groq(wav)
        return clean(t)
    }

    private fun clean(t0: String): String {
        val t = t0.trim().trim('"')
        val low = t.lowercase()
        if (low.contains("amara.org") || low.contains("legendas pela comunidade")) return ""
        if (low == "vazio" || low == "(vazio)" || low == "[vazio]") return ""
        return t
    }

    private fun groq(wav: ByteArray): String {
        val boundary = "----etit" + System.nanoTime()
        val body = ByteArrayOutputStream()
        val lang = Locale.forLanguageTag(prefs.lang).language
        fun field(n: String, v: String) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + n + "\"\r\n\r\n" + v + "\r\n").toByteArray(Charsets.UTF_8))
        }
        field("model", prefs.sttModelOrDefault())
        field("language", lang)
        field("response_format", "json")
        field("temperature", "0")
        val hint = prefs.fixMap().values.joinToString(", ").take(180)
        if (hint.isNotEmpty()) field("prompt", "Etit, " + hint)
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.wav\"\r\nContent-Type: audio/wav\r\n\r\n").toByteArray(Charsets.UTF_8))
        body.write(wav)
        body.write(("\r\n--" + boundary + "--\r\n").toByteArray(Charsets.UTF_8))
        val resp = Http.post("https://api.groq.com/openai/v1/audio/transcriptions", body.toByteArray(),
            "multipart/form-data; boundary=" + boundary,
            mapOf("Authorization" to "Bearer " + prefs.apiKey))
        return JSONObject(resp).optString("text")
    }

    private fun gemini(wav: ByteArray): String {
        val prompt = "Transcreva fielmente o áudio no idioma " + prefs.lang + ". " +
            "A pessoa pode falar devagar, gaguejar (sílabas ou palavras repetidas, pausas) ou trocar o som de letras como o R. " +
            "Escreva o que ela QUIS dizer, sem repetições de gagueira e sem hesitações. " +
            "Responda somente com a frase, sem aspas e sem comentários. Se não houver fala, responda: vazio"
        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(JSONObject().put("inlineData", JSONObject()
                .put("mimeType", "audio/wav")
                .put("data", Base64.encodeToString(wav, Base64.NO_WRAP))))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" + prefs.sttModelOrDefault() + ":generateContent"
        val resp = Http.post(url, body.toString().toByteArray(Charsets.UTF_8),
            "application/json; charset=utf-8", mapOf("x-goog-api-key" to prefs.apiKey))
        return JSONObject(resp).getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0).getString("text")
    }
}
