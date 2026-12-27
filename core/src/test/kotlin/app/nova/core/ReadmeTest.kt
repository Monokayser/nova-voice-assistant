package app.nova.core

import app.nova.core.Command.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

/** The README promises these, so they have to work exactly as written there. */
class ReadmeTest {
    private val english = English({ NOW })
    private fun kind(said: String) = english.parse(said)::class.simpleName

    @Test
    fun everyExampleIsUnderstood() {
        val examples = mapOf(
            "Call Mum" to "Call", "Text Rahim I'm on my way" to "SendMessage", "Send a WhatsApp message to Sara" to "SendMessage",
            "Set an alarm for 6:30 every weekday" to "SetAlarm", "Remind me to pay rent tomorrow at 9" to "Remind",
            "Turn on the torch" to "Flashlight", "Volume 40" to "Volume", "Silent mode" to "Ringer", "Open the camera" to "Camera",
            "Play lofi on YouTube" to "Play", "Next song" to "Media", "Take me to the airport" to "Navigate",
            "Will it rain tomorrow?" to "Weather", "Who was Begum Rokeya?" to "Ask", "What's on my calendar?" to "ReadAgenda", "Take a note" to "AddNote",
        )
        assertEquals(examples, examples.mapValues { kind(it.key) })
        assertEquals(SetAlarm(LocalTime.of(7, 0)), Bangla({ NOW }).parse("সকাল ৭টায় অ্যালার্ম দাও"))
    }
}
