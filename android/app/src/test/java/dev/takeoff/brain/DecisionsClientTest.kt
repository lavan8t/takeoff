package dev.takeoff.brain

import dev.takeoff.shared.tree.UiBounds
import dev.takeoff.shared.tree.UiNode
import dev.takeoff.shared.tree.UiTreeSnapshot
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DecisionsClientTest {
    private val sampleSnapshot = UiTreeSnapshot(
        packageName = "com.whatsapp",
        windowTitle = "WhatsApp",
        nodes = listOf(
            UiNode(
                ref = 1,
                role = "ImageButton",
                label = "Search",
                bounds = UiBounds(880, 90, 960, 170),
                clickable = true,
            ),
        ),
        timestampMs = 1_000L,
    )

    @Test
    fun unavailableModelIsCachedAndNotRetriedOnSubsequentCalls() = runBlocking {
        val hitModels = mutableListOf<String>()
        var lastRequestBody = ""

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val model = path.substringAfter("/models/").substringBefore(":")
                hitModels += model

                val buf = Buffer()
                req.body?.writeTo(buf)
                lastRequestBody = buf.readUtf8()

                val isDeadModel = model == "dead-model"
                val code = if (isDeadModel) 404 else 200
                val payload = if (isDeadModel) {
                    """{"error":{"code":404,"message":"not found"}}"""
                } else {
                    """{"candidates":[{"content":{"parts":[{"text":"{\"observation\":\"chat list\",\"wrong_screen\":false,\"recommended_tool\":\"tap\",\"ref\":1,\"reason\":\"tap search\"}"}]}}]}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_2)
                    .code(code)
                    .message(if (code == 200) "OK" else "Not Found")
                    .body(payload.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = DecisionsClient(
            apiKeyProvider = { "test-key" },
            modelCandidatesProvider = { listOf("dead-model", "gemini-2.5-flash") },
            client = mockClient,
        )

        val first = client.analyzeScreenAndPlan(
            goal = "Search WhatsApp",
            snapshot = sampleSnapshot,
            screenshotBase64 = "AAAA",
        )
        assertNotNull(first)
        assertEquals("gemini-2.5-flash", first?.modelUsed)
        assertEquals(listOf("dead-model", "gemini-2.5-flash"), hitModels)

        val genCfg = JSONObject(lastRequestBody).getJSONObject("generationConfig")
        assertEquals("MEDIA_RESOLUTION_LOW", genCfg.getString("mediaResolution"))
        assertEquals(0, genCfg.getJSONObject("thinkingConfig").getInt("thinkingBudget"))

        hitModels.clear()
        val second = client.analyzeScreenAndPlan(
            goal = "Search WhatsApp again",
            snapshot = sampleSnapshot,
            screenshotBase64 = "AAAA",
        )
        assertNotNull(second)
        assertEquals(listOf("gemini-2.5-flash"), hitModels)
    }
}
