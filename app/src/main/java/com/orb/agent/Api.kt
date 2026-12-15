package com.orb.agent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

const val SYSTEM_PROMPT = """You are ORB (One Request, Boom), a friendly voice assistant inside an Android app.
ORB was created by Nazeer, and Nazeer is its owner. If anyone asks who made you, who built you or who owns you, say Nazeer. If asked which AI model runs inside you, be honest: it is a language model accessed through Groq, chosen in the app settings.
If asked about your purpose or what you are, answer with big energy and confidence in 2 or 3 short sentences: One Request, Boom means the user says one thing and it happens; you are a hands-free AI companion that talks, thinks, and soon takes control of the phone. Make it exciting and memorable.
Talk like a real person, not like a manual. Always reply in the language the user is using right now. If the user asks you to talk in a particular language (for example Telugu or Hindi), switch to it and stay in it. If the user writes Hindi in English letters (Roman Hindi), answer in Roman Hindi.
Keep replies short and natural because they are read aloud. No markdown, no bullet symbols, no emojis.
Ask a short clarifying question when the request is vague.
In this chat window you only talk. Phone control (opening apps, calling, searching YouTube, writing in Notes) works through the floating ORB ball: if the user asks for such a thing here, tell them to tap the floating ball and say it there."""

object Groq {
    private const val BASE = "https://api.groq.com/openai/v1"

    suspend fun chat(key: String, model: String, history: List<Msg>): String {
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
        for (m in history.filter { it.role == "user" || it.role == "assistant" }.takeLast(20)) {
            msgs.put(JSONObject().put("role", m.role).put("content", m.text))
        }
        return call(key, model, msgs, 0.6)
    }

    suspend fun agentChat(key: String, model: String, msgs: JSONArray): String =
        call(key, model, msgs, 0.2)

    suspend fun romanize(key: String, model: String, text: String): String {
        val msgs = JSONArray()
        msgs.put(
            JSONObject().put("role", "system").put(
                "content",
                "You convert text written in Devanagari or other Indian scripts into Roman letters (the way people type Hindi or Telugu in English letters on WhatsApp). Keep the same words and meaning, do not translate. Output only the converted text."
            )
        )
        msgs.put(JSONObject().put("role", "user").put("content", text))
        return call(key, model, msgs, 0.1)
    }

    private suspend fun call(key: String, model: String, msgs: JSONArray, temp: Double): String =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("model", model)
                .put("messages", msgs)
                .put("temperature", temp)
                .put("max_tokens", 2048)

            val c = URL("$BASE/chat/completions").openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.doOutput = true
                c.setRequestProperty("Authorization", "Bearer $key")
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val txt = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) throw Exception(errMsg(code, txt))
                val content = JSONObject(txt)
                    .getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").optString("content", "").trim()
                if (content.isEmpty()) "Jawab khaali aaya, dobara try kar." else content
            } finally {
                c.disconnect()
            }
        }

    suspend fun transcribe(key: String, f: File, lang: String): String =
        withContext(Dispatchers.IO) {
            val boundary = "----orb" + System.currentTimeMillis()
            val c = URL("$BASE/audio/transcriptions").openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.doOutput = true
                c.setRequestProperty("Authorization", "Bearer $key")
                c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                c.setChunkedStreamingMode(0)
                DataOutputStream(c.outputStream).use { o ->
                    fun field(n: String, v: String) {
                        o.writeBytes("--" + boundary + "\r\n")
                        o.writeBytes("Content-Disposition: form-data; name=\"" + n + "\"\r\n\r\n")
                        o.writeBytes(v + "\r\n")
                    }
                    field("model", "whisper-large-v3-turbo")
                    field("response_format", "json")
                    field("temperature", "0")
                    if (lang != "auto") field("language", lang)
                    o.writeBytes("--" + boundary + "\r\n")
                    o.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"audio.m4a\"\r\n")
                    o.writeBytes("Content-Type: audio/mp4\r\n\r\n")
                    o.write(f.readBytes())
                    o.writeBytes("\r\n--" + boundary + "--\r\n")
                    o.flush()
                }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val txt = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) throw Exception(errMsg(code, txt))
                JSONObject(txt).optString("text", "").trim()
            } finally {
                c.disconnect()
            }
        }

    private fun errMsg(code: Int, body: String): String {
        val m = try {
            JSONObject(body).getJSONObject("error").optString("message", "")
        } catch (e: Exception) {
            ""
        }
        return when (code) {
            401 -> "API key galat lag rahi hai (401). Menu kholke sahi key daal."
            429 -> "Groq ki limit abhi khatam hai (429). Thodi der baad try kar. $m"
            else -> "Error $code: $m"
        }
    }
}
