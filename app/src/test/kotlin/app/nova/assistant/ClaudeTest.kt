package app.nova.assistant

import app.nova.assistant.online.Claude
import app.nova.core.Lang
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetSocketAddress

/** The optional Claude feature against a stand-in server: what is sent, and how each kind of answer is handled. */
@RunWith(RobolectricTestRunner::class)
class ClaudeTest {
    private var status = 200
    private var answer = ""
    private var sent = JSONObject()
    private var headers = emptyMap<String, String>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { call ->
            sent = JSONObject(call.requestBody.readBytes().decodeToString())
            headers = call.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }
            val body = answer.toByteArray()
            call.responseHeaders.add("content-type", "application/json")
            call.sendResponseHeaders(status, body.size.toLong())
            call.responseBody.use { it.write(body) }
        }
        start()
    }

    @After fun stop() = server.stop(0)

    private fun message(text: String, stop: String = "end_turn") = JSONObject(
        """{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-6","stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":5}}""",
    ).put("stop_reason", stop).put("content", org.json.JSONArray().put(JSONObject().put("type", "text").put("text", text))).toString()

    private fun ask(question: String = "make it dark and quiet") = runBlocking {
        Claude("test-key", "http://127.0.0.1:${server.address.port}").ask(question, listOf(Claude.Exchange("hi", "Hi!")), Lang.EN)
    }

    @Test
    fun commandsAndReplyComeBack() {
        answer = message("""{"reply":"Dimming and muting.","commands":["set brightness to 5","mute"]}""")
        assertEquals(Claude.Result.Ok("Dimming and muting.", listOf("set brightness to 5", "mute")), ask())
        assertEquals("claude-opus-5-6", sent.getString("model"))
        assertEquals("low", sent.getJSONObject("output_config").getString("effort"))
        assertEquals("json_schema", sent.getJSONObject("output_config").getJSONObject("format").getString("type"))
        assertEquals("default", sent.getString("fallbacks"))
        assertTrue(headers.getValue("anthropic-beta"), headers.getValue("anthropic-beta").contains("server-side-fallback-2026-07-01"))
        assertEquals("Bearer test-key", headers["authorization"])
        assertEquals(3, sent.getJSONArray("messages").length())
        assertFalse(sent.has("temperature"))
    }

    @Test
    fun anythingElseIsHandledWithoutActing() {
        answer = message("", "refusal")
        assertEquals(Claude.Result.Declined, ask())
        answer = message("""{"reply":"Cut o""", "max_tokens")
        assertEquals(Claude.Result.Unavailable, ask())
        answer = message("""{"reply":"x","commands":["mute"]}""", "schema_enforcement_failed")
        assertEquals("Must not act on an answer that failed its format check", Claude.Result.Unavailable, ask())
        status = 401
        answer = """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""
        assertEquals(Claude.Result.BadKey, ask())
    }
}
