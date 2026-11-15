package com.motonotch

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class Msg(val role: String, val text: String) // role: "user" or "assistant"

/** The only code in the app that touches the network. Every call checks the internet switch first. */
object AiClient {
    val PROVIDERS = listOf("OpenAI", "Anthropic", "Gemini")
    val DEFAULT_MODELS = listOf("gpt-4o-mini", "claude-haiku-5-5", "gemini-1.5-flash")

    suspend fun chat(ctx: Context, provider: Int, msgs: List<Msg>): String = withContext(Dispatchers.IO) {
        val prefs = Prefs(ctx)
        if (!prefs.internetEnabled) {
            error("Internet is switched off in Moto notch. Turn it on in Privacy to use AI chat.")
        }
        val key = prefs.getKey(provider) ?: error("No API key saved for ${PROVIDERS[provider]}.")
        val model = prefs.model(provider)
        when (provider) {
            0 -> openai(key, model, msgs)
            1 -> anthropic(key, model, msgs)
            else -> gemini(key, model, msgs)
        }
    }

    private fun openai(key: String, model: String, msgs: List<Msg>): String {
        val arr = JSONArray()
        msgs.forEach { arr.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val body = JSONObject().put("model", model).put("messages", arr).toString()
        val res = post("https://api.openai.com/v1/chat/completions", mapOf("Authorization" to "Bearer $key"), body)
        return JSONObject(res).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun anthropic(key: String, model: String, msgs: List<Msg>): String {
        val arr = JSONArray()
        msgs.forEach { arr.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val body = JSONObject().put("model", model).put("max_tokens", 1024).put("messages", arr).toString()
        val res = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body
        )
        return JSONObject(res).getJSONArray("content").getJSONObject(0).getString("text")
    }

    private fun gemini(key: String, model: String, msgs: List<Msg>): String {
        val arr = JSONArray()
        msgs.forEach {
            val role = if (it.role == "assistant") "model" else "user"
            arr.put(
                JSONObject().put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", it.text)))
            )
        }
        val body = JSONObject().put("contents", arr).toString()
        val res = post(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
            mapOf("x-goog-api-key" to key),
            body
        )
        return JSONObject(res).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
    }

    private fun post(url: String, headers: Map<String, String>, body: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("HTTP $code: ${text.take(300)}")
            return text
        } finally {
            c.disconnect()
        }
    }
}
