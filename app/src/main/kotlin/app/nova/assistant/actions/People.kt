package app.nova.assistant.actions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import app.nova.core.Matcher
import java.util.Locale

data class Person(val name: String, val number: String)

/** Looks people up in the phone's contacts. */
class People(private val context: Context) {
    private var cache: List<Person> = emptyList()
    private var loadedAt = -REFRESH

    val allowed get() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun all(): List<Person> {
        if (!allowed) return emptyList()
        if (SystemClock.elapsedRealtime() - loadedAt < REFRESH) return cache
        val best = LinkedHashMap<String, Pair<Person, Int>>()
        runCatching {
            context.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.IS_SUPER_PRIMARY, Phone.TYPE),
                null, null, null,
            )?.use { rows ->
                while (rows.moveToNext()) {
                    val name = rows.getString(0) ?: continue
                    val number = rows.getString(1) ?: continue
                    // One number per person: the one marked as default, else the mobile.
                    val rank = if (rows.getInt(2) != 0) 2 else if (rows.getInt(3) == Phone.TYPE_MOBILE) 1 else 0
                    if (rank > (best[name]?.second ?: -1)) best[name] = Person(name, number) to rank
                }
            }
        }
        cache = best.values.map { it.first }
        loadedAt = SystemClock.elapsedRealtime()
        return cache
    }

    fun find(spoken: String): List<Matcher.Scored<Person>> {
        val who = spoken.replace(Regex("^(?:my|the)\\s+", RegexOption.IGNORE_CASE), "").trim()
        val names = listOf(who) + (families.firstOrNull { who.lowercase() in it }?.minus(who.lowercase()).orEmpty())
        val hits = among(names, all())
        // Someone added a moment ago is not in the copy yet.
        if (hits.isNotEmpty() || !allowed) return hits
        synchronized(this) { loadedAt = -REFRESH }
        return among(names, all())
    }

    private fun among(names: List<String>, people: List<Person>): List<Matcher.Scored<Person>> =
        names.flatMap { name -> Matcher.rank(name, people) { it.name } }
            .groupBy { it.item }.map { (_, hits) -> hits.maxBy { it.score } }
            .sortedByDescending { it.score }

    /** How many leading words are a contact's name, so the rest can be the message. */
    fun nameLength(words: List<String>): Int {
        val people = all()
        for (n in minOf(4, words.size) downTo 2) {
            val name = Matcher.key(words.take(n).joinToString(" "))
            if (people.any { Matcher.key(it.name).let { key -> key == name || key.startsWith("$name ") } }) return n
        }
        return 1
    }

    /** International form without "+", as WhatsApp links need. */
    fun international(number: String): String {
        val phone = context.getSystemService(TelephonyManager::class.java)
        val country = listOf(phone?.networkCountryIso, phone?.simCountryIso, Locale.getDefault().country)
            .firstOrNull { !it.isNullOrEmpty() }.orEmpty().uppercase()
        return (PhoneNumberUtils.formatNumberToE164(number, country) ?: number).filter { it.isDigit() }
    }

    companion object {
        private const val REFRESH = 120_000L

        /** Different people save the same relative under different names. */
        private val families = listOf(
            setOf("mum", "mom", "mother", "mummy", "mommy", "ma", "amma", "ammu", "মা", "আম্মু", "আম্মা"),
            setOf("dad", "father", "daddy", "papa", "baba", "abba", "abbu", "বাবা", "আব্বু", "আব্বা"),
            setOf("wife", "bou", "বউ"),
            setOf("husband", "hubby"),
            setOf("brother", "bhai", "bhaiya", "ভাই", "ভাইয়া"),
            setOf("sister", "apu", "didi", "আপু", "দিদি"),
        )

        fun looksLikeNumber(text: String) = text.count { it.isDigit() } >= 3 && text.all { it.isDigit() || it in "+-() #*" }
    }
}
