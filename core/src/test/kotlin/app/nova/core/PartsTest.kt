package app.nova.core

import org.junit.Assert.*
import org.junit.Assert.assertTrue
import org.junit.Test

class PartsTest {
    @Test fun numbers() {
        assertEquals("25", Numbers.digitize("twenty five"))
        assertEquals("7 30", Numbers.digitize("seven thirty"))
        assertEquals("150", Numbers.digitize("one hundred and fifty"))
        assertEquals("2026", Numbers.digitize("two thousand twenty six"))
        assertEquals("3.5", Numbers.digitize("three point five"))
        assertEquals("buy 2 eggs", Numbers.digitize("buy two eggs"))
        assertEquals("a cat and a dog", Numbers.digitize("a cat and a dog"))
        assertEquals("100 people", Numbers.digitize("a hundred people"))
    }

    @Test fun maths() {
        assertEquals(20.0, Maths.evaluate("2 plus 3 times 6")!!, 0.0)
        assertEquals(9.0, Maths.evaluate("square root of 81")!!, 0.0)
        assertEquals(1024.0, Maths.evaluate("2 to the power of 10")!!, 0.0)
        assertEquals(1500.0, Maths.evaluate("what is 1,000 + 500")!!, 0.0)
        assertNull(Maths.evaluate("what is love"))
        assertNull(Maths.evaluate("42"))
    }

    @Test fun names() {
        val contacts = listOf("Rahim Uddin", "Karim Ahmed", "Mum", "Rahima Begum", "John Smith")
        fun best(heard: String) = Matcher.rank(heard, contacts) { it }.firstOrNull()?.item
        assertEquals("Rahim Uddin", best("rahim"))
        assertEquals("Rahim Uddin", best("raheem uddin"))
        assertEquals("Karim Ahmed", best("kareem"))
        assertEquals("Mum", best("mum"))
        assertEquals("John Smith", best("jon smith"))
        assertNull(best("elizabeth"))
        val apps = listOf("YouTube", "WhatsApp", "Facebook", "YouTube Music", "Google Maps", "Messenger")
        fun app(heard: String) = Matcher.rank(heard, apps) { it }.firstOrNull()?.item
        assertEquals("YouTube", app("you tube"))
        assertEquals("WhatsApp", app("what's app"))
        assertEquals("Facebook", app("face book"))
        assertEquals("Google Maps", app("maps"))
        assertNull(app("calculator"))
        assertEquals("YouTube", app("ইউটিউব"))
        assertEquals("Facebook", app("ফেসবুক"))
        assertEquals("Rahim Uddin", best("রহিম"))
        assertEquals("Karim Ahmed", best("করিম"))
    }

    @Test fun routes() {
        val base = SpeechSetup(Lang.EN, online = true, offlineOnly = false, phoneAvailable = true, offlinePackInstalled = false)
        assertEquals(listOf(Engine.PHONE, Engine.BUILT_IN), speechRoute(base))
        assertEquals(listOf(Engine.BUILT_IN), speechRoute(base.copy(online = false)))
        assertEquals(listOf(Engine.BUILT_IN), speechRoute(base.copy(offlineOnly = true)))
        assertEquals(listOf(Engine.PHONE_OFFLINE, Engine.BUILT_IN), speechRoute(base.copy(online = false, offlinePackInstalled = true)))
        assertEquals(emptyList<Engine>(), speechRoute(base.copy(lang = Lang.BN, online = false)))
        assertFalse("offline only must never reach the network engine",
            Engine.PHONE in speechRoute(base.copy(offlineOnly = true, lang = Lang.BN)))
    }

    @Test fun gateOpensForSpeechOnly() {
        val gate = SpeechGate(hangoverChunks = 3)
        assertFalse((1..50).any { gate.accept(40.0) })
        assertTrue(gate.accept(900.0))
        assertTrue(gate.accept(40.0))
        repeat(3) { gate.accept(40.0) }
        assertFalse(gate.accept(40.0))
    }

    @Test fun privateCommandsNeedUnlock() {
        assertTrue(Command.Call("mum").needsUnlock)
        assertTrue(Command.ReadNotifications.needsUnlock)
        assertTrue(Command.Several(listOf(Command.TellTime, Command.ReadNotes)).needsUnlock)
        assertFalse(Command.Flashlight(true).needsUnlock)
    }

    @Test
    fun namesMatchAcrossAlphabets() {
        for ((bangla, latin) in listOf(
            "রহিম" to "Rahim", "রহিম" to "Rohim", "করিম" to "Karim", "সুমন" to "Suman", "ফাতেমা" to "Fatema", "ফাতেমা" to "Fatima", "আব্দুল" to "Abdul",
            "শামীম" to "Shamim", "মোহাম্মদ" to "Mohammad", "হাসান" to "Hasan", "হোসেন" to "Hossen", "হোসেন" to "Hossain", "হোসেন" to "Hussain", "রিমা" to "Rima", "জাহিদ" to "Zahid", "আয়েশা" to "Ayesha",
            "নুসরাত" to "Nusrat", "তানভীর" to "Tanvir", "সালমা" to "Salma", "ইমরান" to "Imran", "আম্মু" to "Ammu",
        )) assertTrue("$bangla = $latin", Matcher.score(bangla, "$latin Khan") >= 0.85 && Matcher.score(latin, "$bangla খান") >= 0.85)
        // Alike but different people: never confident enough to act without asking.
        for ((bangla, latin) in listOf("রহিম" to "Rahman", "রিমা" to "Rumi", "করিম" to "Kamrul", "সুমন" to "Simin", "হাসান" to "Hossain"))
            assertTrue("$bangla is not $latin", Matcher.score(bangla, latin) < 0.85)
    }

    @Test fun picksTheRightSearchResult() {
        val youtube = listOf(
            Results.Line("despacito", 0.05f), Results.Line("despacito lyrics", 0.14f),
            Results.Line("Sponsored - Learn guitar in 5 minutes - Play video", 0.2f),
            Results.Line("Top 10 songs - 12 minutes - 4M views - play video", 0.3f),
            Results.Line("Luis Fonsi - Despacito ft. Daddy Yankee - 4 minutes, 42 seconds - 8B views - play video", 0.6f),
            Results.Line("Despacito cover - 3 minutes - play video", 0.9f),
        )
        assertEquals(4, Results.best("despacito", youtube, timed = true))
        assertEquals("Another alphabet: the first real video", 3, Results.best("রবীন্দ্রসংগীত", youtube, timed = true))
        val spotify = listOf(Results.Line("shape of you", 0.06f), Results.Line("Songs", 0.15f), Results.Line("Shape of You", 0.25f), Results.Line("Song • Ed Sheeran", 0.27f))
        assertEquals(2, Results.best("shape of you by ed sheeran", spotify, timed = false))
        assertNull(Results.best("shape of you", spotify.take(2), timed = false))
    }
}
