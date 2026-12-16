package dev.takeoff.data

import android.content.Context
import dev.takeoff.a11y.ActionLogEntry
import dev.takeoff.a11y.ChatRole
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ChatSessionRecord(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val entries: List<ActionLogEntry>,
) {
    val messageCount: Int
        get() = entries.count { it.role == ChatRole.USER || it.role == ChatRole.MODEL }

    val actionCount: Int
        get() = entries.count { it.role == ChatRole.ACTION }

    val preview: String
        get() = entries
            .lastOrNull { it.role == ChatRole.MODEL || it.role == ChatRole.USER || it.role == ChatRole.ACTION }
            ?.summary
            .orEmpty()
}

class ChatHistoryStore(private val storageFile: File) {
    constructor(context: Context) : this(File(context.filesDir, HISTORY_FILE_NAME))

    @Synchronized
    fun loadAll(): List<ChatSessionRecord> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            val raw = storageFile.readText()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val record = decodeSession(obj) ?: continue
                    add(record)
                }
            }.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun upsertSession(session: ChatSessionRecord): List<ChatSessionRecord> {
        val current = loadAll().toMutableList()
        val existingIdx = current.indexOfFirst { it.id == session.id }
        if (existingIdx >= 0) {
            current[existingIdx] = session
        } else {
            current.add(0, session)
        }
        val trimmed = current
            .sortedByDescending { it.updatedAtMs }
            .take(MAX_SESSIONS)
        writeAll(trimmed)
        return trimmed
    }

    @Synchronized
    fun deleteSession(sessionId: String): List<ChatSessionRecord> {
        val updated = loadAll().filterNot { it.id == sessionId }
        writeAll(updated)
        return updated
    }

    @Synchronized
    fun clearAll(): List<ChatSessionRecord> {
        runCatching {
            if (storageFile.exists()) {
                storageFile.delete()
            }
        }
        return emptyList()
    }

    private fun writeAll(sessions: List<ChatSessionRecord>) {
        val arr = JSONArray()
        for (session in sessions) {
            arr.put(encodeSession(session))
        }
        storageFile.parentFile?.mkdirs()
        storageFile.writeText(arr.toString())
    }

    private fun encodeSession(session: ChatSessionRecord): JSONObject {
        val entriesArr = JSONArray()
        for (entry in session.entries) {
            entriesArr.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("timestampMs", entry.timestampMs)
                    .put("summary", entry.summary)
                    .put("source", entry.source)
                    .put("isLocal", entry.isLocal)
                    .put("role", entry.role.name),
            )
        }
        return JSONObject()
            .put("id", session.id)
            .put("title", session.title)
            .put("createdAtMs", session.createdAtMs)
            .put("updatedAtMs", session.updatedAtMs)
            .put("entries", entriesArr)
    }

    private fun decodeSession(obj: JSONObject): ChatSessionRecord? {
        val id = obj.optString("id").trim()
        if (id.isEmpty()) return null
        val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
        val entries = buildList {
            for (j in 0 until entriesArr.length()) {
                val e = entriesArr.optJSONObject(j) ?: continue
                val roleName = e.optString("role", ChatRole.SYSTEM.name)
                val role = runCatching { ChatRole.valueOf(roleName) }.getOrDefault(ChatRole.SYSTEM)
                add(
                    ActionLogEntry(
                        id = e.optLong("id", (j + 1).toLong()),
                        timestampMs = e.optLong("timestampMs", 0L),
                        summary = e.optString("summary"),
                        source = e.optString("source", "System"),
                        isLocal = e.optBoolean("isLocal", true),
                        role = role,
                        isStreaming = false,
                    ),
                )
            }
        }
        return ChatSessionRecord(
            id = id,
            title = obj.optString("title", "Takeoff session"),
            createdAtMs = obj.optLong("createdAtMs", 0L),
            updatedAtMs = obj.optLong("updatedAtMs", 0L),
            entries = entries,
        )
    }

    companion object {
        private const val HISTORY_FILE_NAME = "takeoff_chat_history.json"
        private const val MAX_SESSIONS = 100

        fun deriveTitle(entries: List<ActionLogEntry>): String {
            val firstUser = entries.firstOrNull { it.role == ChatRole.USER && it.summary.isNotBlank() }?.summary
            val fallback = firstUser
                ?: entries.firstOrNull { it.role == ChatRole.MODEL && it.summary.isNotBlank() }?.summary
                ?: entries.firstOrNull { it.role == ChatRole.ACTION && it.summary.isNotBlank() }?.summary
                ?: "Takeoff session"
            return fallback.replace("\n", " ").trim().take(60)
        }
    }
}
