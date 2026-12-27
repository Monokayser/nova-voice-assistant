package app.nova.core

import java.text.Normalizer

/** Finds the contact or app someone meant, allowing for misheard and oddly spaced names. */
object Matcher {
    data class Scored<T>(val item: T, val score: Double)

    private val marks = Regex("\\p{M}+")
    private val junk = Regex("[^\\p{L}\\p{M}\\p{N} ]+")
    private val spaces = Regex("\\s+")

    fun key(name: String): String {
        val nfc = Normalizer.normalize(name, Normalizer.Form.NFC).replace("\u200D", "").replace("\u200C", "")
        // Accents only matter for Latin names; Bangla vowel signs are also marks and must stay.
        val plain = if (nfc.any { it in '\u0980'..'\u09FF' }) nfc
        else Normalizer.normalize(nfc, Normalizer.Form.NFD).replace(marks, "")
        return plain.lowercase().replace(junk, " ").replace(spaces, " ").trim()
    }

    /** Consonant outline of a Latin name, so "Raheem" and "Rahim" meet in the middle. */
    fun sound(name: String): String {
        val s = key(name).replace(" ", "")
            .replace("ph", "f").replace("bh", "b").replace("kh", "k").replace("gh", "g")
            .replace("dh", "d").replace("th", "t").replace("ch", "c").replace("sh", "s")
            .replace("ck", "k").replace("q", "k").replace("z", "j").replace("w", "v")
        if (s.isEmpty()) return s
        val out = StringBuilder().append(if (s[0] in "aeiouy") 'a' else s[0])
        for (c in s.drop(1)) if (c !in "aeiouyh" && c != out.last()) out.append(c)
        return out.toString()
    }

    fun score(heard: String, name: String): Double {
        if (Translit.isBangla(heard) != Translit.isBangla(name)) {
            val rough = if (Translit.isBangla(heard)) score(Translit.latin(heard), name) else score(heard, Translit.latin(name))
            return maxOf(rough, spelled(heard, name))
        }
        val a = key(heard)
        val b = key(name)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val joinedA = a.replace(" ", "")
        val joinedB = b.replace(" ", "")
        if (joinedA == joinedB) return 0.98
        val wordsB = b.split(' ')
        if (a in wordsB) return if (wordsB.first() == a) 0.94 else 0.9
        if (a.split(' ').all { it in wordsB }) return 0.92
        if (joinedB.startsWith(joinedA) && joinedA.length >= 3) return 0.88
        var best = similarity(joinedA, joinedB)
        if (' ' !in a) for (w in wordsB) if (w.length >= 3) best = maxOf(best, similarity(a, w) * 0.95)
        val soundA = sound(heard)
        if (soundA.length >= 2 && (soundA == sound(name) || wordsB.any { sound(it) == soundA })) best = maxOf(best, 0.8)
        return best
    }

    /** The same name written in the two alphabets. */
    private fun spelled(heard: String, name: String): Double {
        val said = key(heard).split(' ').filter { it.isNotEmpty() }
        val saved = key(name).split(' ').filter { it.isNotEmpty() }
        fun same(a: String, b: String) = if (Translit.isBangla(a)) Translit.spells(a, b) else Translit.spells(b, a)
        if (said.isEmpty() || !said.all { word -> saved.any { same(word, it) } }) return 0.0
        return if (!same(said.first(), saved.first())) 0.9 else if (said.size == saved.size) 0.98 else 0.94
    }

    private fun similarity(a: String, b: String): Double {
        val previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var corner = previous[0]
            previous[0] = i
            for (j in 1..b.length) {
                val up = previous[j]
                previous[j] = minOf(up + 1, previous[j - 1] + 1, corner + if (a[i - 1] == b[j - 1]) 0 else 1)
                corner = up
            }
        }
        return 1.0 - previous[b.length].toDouble() / maxOf(a.length, b.length)
    }

    /** Best matches first; only entries at or above [threshold]. */
    fun <T> rank(heard: String, items: Iterable<T>, threshold: Double = 0.72, name: (T) -> String): List<Scored<T>> =
        items.map { Scored(it, score(heard, name(it))) }
            .filter { it.score >= threshold }
            .sortedWith(compareByDescending<Scored<T>> { it.score }.thenBy { name(it.item).length })
}
