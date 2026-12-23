package com.jarvis.assistant

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Http {
    fun post(url: String, body: ByteArray, contentType: String, headers: Map<String, String>): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("Content-Type", contentType)
            for ((k, v) in headers) c.setRequestProperty(k, v)
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
            return read(c)
        } finally {
            c.disconnect()
        }
    }

    fun get(url: String, headers: Map<String, String>): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "GET"
            c.connectTimeout = 15000
            c.readTimeout = 30000
            for ((k, v) in headers) c.setRequestProperty(k, v)
            return read(c)
        } finally {
            c.disconnect()
        }
    }

    private fun read(c: HttpURLConnection): String {
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val txt = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        if (code !in 200..299) throw RuntimeException("Erro $code: " + errMsg(txt))
        return txt
    }

    fun errMsg(t: String): String {
        var m = t
        try {
            val o = JSONObject(t).opt("error")
            if (o is JSONObject) m = o.optString("message", t)
        } catch (e: Exception) {
        }
        return m.take(200)
    }
}
