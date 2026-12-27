package app.nova.assistant.online

import app.nova.core.Day
import app.nova.core.Lang
import app.nova.core.Translit
import org.json.JSONObject
import kotlin.math.roundToInt

/** Free, key-less sources: Open-Meteo for weather, Wikipedia for facts. */
object Lookup {
    data class Place(val name: String, val latitude: Double, val longitude: Double)

    suspend fun place(name: String): Place? {
        suspend fun search(query: String) = Web.json("https://geocoding-api.open-meteo.com/v1/search?count=1&format=json&$query")
            ?.optJSONArray("results")?.optJSONObject(0)
        // Bangla names are only found when the language is given; failing that, try the English spelling.
        val found = (if (Translit.isBangla(name)) search("language=bn&name=${Web.encode(name)}") ?: search("name=${Web.encode(Translit.latin(name))}")
        else search("name=${Web.encode(name)}")) ?: return null
        return Place(found.getString("name"), found.getDouble("latitude"), found.getDouble("longitude"))
    }

    /** [code] is the World Meteorological Organization's number for the sky. */
    data class Forecast(val text: String, val degrees: Int, val code: Int)

    suspend fun weather(place: Place, day: Day, lang: Lang, fahrenheit: Boolean = false): Forecast? {
        val json = Web.json(
            "https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}" +
                "&current=temperature_2m,apparent_temperature,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=2&timezone=auto" + if (fahrenheit) "&temperature_unit=fahrenheit" else "",
        ) ?: return null
        return runCatching {
            val daily = json.getJSONObject("daily")
            val current = json.getJSONObject("current")
            val today = day == Day.TODAY
            Forecast(
                describe(json, place.name, day, lang),
                (if (today) current.getDouble("temperature_2m") else daily.getJSONArray("temperature_2m_max").getDouble(1)).roundToInt(),
                if (today) current.getInt("weather_code") else daily.getJSONArray("weather_code").getInt(1),
            )
        }.getOrNull()
    }

    fun describe(json: JSONObject, where: String, day: Day, lang: Lang): String {
        val daily = json.getJSONObject("daily")
        val index = if (day == Day.TODAY) 0 else 1
        val high = daily.getJSONArray("temperature_2m_max").getDouble(index).roundToInt()
        val low = daily.getJSONArray("temperature_2m_min").getDouble(index).roundToInt()
        val rain = daily.getJSONArray("precipitation_probability_max").optInt(index, 0)
        val wet = if (lang == Lang.BN) (if (rain < 5) "বৃষ্টির সম্ভাবনা নেই" else "বৃষ্টির সম্ভাবনা $rain শতাংশ")
        else if (rain < 5) "no rain expected" else "${if (rain in 80..89 || rain == 8 || rain == 11 || rain == 18) "an" else "a"} $rain% chance of rain"
        val inPlace = if (where.isEmpty()) "" else if (lang == Lang.BN) "$where: " else " in $where"
        if (day == Day.TODAY) {
            val current = json.getJSONObject("current")
            val now = current.getDouble("temperature_2m").roundToInt()
            val sky = sky(current.getInt("weather_code"), lang)
            return if (lang == Lang.BN) {
                "${inPlace}এখন $now ডিগ্রি, $sky। আজ সর্বোচ্চ $high, সর্বনিম্ন $low, $wet।"
            } else {
                "It's $now degrees and $sky$inPlace. High of $high, low of $low, with $wet."
            }
        }
        val sky = sky(daily.getJSONArray("weather_code").getInt(index), lang)
        return if (lang == Lang.BN) {
            "${inPlace}আগামীকাল $sky, সর্বোচ্চ $high, সর্বনিম্ন $low, $wet।"
        } else {
            "Tomorrow$inPlace: $sky, $low to $high degrees, with $wet."
        }
    }

    private fun sky(code: Int, lang: Lang): String {
        val (en, bn) = when (code) {
            0 -> "clear" to "আকাশ পরিষ্কার"
            1, 2 -> "partly cloudy" to "আংশিক মেঘলা"
            3 -> "cloudy" to "মেঘলা"
            45, 48 -> "foggy" to "কুয়াশা"
            in 51..57 -> "drizzling" to "গুঁড়ি গুঁড়ি বৃষ্টি"
            in 61..67, in 80..82 -> "rainy" to "বৃষ্টি"
            in 71..77, 85, 86 -> "snowy" to "তুষারপাত"
            in 95..99 -> "stormy" to "বজ্রঝড়"
            else -> "mixed" to "মিশ্র"
        }
        return if (lang == Lang.BN) bn else en
    }

    private val questionWords = Regex(
        "^(?:who|what|where|when|which)(?:'s| is| are| was| were)\\s+(?:the\\s+|an?\\s+)?|^(?:tell me about|define|explain|describe|meaning of|what does)\\s+|\\s+mean$|" +
            "\\s+(?:কে|কী|কি|কোথায়|কাকে বলে)(?:\\s+(?:ছিলেন|ছিল))?$",
        RegexOption.IGNORE_CASE,
    )

    fun subject(question: String): String = question.trim().trimEnd('?', '.', '।').replace(questionWords, "").trim()

    /** The opening sentences of the best matching Wikipedia article. */
    suspend fun fact(question: String, lang: Lang): String? {
        val subject = subject(question).ifEmpty { return null }
        val site = if (lang == Lang.BN) "bn" else "en"
        val json = Web.json(
            "https://$site.wikipedia.org/w/api.php?action=query&generator=search&gsrlimit=4&prop=extracts" +
                "&exintro=1&explaintext=1&exsentences=2&exlimit=4&redirects=1&format=json&gsrsearch=${Web.encode(subject)}",
        ) ?: return null
        return choose(json, subject)
    }

    fun choose(json: JSONObject, subject: String): String? {
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
        val found = pages.keys().asSequence().map { pages.getJSONObject(it) }.sortedBy { it.optInt("index", 99) }.toList()
        // Search ranks "Alan Turing law" above "Alan Turing"; an exact title is what was asked for.
        val page = found.firstOrNull { it.optString("title").equals(subject, ignoreCase = true) } ?: found.firstOrNull() ?: return null
        return page.optString("extract").replace(Regex("\\s*\\([^()]*(?:\\([^()]*\\)[^()]*)*\\)"), "").replace(Regex("\\s+"), " ")
            .trim().takeIf { it.length > 20 }
    }
}
