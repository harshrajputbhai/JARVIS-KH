package com.jarvis.kh.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CloudApiSlot(
    val provider: String,
    val model: String,
    val apiKey: String,
    val customEndpoint: String = ""
)

data class BrainReply(
    val text: String,
    val activeSource: String,
    val failoverNotice: String? = null
)

class HybridBrainRouter(
    private val vault: SecurityVaultEngine,
    private val sentinel: PrimeSentinelEngine
) {
    companion object {
        fun autoDetectProvider(rawKey: String): Triple<String, String, String> {
            val k = rawKey.trim()
            return when {
                k.startsWith("sk-or-") -> Triple("OPENROUTER", "openrouter/free", "https://openrouter.ai/api/v1/chat/completions")
                k.startsWith("AIza") -> Triple("GEMINI", "gemini-2.5-flash", "")
                k.startsWith("gsk_") -> Triple("GROQ", "llama-3.3-70b-versatile", "https://api.groq.com/openai/v1/chat/completions")
                k.startsWith("xai-") -> Triple("XAI_GROK", "grok-2-latest", "https://api.x.ai/v1/chat/completions")
                k.startsWith("sk-") -> Triple("OPENAI_COMPAT", "gpt-4o-mini", "https://api.openai.com/v1/chat/completions")
                else -> Triple("UNIVERSAL_AUTO", "openrouter/free", "https://openrouter.ai/api/v1/chat/completions")
            }
        }
    }

    suspend fun ask(prompt: String, apiSlots: List<CloudApiSlot>): BrainReply = withContext(Dispatchers.IO) {
        val net = sentinel.networkState.value
        val offlineEnabled = sentinel.isSlotEnabled("ai_offline_1b")
        val cloudEnabled = sentinel.isSlotEnabled("ai_cloud_pool")

        if (!net.internetReachable || !cloudEnabled || apiSlots.isEmpty()) {
            val offlineRes = runOfflineSub1B(prompt)
            return@withContext BrainReply(offlineRes, "OFFLINE <1B", if (apiSlots.isEmpty()) "No API key added" else "Offline")
        }

        val errors = mutableListOf<String>()
        for (slot in apiSlots) {
            val res = callSingleApi(prompt, slot)
            if (res.isSuccess) {
                return@withContext BrainReply(vault.redactSecrets(res.getOrThrow()), "${slot.provider} AUTO")
            } else {
                errors.add("${slot.provider}: ${res.exceptionOrNull()?.message}")
            }
        }

        val errSummary = errors.joinToString(" | ")
        if (offlineEnabled) {
            return@withContext BrainReply("${runOfflineSub1B(prompt)}\n\n[Debug: $errSummary]", "OFFLINE FALLBACK", "API Error")
        }
        BrainReply("API Error: $errSummary", "ERROR", "Check Key")
    }

    private fun callSingleApi(prompt: String, slot: CloudApiSlot): Result<String> = runCatching {
        val key = slot.apiKey.trim()
        val (detectedProv, defaultModel, defaultUrl) = autoDetectProvider(key)
        val prov = if (slot.provider.isBlank() || slot.provider == "AUTO") detectedProv else slot.provider.uppercase()
        val model = slot.model.ifBlank { defaultModel }

        if (prov == "GEMINI" || key.startsWith("AIza")) {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key")
            val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 12000; readTimeout = 15000
                setRequestProperty("Content-Type", "application/json"); doOutput = true
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) error("HTTP $code: ${raw.take(120)}")
            JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        } else {
            val endpoint = slot.customEndpoint.ifBlank { defaultUrl }
            val body = JSONObject().put("model", model).put("messages", JSONArray()
                .put(JSONObject().put("role", "user").put("content", prompt))
            )
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 12000; readTimeout = 15000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("HTTP-Referer", "https://github.com/harshrajputbhai/JARVIS-KH")
                setRequestProperty("X-Title", "JARVIS-KH-Prime")
                doOutput = true
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) error("HTTP $code: ${raw.take(140)}")
            JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        }
    }

    private fun runOfflineSub1B(prompt: String): String {
        val gguf = sentinel.modelsDir.listFiles()?.firstOrNull { it.name.endsWith(".gguf") && it.length() > 1_000_000L }
        return if (gguf != null) "Offline Engine (${gguf.name}) active for: '$prompt'."
        else "Sir, koi active Cloud API nahi mili aur /sdcard/JARVIS_KH/models/ mein offline <1B .gguf model bhi nahi hai."
    }
}
