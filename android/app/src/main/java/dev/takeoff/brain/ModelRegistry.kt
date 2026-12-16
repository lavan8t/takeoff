package dev.takeoff.brain

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GeminiModelInfo(
    val id: String,
    val shortName: String,
    val displayName: String,
    val supportsLive: Boolean,
    val supportsGenerate: Boolean,
)

data class DiscoveredModels(
    val liveModels: List<GeminiModelInfo> = emptyList(),
    val decisionModels: List<GeminiModelInfo> = emptyList(),
    val lastSyncedElapsedMs: Long = 0L,
    val lastError: String? = null,
)

class ModelRegistry(
    private val apiKeyProvider: () -> String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
) {
    private val _discovered = MutableStateFlow(DiscoveredModels())
    val discovered: StateFlow<DiscoveredModels> = _discovered.asStateFlow()

    @Volatile
    private var cachedForKeyHash: Int = 0

    suspend fun refreshIfNeeded(force: Boolean = false): DiscoveredModels = withContext(Dispatchers.IO) {
        val key = apiKeyProvider().trim()
        if (key.isEmpty()) {
            val empty = DiscoveredModels(lastError = "API key not set")
            _discovered.value = empty
            return@withContext empty
        }
        val now = SystemClock.elapsedRealtime()
        val current = _discovered.value
        val keyHash = key.hashCode()
        if (!force &&
            cachedForKeyHash == keyHash &&
            current.liveModels.isNotEmpty() &&
            current.decisionModels.isNotEmpty() &&
            (now - current.lastSyncedElapsedMs) < CACHE_TTL_MS
        ) {
            return@withContext current
        }

        val fetched = runCatching { fetchAllModels(key) }
        val result = fetched.getOrElse { err ->
            val fallback = current.copy(lastError = err.message ?: "Model discovery failed")
            _discovered.value = fallback
            return@withContext fallback
        }
        cachedForKeyHash = keyHash
        _discovered.value = result
        result
    }

    fun resolveLiveCandidates(preferred: String): List<String> {
        val available = _discovered.value.liveModels.map { it.id }
        val base = if (available.isNotEmpty()) available else GeminiLiveClient.LIVE_MODEL_CHAIN
        val cleanedPref = preferred.trim()
        if (cleanedPref.isEmpty()) return base
        val normalizedPref = if (cleanedPref.startsWith("models/")) cleanedPref else "models/$cleanedPref"
        return buildList {
            add(normalizedPref)
            for (m in base) {
                if (m != normalizedPref) add(m)
            }
        }
    }

    fun resolveDecisionCandidates(preferred: String): List<String> {
        val available = _discovered.value.decisionModels.map { it.shortName }
        val base = if (available.isNotEmpty()) available else DecisionsClient.MODEL_CHAIN
        val cleanedPref = preferred.trim().removePrefix("models/")
        if (cleanedPref.isEmpty()) return base
        return buildList {
            add(cleanedPref)
            for (m in base) {
                if (m != cleanedPref) add(m)
            }
        }
    }

    private fun fetchAllModels(key: String): DiscoveredModels {
        val all = mutableListOf<GeminiModelInfo>()
        var pageToken: String? = null
        var pages = 0

        do {
            val url = buildString {
                append("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100&key=")
                append(key)
                if (!pageToken.isNullOrEmpty()) {
                    append("&pageToken=")
                    append(pageToken)
                }
            }
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("ListModels HTTP ${resp.code}")
                }
                val root = JSONObject(resp.body.string())
                val arr = root.optJSONArray("models")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("name").trim()
                        if (id.isEmpty()) continue
                        val shortName = id.removePrefix("models/")
                        val displayName = obj.optString("displayName", shortName).ifBlank { shortName }
                        val methodsArr = obj.optJSONArray("supportedGenerationMethods")
                        val methods = buildSet {
                            if (methodsArr != null) {
                                for (j in 0 until methodsArr.length()) {
                                    add(methodsArr.optString(j))
                                }
                            }
                        }
                        all += GeminiModelInfo(
                            id = id,
                            shortName = shortName,
                            displayName = displayName,
                            supportsLive = "bidiGenerateContent" in methods,
                            supportsGenerate = "generateContent" in methods,
                        )
                    }
                }
                pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
            }
            pages++
        } while (!pageToken.isNullOrEmpty() && pages < 4)

        val live = all
            .filter { it.supportsLive && !it.shortName.contains("translate", ignoreCase = true) }
            .sortedBy { rankLiveModel(it.shortName) }

        val decisions = all
            .filter { info ->
                info.supportsGenerate &&
                    !info.shortName.contains("embedding", ignoreCase = true) &&
                    !info.shortName.contains("tts", ignoreCase = true) &&
                    !info.shortName.contains("image", ignoreCase = true) &&
                    !info.shortName.contains("aqa", ignoreCase = true) &&
                    !info.shortName.contains("imagen", ignoreCase = true) &&
                    !info.shortName.contains("veo", ignoreCase = true) &&
                    !info.shortName.contains("lyria", ignoreCase = true)
            }
            .sortedBy { rankDecisionModel(it.shortName) }

        return DiscoveredModels(
            liveModels = live,
            decisionModels = decisions,
            lastSyncedElapsedMs = SystemClock.elapsedRealtime(),
            lastError = null,
        )
    }

    internal fun rankLiveModel(shortName: String): Int {
        val low = shortName.lowercase()
        return when {
            low == "gemini-4-live" -> 0
            low.startsWith("gemini-4-live") -> 1
            low == "gemini-3.8-live" -> 2
            low.startsWith("gemini-3.8-live") && !low.contains("extended") -> 3
            low.contains("live") && low.contains("3.") -> 4
            low.contains("native-audio") && low.contains("2.5") -> 5
            low.contains("live") && low.contains("2.5") -> 6
            low.contains("live") -> 7
            else -> 20
        }
    }

    internal fun rankDecisionModel(shortName: String): Int {
        val low = shortName.lowercase()
        return when {
            low == "gemini-4-hydrogen" -> 0
            low == "gemini-4-neon" -> 1
            low == "gemini-3.8-flash" -> 2
            low == "gemini-3-flash-preview" -> 3
            low == "gemini-3.8-pro" -> 4
            low.contains("computer-use") -> 5
            low == "gemini-2.5-flash" -> 6
            low == "gemini-2.5-pro" -> 7
            low.startsWith("gemini-4") -> 8
            low.startsWith("gemini-3") -> 9
            low.startsWith("gemini-2.5") && !low.contains("lite") -> 10
            low.contains("flash") -> 12
            else -> 20
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 15 * 60_000L
    }
}
