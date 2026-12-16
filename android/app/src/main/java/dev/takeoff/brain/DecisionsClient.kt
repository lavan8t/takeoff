package dev.takeoff.brain

import dev.takeoff.shared.protocol.AgentAction
import dev.takeoff.shared.protocol.ConditionalDecision
import dev.takeoff.shared.tree.UiTreeDiff
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class DecisionsClient(
    private val apiKeyProvider: () -> String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build(),
    private val bucket: TokenBucket = TokenBucket(maxTokens = 200),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun decideConditional(
        goal: String,
        diff: UiTreeDiff,
    ): ConditionalDecision? = withContext(Dispatchers.IO) {
        val key = apiKeyProvider().trim()
        if (key.isEmpty() || !bucket.tryAcquire()) return@withContext null

        try {
            val prompt = buildString {
                appendLine("User voice goal: $goal")
                appendLine("Return strict JSON matching ConditionalDecision(primary, branches, fallback).")
                appendLine(diff.toUntrustedPromptBlock())
            }
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
            }
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body.string()
                val text = JSONObject(body)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
                if (text.isBlank()) return@withContext null
                runCatching { json.decodeFromString<ConditionalDecision>(text) }
                    .getOrElse { ConditionalDecision(primary = AgentAction.Wait(250L)) }
            }
        } catch (_: Exception) {
            null
        } finally {
            bucket.release()
        }
    }
}
