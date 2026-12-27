package app.nova.core

/** Rough Bangla-to-Latin spelling, so "রহিম" can find a contact saved as "Rahim". */
object Translit {
    private val letters = mapOf(
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u", 'ঋ' to "ri", 'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou",
        'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u", 'ূ' to "u", 'ৃ' to "ri", 'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou",
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng", 'চ' to "ch", 'ছ' to "s", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n",
        'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh", 'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n",
        'প' to "p", 'ফ' to "f", 'ব' to "b", 'ভ' to "bh", 'ম' to "m", 'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
        'স' to "s", 'হ' to "h", 'ৎ' to "t", 'ং' to "ng", 'ঃ' to "", 'ঁ' to "", '্' to "",
    )

    /** Loan words whose English spelling cannot be worked out from the sound. */
    private val known = mapOf(
        "ইউটিউব" to "youtube", "ফেসবুক" to "facebook", "মেসেঞ্জার" to "messenger", "ম্যাসেঞ্জার" to "messenger",
        "হোয়াটসঅ্যাপ" to "whatsapp", "হোয়াটসএপ" to "whatsapp", "ইনস্টাগ্রাম" to "instagram", "ইন্সটাগ্রাম" to "instagram",
        "টিকটক" to "tiktok", "ক্রোম" to "chrome", "গুগল" to "google", "জিমেইল" to "gmail", "ক্যামেরা" to "camera",
        "গ্যালারি" to "gallery", "ক্যালকুলেটর" to "calculator", "ক্যালেন্ডার" to "calendar", "ম্যাপ" to "maps", "ম্যাপস" to "maps",
        "গুগল ম্যাপ" to "google maps", "প্লে স্টোর" to "play store", "সেটিংস" to "settings", "ঘড়ি" to "clock", "মেসেজ" to "messages",
        "বিকাশ" to "bkash", "নগদ" to "nagad", "উবার" to "uber", "পাঠাও" to "pathao", "স্পটিফাই" to "spotify", "টেলিগ্রাম" to "telegram",
        "ইমো" to "imo", "ফোন" to "phone", "কন্টাক্ট" to "contacts", "ফাইল" to "files", "ব্রাউজার" to "browser",
        "মা" to "ma", "আম্মু" to "ammu", "আম্মা" to "amma", "বাবা" to "baba", "আব্বু" to "abbu", "আব্বা" to "abba",
    ).mapKeys { Text.clean(it.key) }

    fun isBangla(text: String) = text.any { it in '\u0980'..'\u09FF' }

    fun latin(text: String): String {
        val clean = Text.clean(text)
        known[clean]?.let { return it }
        return clean.split(' ').joinToString(" ") { word ->
            known[word] ?: buildString {
                // After clean-up য় ড় ঢ় are a letter plus a dot below it.
                var i = 0
                while (i < word.length) {
                    val dotted = word.getOrNull(i + 1) == '\u09BC'
                    append(if (dotted) (if (word[i] == 'য') "y" else "r") else letters[word[i]] ?: word[i].toString())
                    i += if (dotted) 2 else 1
                }
            }
        }
    }

    private val consonants = mapOf(
        'ক' to "k|c|q", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh|g", 'ঙ' to "ng", 'চ' to "ch|c", 'ছ' to "chh|ch|s", 'জ' to "j|z", 'ঝ' to "jh|j", 'ঞ' to "n",
        'ট' to "t", 'ঠ' to "th|t", 'ড' to "d", 'ঢ' to "dh|d", 'ণ' to "n", 'ত' to "th|t", 'থ' to "th|t", 'দ' to "d", 'ধ' to "dh|d", 'ন' to "n",
        'প' to "p", 'ফ' to "ph|f", 'ব' to "b|v|w", 'ভ' to "bh|v|b", 'ম' to "m", 'য' to "j|y|z", 'র' to "r", 'ল' to "l", 'শ' to "sh|s", 'ষ' to "sh|s",
        'স' to "sh|s", 'হ' to "h",
    )
    private val vowels = mapOf(
        'অ' to "[oa]", 'আ' to "a+", 'ই' to "(?:ee|i|e|y)", 'ঈ' to "(?:ee|i|e|y)", 'উ' to "(?:oo|ou|u|o)", 'ঊ' to "(?:oo|ou|u|o)", 'ঋ' to "r[iu]", 'এ' to "(?:ai|ei|ay|e|a|i)",
        'ঐ' to "[oa]i", 'ও' to "(?:o|w)", 'ঔ' to "[oa]u", 'া' to "a+", 'ি' to "(?:ee|i|e|y)", 'ী' to "(?:ee|i|e|y)", 'ু' to "(?:oo|ou|u|o)", 'ূ' to "(?:oo|ou|u|o)",
        'ৃ' to "r[iu]", 'ে' to "(?:ai|ei|ay|e|a|i)", 'ৈ' to "[oa]i", 'ো' to "(?:o|u)", 'ৌ' to "[oa]u", 'ৎ' to "t", 'ং' to "n?g?", 'ঃ' to "h?", 'ঁ' to "n?",
    )

    /**
     * Whether [latin] is a way of writing the single Bangla word [bangla]. Bangla leaves the short vowel
     * between consonants unwritten, so রহিম can be Rahim or Rohim but not Rahman.
     */
    fun spells(bangla: String, latin: String): Boolean {
        val word = Text.clean(bangla)
        val pattern = StringBuilder()
        var i = 0
        while (i < word.length) {
            val letter = word[i]
            val dotted = word.getOrNull(i + 1) == '\u09BC'
            val sound = if (dotted) (if (letter == 'য') "y|i" else "r|d") else consonants[letter]
            i += if (dotted) 2 else 1
            if (sound == null) {
                pattern.append(vowels[letter] ?: return false)
                continue
            }
            val next = word.getOrNull(i)
            when {
                // Joined letters: a doubled consonant is often written once, and য-ফলা or ব-ফলা often not at all.
                next == '্' -> {
                    i++
                    val joined = word.getOrNull(i)
                    if (joined == letter) pattern.append("(?:$sound)?")
                    else {
                        pattern.append("(?:$sound)")
                        if (joined == 'য' || joined == 'ব') {
                            pattern.append("(?:y|w|b|a)?")
                            i++
                            if (word.getOrNull(i) !in vowels) pattern.append("[oa]?")
                        }
                    }
                }
                next in vowels -> pattern.append("(?:$sound)+")
                else -> pattern.append("(?:$sound)+[oa]?")
            }
        }
        return pattern.isNotEmpty() && Regex(pattern.toString()).matches(latin.lowercase())
    }
}
