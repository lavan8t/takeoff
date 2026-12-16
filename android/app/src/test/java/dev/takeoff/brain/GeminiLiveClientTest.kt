package dev.takeoff.brain

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveClientTest {
    @Test
    fun setupFrameDeclaresAllToolsAndAudioModality() {
        val client = GeminiLiveClient(apiKeyProvider = { "test-key" })
        val root = JSONObject(client.buildSetupFrame())
        val setup = root.getJSONObject("setup")

        assertEquals(GeminiLiveClient.MODEL_ID, setup.getString("model"))
        val modalities = setup.getJSONObject("generationConfig").getJSONArray("responseModalities")
        assertEquals("AUDIO", modalities.getString(0))
        assertTrue(setup.has("systemInstruction"))
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))

        val declarations = setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        val names = (0 until declarations.length()).map { declarations.getJSONObject(it).getString("name") }.toSet()
        assertTrue(names.containsAll(setOf("read_ui_tree", "tap", "set_text", "scroll", "back", "home", "open_app", "wait_ms", "done")))
    }

    @Test
    fun handleServerMessageDispatchesSetupToolCallAudioAndInterrupt() {
        val client = GeminiLiveClient(apiKeyProvider = { "test-key" })
        var setupCalled = false
        var toolArgs = ""
        var toolId = ""
        var toolName = ""
        var audioChunk = ""
        var interrupted = false

        val callbacks = object : GeminiLiveCallbacks {
            override fun onSetupComplete() {
                setupCalled = true
            }

            override fun onToolCall(id: String, name: String, argsJson: String) {
                toolId = id
                toolName = name
                toolArgs = argsJson
            }

            override fun onAudioOutput(base64Pcm24k: String) {
                audioChunk = base64Pcm24k
            }

            override fun onInterrupted() {
                interrupted = true
            }
        }

        client.handleServerMessage("""{"setupComplete":{}}""", callbacks)
        assertTrue(setupCalled)
        assertEquals(LiveSessionState.ACTIVE, client.state.value)

        client.handleServerMessage(
            """{"toolCall":{"functionCalls":[{"id":"call_42","name":"tap","args":{"ref":7}}]}}""",
            callbacks,
        )
        assertEquals("call_42", toolId)
        assertEquals("tap", toolName)
        assertEquals(7, JSONObject(toolArgs).getInt("ref"))

        client.handleServerMessage(
            """{"serverContent":{"interrupted":true,"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AAAA"}}]}}}""",
            callbacks,
        )
        assertTrue(interrupted)
        assertEquals("AAAA", audioChunk)
    }
}
