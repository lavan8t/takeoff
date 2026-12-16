package dev.takeoff.brain

import dev.takeoff.a11y.AgentRuntimeRegistry
import dev.takeoff.a11y.ChatRole
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveClientTest {
    @Test
    fun setupFrameDeclaresAllToolsEnglishHintsAndAudioModality() {
        val client = GeminiLiveClient(apiKeyProvider = { "test-key" })
        val root = JSONObject(client.buildSetupFrame(installedAppNames = listOf("Settings", "WhatsApp", "X")))
        val setup = root.getJSONObject("setup")

        assertEquals(GeminiLiveClient.MODEL_ID, setup.getString("model"))
        val genConfig = setup.getJSONObject("generationConfig")
        val modalities = genConfig.getJSONArray("responseModalities")
        assertEquals("AUDIO", modalities.getString(0))
        assertEquals("MEDIA_RESOLUTION_LOW", genConfig.getString("mediaResolution"))
        assertEquals("MINIMAL", genConfig.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        val vad = setup.getJSONObject("realtimeInputConfig")
            .getJSONObject("automaticActivityDetection")
        assertEquals(260, vad.getInt("silenceDurationMs"))
        assertEquals("START_SENSITIVITY_HIGH", vad.getString("startOfSpeechSensitivity"))
        assertEquals("END_SENSITIVITY_HIGH", vad.getString("endOfSpeechSensitivity"))
        assertTrue(setup.has("systemInstruction"))
        val sysText = setup.getJSONObject("systemInstruction")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
        assertTrue(sysText.contains("WhatsApp"))
        assertTrue(setup.has("outputAudioTranscription"))

        val langCodes = setup.getJSONObject("inputAudioTranscription").getJSONArray("languageCodes")
        assertEquals("en-US", langCodes.getString(0))

        val declarations = setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        val names = (0 until declarations.length()).map { declarations.getJSONObject(it).getString("name") }.toSet()
        assertTrue(
            names.containsAll(
                setOf(
                    "read_ui_tree",
                    "tap",
                    "tap_point",
                    "set_text",
                    "scroll",
                    "back",
                    "home",
                    "open_app",
                    "list_installed_apps",
                    "plan_with_decisions",
                    "wait_ms",
                    "done",
                ),
            ),
        )
    }

    @Test
    fun modelRegistryPrefersAvailableNonTranslateLiveAndReasoningModels() {
        val registry = ModelRegistry(apiKeyProvider = { "test" })
        assertTrue(registry.rankLiveModel("gemini-4-live") < registry.rankLiveModel("gemini-3.8-live"))
        assertTrue(registry.rankLiveModel("gemini-3.8-live") < registry.rankLiveModel("gemini-2.5-flash-native-audio-preview-12-2025"))
        assertTrue(registry.rankDecisionModel("gemini-4-hydrogen") < registry.rankDecisionModel("gemini-3.8-flash"))
        assertTrue(registry.rankDecisionModel("gemini-3.8-flash") < registry.rankDecisionModel("gemini-2.5-flash"))
    }

    @Test
    fun handleServerMessageDispatchesSetupToolCallTranscriptsAndInterrupt() {
        val client = GeminiLiveClient(apiKeyProvider = { "test-key" })
        var setupCalled = false
        var toolArgs = ""
        var toolId = ""
        var toolName = ""
        var audioChunk = ""
        var interrupted = false
        var userTranscript = ""
        var turnCompleted = false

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

            override fun onUserTranscript(text: String, finished: Boolean) {
                userTranscript += text
            }

            override fun onTurnComplete() {
                turnCompleted = true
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
            """{"serverContent":{"interrupted":true,"turnComplete":true,"inputTranscription":{"text":"Open Settings","finished":true},"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AAAA"}}]}}}""",
            callbacks,
        )
        assertTrue(interrupted)
        assertTrue(turnCompleted)
        assertEquals("Open Settings", userTranscript)
        assertEquals("AAAA", audioChunk)
    }

    @Test
    fun streamingTranscriptChunksMergeIntoSingleChatMessagePerTurn() {
        AgentRuntimeRegistry.clearLogs()
        AgentRuntimeRegistry.upsertStreamingTranscript(ChatRole.USER, "Open", "Voice")
        AgentRuntimeRegistry.upsertStreamingTranscript(ChatRole.USER, " Settings", "Voice")
        AgentRuntimeRegistry.upsertStreamingTranscript(ChatRole.USER, " please", "Voice", finished = true)

        val logsAfterUser = AgentRuntimeRegistry.actionLogs.value
        assertEquals(1, logsAfterUser.size)
        assertEquals(ChatRole.USER, logsAfterUser.first().role)
        assertEquals("Open Settings please", logsAfterUser.first().summary)
        assertFalse(logsAfterUser.first().isStreaming)
        assertEquals("Open Settings please", AgentRuntimeRegistry.liveUserTranscript.value)

        AgentRuntimeRegistry.upsertStreamingTranscript(ChatRole.MODEL, "Opening", "LiveAPI")
        AgentRuntimeRegistry.upsertStreamingTranscript(ChatRole.MODEL, " Settings", "LiveAPI", finished = true)

        val logsAfterModel = AgentRuntimeRegistry.actionLogs.value
        assertEquals(2, logsAfterModel.size)
        assertEquals(ChatRole.MODEL, logsAfterModel.last().role)
        assertEquals("Opening Settings", logsAfterModel.last().summary)
        AgentRuntimeRegistry.clearLogs()
    }
}
