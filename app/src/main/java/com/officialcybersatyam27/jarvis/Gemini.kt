package com.officialcybersatyam27.jarvis

import org.json.*
import java.net.*

object Gemini {
    private fun content(role: String, text: String) =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    /** Blocking; call off the main thread. onText receives the reply so far. */
    fun ask(key: String, model: String, system: String, history: List<Item>, q: String, onText: (String) -> Unit): String {
        val contents = JSONArray()
        history.forEach { contents.put(content(it.role, it.text)) }
        contents.put(content("user", q))
        val body = JSONObject().put("contents", contents)
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse")
            .openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 20000; c.readTimeout = 60000
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("x-goog-api-key", key)
        try {
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode != 200) error(when (c.responseCode) {
                429 -> "Rate limit reached. Try again shortly."
                400, 401, 403 -> "Request rejected (${c.responseCode}). Check your API key and model."
                404 -> "Model '$model' not found. Change it in Settings."
                else -> "Gemini error ${c.responseCode}."
            })
            val out = StringBuilder()
            var searched = false
            c.inputStream.bufferedReader().forEachLine { line ->
                if (!line.startsWith("data:")) return@forEachLine
                val cand = JSONObject(line.drop(5)).optJSONArray("candidates")?.optJSONObject(0) ?: return@forEachLine
                if (cand.optJSONObject("groundingMetadata")?.has("groundingChunks") == true) searched = true
                val parts = cand.optJSONObject("content")?.optJSONArray("parts") ?: return@forEachLine
                for (i in 0 until parts.length()) out.append(parts.getJSONObject(i).optString("text"))
                onText(out.toString())
            }
            if (out.isEmpty()) error("Empty or blocked response.")
            return if (searched) "$out\n\n[Used Google Search]" else out.toString()
        } finally { c.disconnect() }
    }
}
