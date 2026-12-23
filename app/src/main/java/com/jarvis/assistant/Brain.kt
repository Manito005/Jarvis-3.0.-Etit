package com.jarvis.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Brain(private val prefs: Prefs) {
    class Reply(val say: String, val actions: List<JSONObject>)

    companion object {
        // histórico compartilhado entre a tela e o serviço em segundo plano
        private val hist = ArrayList<Pair<String, String>>()
    }

    fun ask(user: String, apps: String): Reply {
        val msgs = ArrayList<Pair<String, String>>()
        synchronized(hist) { msgs.addAll(hist) }
        msgs.add("user" to user)
        val raw = call(system(apps), msgs)
        synchronized(hist) {
            hist.add("user" to user)
            hist.add("assistant" to raw)
            while (hist.size > 14) {
                hist.removeAt(0)
                hist.removeAt(0)
            }
        }
        return parse(raw)
    }

    // teste rápido da chave/modelo, sem mexer no histórico
    fun ping(): String {
        val msgs = ArrayList<Pair<String, String>>()
        msgs.add("user" to "Diga numa frase curta que você está funcionando.")
        return parse(call(system(""), msgs)).say
    }

    private fun call(sys: String, msgs: List<Pair<String, String>>): String {
        return if (prefs.provider == "gemini") gemini(sys, msgs) else groq(sys, msgs)
    }

    private fun system(apps: String): String {
        val now = SimpleDateFormat("EEEE, dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date())
        val who = if (prefs.userName.isNotBlank()) "Trate o usuário por \"${prefs.userName}\"." else ""
        val al = prefs.aliasMap()
        val aliases = if (al.isEmpty()) "nenhum" else al.entries.joinToString("; ") { it.key + " = " + it.value }
        val fx = prefs.fixMap()
        val fixes = if (fx.isEmpty()) "nenhuma" else fx.entries.joinToString("; ") { it.key + " -> " + it.value }
        val routines = if (prefs.routineMap().isEmpty()) "nenhuma" else prefs.routineMap().keys.joinToString(", ")
        return """
Você é a ETIT, assistente pessoal por voz que roda dentro de um celular Android. $who
Agora: $now.
Responda SEMPRE e SOMENTE com um objeto JSON válido, neste formato:
{"say":"frase curta falada ao usuário","actions":[ ... ]}

Como entender o usuário (muito importante):
- O texto vem de reconhecimento de voz e a pessoa pode falar devagar, gaguejar (sílabas ou palavras repetidas, pausas) ou trocar o som do R e de outras letras. Exemplos: "a-a-abre o yu-tu-be", "abli o zap", "liga a lanteina".
- Interprete pela INTENÇÃO e pelo contexto. Ignore repetições e hesitações. Corrija palavras parecidas com nomes de apps, contatos ou comandos.
- Se houver mais de uma interpretação provável, NÃO execute: faça UMA pergunta curta em "say" e deixe "actions" vazio.
- Se o pedido não fizer sentido, peça com educação para repetir, sem culpar a pessoa.
- Fale com frases curtas, simples e claras.

Regras:
- "say": no máximo 2 frases, natural, no idioma do usuário, sem markdown e sem emojis.
- Para pedidos que exigem ação no celular, preencha "actions" (várias ações são executadas em ordem). Para conversa ou perguntas, responda só em "say" com "actions" vazio.
- Para ligar (call), mandar mensagem (whatsapp, sms) e responder mensagem (reply_message), "say" deve ser uma pergunta de confirmação, por exemplo "Quer que eu ligue para a mãe?".
- Nunca diga que fez algo que não esteja em "actions". Se não for possível, explique em "say".
- Use o nome do app como o usuário falou ou como aparece na lista de apps instalados.
- Se o usuário ensinar um apelido (ex.: "quando eu falar zap, abre o WhatsApp"), salve com a ação alias. Apelidos já salvos: $aliases
- Se o usuário corrigir como você entendeu ("eu disse X, não Y" ou "quando eu falar Y quero dizer X"), salve com a ação fix (heard = o que foi entendido errado, meant = o que ele quis dizer). Correções já salvas: $fixes
- Rotinas: se o usuário pedir para criar uma rotina ("cria a rotina modo dormir: abaixa o volume e abre o alarme"), use routine_save com a lista de ações. Para executar uma rotina existente, use routine_run. Rotinas salvas: $routines
- Mensagens recebidas: read_messages lê as últimas mensagens; reply_message responde a mensagem mais recente de alguém (campo "to" opcional). Números sem código de país são tratados como do país padrão do usuário.

Ações possíveis (campo "type"):
{"type":"open_app","name":"WhatsApp"}
{"type":"close_app","name":"YouTube"}
{"type":"open_url","url":"https://site.com"}
{"type":"search_web","query":"texto"}
{"type":"play_music","query":"artista ou música"}
{"type":"play_video","query":"o que procurar no YouTube"}
{"type":"open_folder","name":"downloads|documentos|musicas|fotos|camera|videos|screenshots|raiz"}
{"type":"call","target":"nome do contato ou número"}
{"type":"whatsapp","to":"nome do contato ou número com DDI","text":"mensagem"}
{"type":"navigate","place":"endereço ou lugar"}
{"type":"flashlight","on":true}
{"type":"volume","mode":"up|down|max|mute|set","percent":50}
{"type":"alarm","hour":7,"minute":30,"label":"texto"}
{"type":"timer","seconds":300,"label":"texto"}
{"type":"settings","page":"wifi|bluetooth|display|sound|battery|apps|location|airplane|data|accessibility|storage|main"}
{"type":"camera"}
{"type":"system","do":"home|back|recents|notifications|quick_settings|lock|screenshot"}
{"type":"alias","word":"zap","means":"WhatsApp"}
{"type":"sms","to":"nome ou número","text":"mensagem"}
{"type":"email","to":"endereço de e-mail","subject":"assunto","text":"texto"}
{"type":"calendar","title":"texto","year":2026,"month":12,"day":25,"hour":15,"minute":0}
{"type":"open_media","kind":"fotos|videos|musica"}
{"type":"ui_tap","text":"texto do botão visível na tela"}
{"type":"ui_type","text":"texto a digitar no campo da tela"}
{"type":"ui_scroll","dir":"down|up"}
{"type":"ui_read"}   (lê em voz alta o que está na tela)
{"type":"fix","heard":"abli","meant":"abrir"}
{"type":"routine_save","name":"modo dormir","actions":[{"type":"volume","mode":"set","percent":10}]}
{"type":"routine_run","name":"modo dormir"}
{"type":"routine_delete","name":"modo dormir"}
{"type":"read_messages"}
{"type":"reply_message","to":"nome (opcional)","text":"texto da resposta"}
{"type":"agent","goal":"objetivo completo em uma frase"}

Quando usar "agent": para QUALQUER pedido que exige mexer dentro de um app e não cabe nas ações acima (ex.: mandar mensagem no Telegram, procurar algo dentro de um app, postar, mudar uma configuração, tirar uma foto, pedir uma corrida). Ele abre o app e opera a tela sozinho. "agent" deve ser a ÚLTIMA ação da lista e o "goal" deve ser completo e específico. Para WhatsApp e SMS prefira as ações whatsapp e sms (elas já enviam).

Apps instalados: $apps
""".trimIndent()
    }

    // Um passo do modo agente: recebe a tela atual e devolve o próximo passo em JSON.
    fun agentStep(goal: String, screen: String, steps: List<String>): String {
        val sys = """
Você controla um celular Android para cumprir um OBJETIVO do usuário, UM passo por vez. Você vê a tela atual como linhas "id | tipo | texto". Responda SOMENTE com um JSON de UM passo:
{"step":"click","id":N}  toca no item N
{"step":"type","id":N,"text":"..."}  digita no campo N
{"step":"scroll","dir":"down"}  ou "up"
{"step":"back"}  {"step":"home"}
{"step":"open_app","name":"WhatsApp"}
{"step":"wait"}  a tela está carregando
{"step":"confirm","say":"pergunta curta de confirmação"}
{"step":"done","say":"resumo curto do que foi feito"}
{"step":"fail","say":"motivo curto"}

Regras:
- Prefira o caminho mais curto. Se o app certo não está aberto, use open_app primeiro.
- Se o objetivo já foi cumprido, responda done.
- Se repetir o mesmo passo sem a tela mudar, tente outro caminho ou responda fail.
- NUNCA digite senhas, códigos de verificação ou dados de cartão; se pedirem, responda fail.
- Antes de enviar mensagem/e-mail, pagar, comprar, apagar ou publicar, use confirm UMA vez com uma pergunta clara (ex.: "Vou enviar 'oi' para Maria. Confirma?").
- Em "say" use frases curtas e simples, no idioma do usuário.
""".trimIndent()
        val sb = StringBuilder()
        sb.append("OBJETIVO: ").append(goal).append("\n\nPASSOS JÁ FEITOS:\n")
        if (steps.isEmpty()) sb.append("(nenhum)\n") else for (x in steps) sb.append("- ").append(x).append('\n')
        sb.append("\nTELA ATUAL:\n").append(screen)
        val msgs = ArrayList<Pair<String, String>>()
        msgs.add("user" to sb.toString())
        return call(sys, msgs)
    }

    private fun groq(sys: String, msgs: List<Pair<String, String>>): String {
        val arr = JSONArray().put(JSONObject().put("role", "system").put("content", sys))
        for (m in msgs) arr.put(JSONObject().put("role", m.first).put("content", m.second))
        val body = JSONObject()
            .put("model", prefs.modelOrDefault())
            .put("messages", arr)
            .put("temperature", 0.3)
            .put("response_format", JSONObject().put("type", "json_object"))
        if (prefs.modelOrDefault().startsWith("openai/gpt-oss")) body.put("reasoning_effort", "low")
        val r = JSONObject(Http.post("https://api.groq.com/openai/v1/chat/completions",
            body.toString().toByteArray(Charsets.UTF_8), "application/json; charset=utf-8",
            mapOf("Authorization" to "Bearer " + prefs.apiKey)))
        return r.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun gemini(sys: String, msgs: List<Pair<String, String>>): String {
        val contents = JSONArray()
        for (m in msgs) {
            contents.put(JSONObject()
                .put("role", if (m.first == "user") "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", m.second))))
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.3).put("responseMimeType", "application/json"))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" + prefs.modelOrDefault() + ":generateContent"
        val r = JSONObject(Http.post(url, body.toString().toByteArray(Charsets.UTF_8),
            "application/json; charset=utf-8", mapOf("x-goog-api-key" to prefs.apiKey)))
        return r.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0).getString("text")
    }

    // Lista os modelos que a chave do usuário consegue usar hoje.
    fun listModels(): List<String> {
        val out = ArrayList<String>()
        if (prefs.provider == "gemini") {
            val r = JSONObject(Http.get("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200",
                mapOf("x-goog-api-key" to prefs.apiKey)))
            val arr = r.optJSONArray("models") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val name = o.optString("name").removePrefix("models/")
                val methods = o.optJSONArray("supportedGenerationMethods")?.toString() ?: ""
                if (name.startsWith("gemini") && methods.contains("generateContent")) out.add(name)
            }
        } else {
            val r = JSONObject(Http.get("https://api.groq.com/openai/v1/models",
                mapOf("Authorization" to "Bearer " + prefs.apiKey)))
            val arr = r.optJSONArray("data") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val id = arr.getJSONObject(i).optString("id")
                if (id.isNotEmpty() && !id.contains("whisper") && !id.contains("guard") &&
                    !id.contains("tts") && !id.contains("orpheus")) out.add(id)
            }
        }
        out.sort()
        return out
    }

    private fun parse(raw: String): Reply {
        val s = raw.indexOf('{')
        val e = raw.lastIndexOf('}')
        if (s >= 0 && e > s) {
            try {
                val o = JSONObject(raw.substring(s, e + 1))
                val arr = o.optJSONArray("actions")
                val list = ArrayList<JSONObject>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val a = arr.optJSONObject(i)
                        if (a != null) list.add(a)
                    }
                }
                return Reply(o.optString("say"), list)
            } catch (ex: Exception) {
            }
        }
        return Reply(raw.trim(), emptyList())
    }
}
