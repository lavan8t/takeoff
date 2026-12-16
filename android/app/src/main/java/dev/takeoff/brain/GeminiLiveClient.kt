package dev.takeoff.brain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject

enum class LiveSessionState {
    IDLE,
    CONNECTING,
    ACTIVE,
    ERROR,
}

class GeminiLiveClient(
    private val apiKeyProvider: () -> String,
    private val client: OkHttpClient = OkHttpClient(),
) {
    private val _state = MutableStateFlow(LiveSessionState.IDLE)
    val state: StateFlow<LiveSessionState> = _state.asStateFlow()

    private var socket: WebSocket? = null

    fun connect(onToolCall: (name: String, argsJson: String) -> Unit) {
        val key = apiKeyProvider().trim()
        if (key.isEmpty()) {
            _state.value = LiveSessionState.ERROR
            return
        }
        _state.value = LiveSessionState.CONNECTING
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$key"
        val request = Request.Builder().url(url).build()

        socket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _state.value = LiveSessionState.ACTIVE
                    webSocket.send(buildSetupFrame())
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    parseToolCalls(text, onToolCall)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    parseToolCalls(bytes.utf8(), onToolCall)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _state.value = LiveSessionState.ERROR
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _state.value = LiveSessionState.IDLE
                }
            },
        )
    }

    fun sendPcmAudioChunk(base64Pcm16k: String) {
        val frame = JSONObject().apply {
            put(
                "realtimeInput",
                JSONObject().put(
                    "mediaChunks",
                    JSONArray().put(
                        JSONObject()
                            .put("mimeType", "audio/pcm;rate=16000")
                            .put("data", base64Pcm16k)
                    )
                )
            )
        }
        socket?.send(frame.toString())
    }

    fun disconnect() {
        socket?.close(1000, "User stopped")
        socket = null
        _state.value = LiveSessionState.IDLE
    }

    private fun buildSetupFrame(): String {
        val declarations = JSONArray()
            .put(JSONObject().put("name", "read_ui_tree").put("description", "Read top actionable UI nodes"))
            .put(JSONObject().put("name", "tap").put("description", "Tap UI node ref"))
            .put(JSONObject().put("name", "set_text").put("description", "Set text on editable ref"))
            .put(JSONObject().put("name", "scroll").put("description", "Scroll viewport"))
            .put(JSONObject().put("name", "done").put("description", "Finish current task"))

        return JSONObject().apply {
            put(
                "setup",
                JSONObject()
                    .put("model", "models/gemini-2.5-flash-native-audio-preview-12-2025")
                    .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
            )
        }.toString()
    }

    private fun parseToolCalls(raw: String, onToolCall: (String, String) -> Unit) {
        runCatching {
            val root = JSONObject(raw)
            val calls = root.optJSONObject("toolCall")?.optJSONArray("functionCalls") ?: return
            for (i in 0 until calls.length()) {
                val fn = calls.getJSONObject(i)
                onToolCall(fn.optString("name"), fn.optJSONObject("args")?.toString() ?: "{}")
            }
        }
    }
}
