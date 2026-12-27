package app.nova.assistant.online

import app.nova.core.Lang
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Optional: answers open questions and untangles unusual requests, using the owner's own API key. */
class Claude(private val key: String, private val server: String? = null) {
    sealed interface Result {
        /** [commands] are plain sentences that go back through the app's own parser and safety checks. */
        data class Ok(val reply: String, val commands: List<String>) : Result
        data object BadKey : Result
        data object Busy : Result
        data object Unavailable : Result
        data object Declined : Result
    }

    data class Exchange(val you: String, val nova: String)

    suspend fun ask(question: String, history: List<Exchange>, lang: Lang): Result = withContext(Dispatchers.IO) {
        try {
            val client = AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofSeconds(40)).maxRetries(1).apply { server?.let(::baseUrl) }.build()
            val request = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(16_000L)
                .system(INSTRUCTIONS)
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).format(format).build())
            for (turn in history.takeLast(4)) {
                request.addUserMessage(turn.you)
                request.addAssistantMessage(JSONObject().put("reply", turn.nova).put("commands", org.json.JSONArray()).toString())
            }
            val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", java.util.Locale.ENGLISH))
            val language = if (lang == Lang.BN) "Bangla" else "English"
            request.addUserMessage("[Now: $time. Reply in $language.]\n$question")

            val message = try { client.beta().messages().create(request.build()) } finally { client.close() }
            when (message.stopReason().orElse(null)) {
                BetaStopReason.REFUSAL -> Result.Declined
                BetaStopReason.END_TURN -> {
                    val text = message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
                    val json = JSONObject(text)
                    val commands = json.getJSONArray("commands")
                    Result.Ok(json.getString("reply"), List(commands.length()) { commands.getString(it) }.take(5))
                }
                // Cut off, or did not match the format: nothing in it is safe to act on.
                else -> Result.Unavailable
            }
        } catch (_: UnauthorizedException) {
            Result.BadKey
        } catch (_: PermissionDeniedException) {
            Result.BadKey
        } catch (_: RateLimitException) {
            Result.Busy
        } catch (_: AnthropicServiceException) {
            Result.Unavailable
        } catch (_: AnthropicIoException) {
            Result.Unavailable
        } catch (_: org.json.JSONException) {
            Result.Unavailable
        }
    }

    private companion object {
        const val MODEL = "claude-opus-5-6"

        val format: BetaJsonOutputFormat = BetaJsonOutputFormat.builder().schema(
            BetaJsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty(
                    "properties",
                    JsonValue.from(
                        mapOf(
                            "reply" to mapOf("type" to "string"),
                            "commands" to mapOf("type" to "array", "items" to mapOf("type" to "string")),
                        ),
                    ),
                )
                .putAdditionalProperty("required", JsonValue.from(listOf("reply", "commands")))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build(),
        ).build()

        val INSTRUCTIONS = """
            You are Nova, a voice assistant on someone's Android phone. Your reply is read aloud, so answer in one to three short plain sentences with no lists, links or markdown.

            The phone has already tried its built-in commands and did not recognise this request. If the person wants something done on the phone, put it in "commands" as English sentences in the forms below, in order, and make "reply" a few words saying what you are doing. If they asked a question, answer it in "reply" and leave "commands" empty. If neither fits, say briefly what you need to know.

            Command forms:
            call NAME | send a message to NAME saying TEXT | send a whatsapp message to NAME saying TEXT | open APP | go to SITE.com
            set an alarm for 7:30 am | set a timer for 10 minutes | remind me to TASK tomorrow at 9 am | take a note TEXT
            turn on the flashlight | set volume to 40 | volume up | set brightness to 70 | mute | silent mode | turn on do not disturb
            play SONG on youtube | play SONG on spotify | pause the music | next song | navigate to PLACE | find PLACE near me
            what's the weather in CITY | search for TEXT | take a photo | what's on my calendar tomorrow | open wifi settings

            The speech recogniser makes mistakes, so consider what the words sound like. You cannot see the screen, messages or live news. Say so if asked, and never claim something happened that is not in "commands".
        """.trimIndent()
    }
}
