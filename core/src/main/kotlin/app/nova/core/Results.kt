package app.nova.core

/** Finds the song or video that was asked for in a list of search results on the screen. */
object Results {
    /** One thing on the screen that can be pressed: its words, and how far down it is from 0 to 1. */
    data class Line(val text: String, val top: Float)

    private val advert = Regex("\\bsponsored\\b|^ad\\b|\\bad ·|স্পনসর|বিজ্ঞাপন", RegexOption.IGNORE_CASE)
    private val length = Regex("\\d\\s*(?:hours?|hrs?|minutes?|mins?|seconds?|secs?|ঘণ্টা|মিনিট|সেকেন্ড)\\b?|\\d:\\d\\d", RegexOption.IGNORE_CASE)

    /** The search box and the row of filters live above this. */
    private const val HEADER = 0.12f

    /**
     * The position in [lines] of the best result for [query], or null.
     * [timed] is for lists where every result says how long it is, which tells videos from suggestions.
     */
    fun best(query: String, lines: List<Line>, timed: Boolean): Int? {
        val words = Matcher.key(query).split(' ').filter { it.isNotEmpty() }.toSet()
        val fit = lines.withIndex().filter { (_, l) -> l.top >= HEADER && !advert.containsMatchIn(l.text) && (!timed || length.containsMatchIn(l.text)) }
        fun share(l: Line) = Matcher.key(l.text).split(' ').toSet().let { said -> words.count { it in said } }.toDouble() / words.size.coerceAtLeast(1)
        val named = fit.filter { share(it.value) >= 0.5 }.sortedWith(compareByDescending<IndexedValue<Line>> { share(it.value) }.thenBy { it.value.top })
        // A title in another alphabet shares no words, but the first result is still the app's own best answer.
        return (named.firstOrNull() ?: if (timed) fit.minByOrNull { it.value.top } else null)?.index
    }
}
