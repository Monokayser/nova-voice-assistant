package app.nova.core

import java.time.LocalDateTime

/** Understands English commands without any network. Rules run in order; the first match wins. */
class English(
    private val now: () -> LocalDateTime = LocalDateTime::now,
    /** How many of the leading words name a contact, for "text Rahim Uddin I am late". */
    private val contactWords: (List<String>) -> Int = { 1 },
) {
    private companion object {
        val IC = RegexOption.IGNORE_CASE
        fun rx(pattern: String) = Regex(pattern, IC)

        val wake = rx("^(?:(?:hey|hi|ok|okay|hello)\\s+)?nova\\b[,!. ]*")
        val polite = rx(
            "^(?:(?:please|kindly|can you|could you|would you|will you|i want you to|i need you to|i want to|" +
                "i'd like to|i would like to|i need to|go ahead and|just|now|so|um|uh)[, ]+)+",
        )
        val politeEnd = rx("(?:[, ]+(?:please|for me|right now|now|thanks|thank you))+$")

        const val VIA = "(whatsapp|whats app|what's app|sms|text message|text)"
        const val SAYING = "(?:saying that|saying|that says|telling (?:him|her|them)(?: that)?|with the message|and say|and tell (?:him|her|them)(?: that)?|that)"

        val sendTo = rx("^(?:send|write|shoot)\\s+(?:an?\\s+)?(?:$VIA\\s*)?(?:message|msg)?\\s*to\\s+(.+)$")
        val sendWho = rx("^send\\s+(.+?)\\s+an?\\s+(?:$VIA\\s*)?(?:message|msg)?(?:\\s+$SAYING\\s+(.+))?$")
        val textWho = rx("^(text|message|sms|whatsapp)\\s+(.+)$")
        val tellWho = rx("^tell\\s+(?!me\\b|us\\b|a joke)(.+)$")
        val sendBare = rx("^(?:send|write)\\s+(?:an?\\s+)?(?:$VIA\\s*)?(?:message|msg)?$")
        val saying = rx("^(.+?)\\s+$SAYING\\s+(.+)$")
        val viaEnd = rx("\\s+(?:on|via|through|using|by|in)\\s+$VIA\\b")

        val readNotes = rx("^(?:read|show|open|list|what are|what's in|check)\\s+(?:me\\s+)?(?:all\\s+)?(?:of\\s+)?(?:my\\s+)?notes$")
        val clearNotes = rx("^(?:delete|clear|remove|erase)\\s+(?:all\\s+)?(?:of\\s+)?(?:my\\s+)?notes$")
        val addNote = rx("^(?:take|make|add|create|write|save|start)\\s+(?:down\\s+)?(?:an?\\s+)?(?:new\\s+)?note\\b[: ]*(?:$SAYING\\s+|to\\s+|of\\s+)?(.*)$")
        val jotNote = rx("^(?:note down|write down|jot down|note that|remember that|make a note that|note)[: ]+(.+)$")

        val clearReminders = rx("^(?:delete|clear|remove|erase|cancel)\\s+(?:all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?reminders?$")
        val everyDays = rx("\\b(?:on )?(?:every|each)\\s+(?:single\\s+)?(?:day|morning|evening|night|weekday|weekend|(?:mon|tues|wednes|thurs|fri|satur|sun)day)s?(?:(?:\\s*,\\s*|\\s+and\\s+|\\s+)(?:(?:mon|tues|wednes|thurs|fri|satur|sun)day))*\\b|\\b(?:daily|everyday)\\b")
        val listAdd = rx("^(?:add|put)\\s+(.+?)\\s+(?:to|on|in)\\s+(?:my\\s+|the\\s+)?((?:shopping|grocery|to ?do|packing)\\s+list|list|notes)$")
        val listReminders = rx("^(?:read|show|list|what are|check|open|do i have any)\\s+(?:me\\s+)?(?:all\\s+)?(?:my\\s+)?reminders$")
        val remind = rx("^(?:remind me|(?:set|create|add|make)\\s+(?:an?\\s+)?(?:new\\s+)?reminder)\\b\\s*(.*)$")
        val remindLead = rx("^(?:to|about|that|for|of)\\s+")

        const val MUSIC = "(?:the |this |my )?(?:music|song|songs|track|video|audio|playback|podcast)"
        const val PLAYERS = "you ?tube music|you ?tube|spotify|sound ?cloud|vlc|deezer|gaana|apple music|amazon music|(?:jio ?)?saavn|tidal"

        /** "and play it", "then play the first one": the search is only a step on the way to playing. */
        const val PLAY_IT = "(?:[, ]+(?:(?:and|then|and then)\\s+)?(?:play|start)(?:\\s+(?:it|that|this|them|one|(?:the |that )?(?:first|top)(?: (?:one|result|song|video))?|(?:the |that )?(?:song|video|music)))?)"
        val openAndPlay = rx("^(?:open|launch|start|go to)(?: up)?\\s+(?:the\\s+)?($PLAYERS)(?: app)?[, ]+(?:(?:and|then|and then)\\s+)?(search(?:\\s+for)?|find|look up|look for|play|put on)\\s+(?:me\\s+)?(?:some\\s+|the song\\s+|the video\\s+)?(.+?)($PLAY_IT)?$")
        val searchOnAndPlay = rx("^(?:search|find|look up)\\s+(?:on\\s+)?($PLAYERS)\\s+(?:for\\s+)?(.+?)$PLAY_IT$")
        val searchInAndPlay = rx("^(?:search|find|look up)\\s+(?:for\\s+)?(.+?)\\s+(?:on|in)\\s+($PLAYERS)$PLAY_IT$")
        val mediaIn = rx("^(pause|stop|resume|continue|unpause|play|next|skip|previous)(?:\\s+$MUSIC)?(?:\\s+(?:on|in|from))?\\s+(?:the\\s+)?($PLAYERS)(?:\\s+(?:app|music|song|video|again))?$")
        val searchOn = rx("^(?:search|find|look up)\\s+(?:on\\s+)?($PLAYERS|play store|google play)\\s+(?:for\\s+)?(.+)$")
        val searchIn = rx("^(?:search|find|look up)\\s+(?:for\\s+)?(.+)\\s+(?:on|in)\\s+($PLAYERS)$")
        val search = rx("^(?:search the (?:web|internet) for|search google for|search for|search|google|look up)\\s+(.+)$")

        val addEvent = rx("^(?:add|create|schedule|set up|make|book)\\s+(?:an?\\s+)?(?:new\\s+)?(?:calendar\\s+)?((?:\\p{L}+\\s+){0,2}?)(event|meeting|appointment)\\b\\s*(.*)$")
        val eventLead = rx("^(?:called|named|titled|for|about|to|on|at)\\s+")
        val typeText = rx("^(?:type|enter|dictate)\\s+(.+)$")

        val stop = rx("^(?:stop|cancel|never ?mind|shut up|be quiet|quiet|that's all|nothing|go away|exit|close|stop talking|stop listening|forget it)$")
        val time = rx("^(?:what(?:'s| is)?\\s+(?:the\\s+)?(?:current\\s+)?time(?:\\s+is it)?|what time is it|tell me the time|time|do you have the time)$")
        val date = rx("^(?:what(?:'s| is)\\s+(?:the\\s+|today's\\s+)?(?:date|day)(?:\\s+(?:is it|today))?|what (?:day|date) is (?:it|today)(?: today)?|today's date|tell me the date|date)$")
        val battery = rx("\\bbattery\\b.*|^(?:how much charge.*|what's my charge)$")
        val batterySaver = rx("\\bbattery (?:saver|saving|settings)\\b")

        val toggleFront = rx("^(?:turn|switch|put)\\s+(on|off)\\s+(?:the\\s+|my\\s+)?(.+)$")
        val toggleBack = rx("^(?:(?:turn|switch|put)\\s+)?(?:the\\s+|my\\s+)?(.+?)\\s+(on|off)$")
        val aBit = rx("\\s+(?:a (?:little )?(?:bit|little)|slightly|some more|more|a lot)$")
        val enable = rx("^(enable|disable|activate|deactivate|start|stop)\\s+(?:the\\s+|my\\s+)?(.+)$")

        const val SOUND = "(?:(?:media |phone )?volume|sound)"
        val percent = "(\\d{1,3})\\s*(?:%|percent)?"
        val volumeSet = rx("^(?:(?:set|turn|change|put|make|raise|lower|increase|decrease|reduce)\\s+)?(?:the\\s+|my\\s+)?$SOUND(?:\\s+level)?(?:\\s+(?:up|down))?\\s*(?:to|at)?\\s*$percent$")
        val volumeMax = rx("^(?:(?:full|max|maximum) $SOUND|(?:set|turn|put)?\\s*(?:the\\s+)?$SOUND\\s+(?:to\\s+)?(?:the\\s+)?(?:full|max|maximum|all the way up))$")
        val volumeUp = rx("^(?:(?:turn|crank)\\s+(?:it|(?:the\\s+)?$SOUND)\\s+up|turn up(?: the)? $SOUND|(?:increase|raise)(?: the)? $SOUND|$SOUND up|louder|make it louder|speak up)$")
        val volumeDown = rx("^(?:turn\\s+(?:it|(?:the\\s+)?$SOUND)\\s+down|turn down(?: the)? $SOUND|(?:decrease|lower|reduce)(?: the)? $SOUND|$SOUND down|quieter|softer|make it quieter)$")
        val mute = rx("^(?:mute|mute (?:it|the (?:sound|volume|music|phone|media)|$SOUND)|$SOUND off)$")
        val unmute = rx("^unmute(?: (?:it|the (?:sound|volume|music|phone|media)|$SOUND))?$")

        const val BRIGHT = "(?:(?:screen|display) )?brightness"
        val brightnessSet = rx("^(?:(?:set|turn|change|put|make|raise|lower|increase|decrease|reduce)\\s+)?(?:the\\s+|my\\s+)?$BRIGHT(?:\\s+(?:up|down))?\\s*(?:to|at)?\\s*$percent$")
        val brightnessMax = rx("^(?:(?:full|max|maximum) $BRIGHT|(?:set|turn|put)?\\s*(?:the\\s+)?$BRIGHT\\s+(?:to\\s+)?(?:the\\s+)?(?:full|max|maximum|all the way up))$")
        val brightnessUp = rx("^(?:turn (?:the )?$BRIGHT up|turn up(?: the)? $BRIGHT|(?:increase|raise)(?: the)? $BRIGHT|$BRIGHT up|(?:make (?:the screen|it) )?brighter|brighten(?: the)? (?:screen|display))$")
        val brightnessDown = rx("^(?:turn (?:the )?$BRIGHT down|turn down(?: the)? $BRIGHT|(?:decrease|lower|reduce|dim)(?: the)? $BRIGHT|$BRIGHT down|(?:make (?:the screen|it) )?(?:dimmer|darker)|dim(?: the)? (?:screen|display))$")

        val ringer = rx("^(?:(?:turn on|switch to|enable|set|put|go)\\s+)?(?:(?:my|the)\\s+)?(?:phone\\s+)?(?:(?:to|on|in)\\s+)?(silent|vibrate|vibration|ring|ringer|normal|loud)(?:\\s+mode)?$")

        val pause = rx("^(?:pause|pause (?:it|$MUSIC)|stop $MUSIC|stop playing(?: $MUSIC)?)$")
        val resume = rx("^(?:play|resume|unpause|continue|(?:resume|continue|play|start)(?: playing)?(?: some)? $MUSIC|continue playing|keep playing)$")
        val next = rx("^(?:next|skip|(?:play )?(?:the )?next(?: one| $MUSIC)?|skip (?:it|this|$MUSIC)|next (?:song|track|video))$")
        val previous = rx("^(?:previous|(?:play )?(?:the )?(?:previous|last)(?: one| (?:song|track|video))|go back (?:a|one) (?:song|track)|previous (?:song|track))$")
        val play = rx("^(?:play|watch|listen to|put on)\\s+(?:me\\s+)?(?:some\\s+|the song\\s+|the video\\s+)?(.+?)(?:\\s+(?:on|in|from|using|with)\\s+($PLAYERS))?$")

        val showAlarms = rx("^(?:what|which) alarms? (?:do i have|have i|are|is)\\b.*$|^(?:do i have|are there) any alarms?.*$|^(?:show|list|open|see|check|cancel|delete|remove|turn off|stop|what are|edit)\\s+(?:me\\s+)?(?:all\\s+)?(?:my\\s+|the\\s+)?alarms?$|^(?:cancel|delete|remove|turn off)\\s+(?:my\\s+|the\\s+)?.*\\balarm$")
        val showTimers = rx("^(?:show|list|open|see|check|cancel|delete|remove|turn off|stop|pause|end|clear|how (?:much time|long) (?:is )?(?:left|remaining) (?:on|in)|what are)\\s+(?:me\\s+)?(?:all\\s+)?(?:my\\s+|the\\s+)?(?:.+\\s+)?timers?$")
        val alarm = rx("\\balarm\\b|^wake me(?: up)?\\b")
        val alarmLabel = rx("\\b(?:called|named|labell?ed|with (?:the )?(?:label|name))\\s+(.+)$")
        val alarmWords = rx("\\b(?:an? |the |my |new )?alarm\\b|^wake me(?: up)?|^(?:please )?(?:set|create|add|make|put)\\b")
        val timer = rx("\\btimer\\b|^count ?down\\b")

        val callHistory = rx("^(?:redial|call back|call (?:them|him|her|that number) back|(?:do i have |have i |show |check |any |what are )?(?:me )?(?:got )?(?:any )?(?:my )?(?:missed|recent|last) calls?|(?:show |open |check )?(?:my )?call (?:log|history))$")
        val call = rx("^(?:call|phone|ring|dial|make a (?:phone )?call to|give)\\s+(.+?)$")
        val callBare = rx("^(?:call|(?:call|phone|ring) (?:someone|somebody)|(?:make|place) a (?:phone )?call)$")
        val callTail = rx("\\s+(?:a (?:call|ring|buzz)|on (?:the )?phone)$")
        val speakerTail = rx("\\s+(?:on|with|using) (?:the )?(?:speaker|speakerphone|loudspeaker)$")
        val callUp = rx("^give\\s+.+\\s+a (?:call|ring|buzz)$")

        val navigate = rx("^(?:navigate|(?:give me |get |show me )?(?:the )?directions?|drive(?: me)?|take me|get me|guide me|show me the way|show me the route|how do i get|how can i go|start navigation|route)\\s+(?:to\\s+)?(?:the\\s+)?(.+)$")
        val near = rx("^(?:find|show|show me|search|search for|where is|where's|where are|what are|any|is there)?\\s*(?:the\\s+|an?\\s+|some\\s+)?((?:nearest|closest)\\s+.+|.+?\\s+(?:near me|nearby|around here|close to me|around me))$")
        val whereIs = rx("^(?:where is|where's|show me|find|locate)\\s+(.+?)\\s+on (?:the |a )?map$")

        val weather = rx("\\b(?:weather|forecast|raining|rain|umbrella|sunny|snow|humidity)\\b|^(?:what(?:'s| is) the |how's the |current )?temperature\\b|^how (?:hot|cold|warm|humid) (?:is|will)\\b|^(?:is|will) it (?:be |going to be |gonna be )?(?:very |too |really )?(?:hot|cold|warm|windy|cloudy|humid|wet|storm)")
        val weatherCity = rx("\\b(?:in|at|for)\\s+(?!the (?:morning|evening|afternoon)\\b|today\\b|tomorrow\\b|my\\b)([\\p{L}][\\p{L} .'-]+?)(?:\\s+(?:today|tomorrow|tonight|now|right now|like))*$")
        val tomorrow = rx("\\btomorrow\\b")

        val selfie = rx("\\bselfie\\b|\\bfront camera\\b")
        val video = rx("^(?:record|take|shoot|start|film)\\s+(?:recording\\s+)?(?:an?\\s+)?video(?: recording)?$|^start recording$")
        val photo = rx("^(?:take|click|snap|capture)\\s+(?:an?\\s+|the\\s+|my\\s+)?(?:photo|picture|pic|photograph|snap|image)$|^(?:open|launch|start)\\s+(?:the\\s+|my\\s+)?camera$|^camera$")

        val notifications = rx("^(?:read|check|what are|tell me|do i have|any|are there)\\s+(?:me\\s+)?(?:out\\s+)?(?:any\\s+|all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?(?:new\\s+|unread\\s+|latest\\s+|recent\\s+)?(?:notifications?|messages?|texts?)$")
        val agenda = rx("^(?:what(?:'s| is)|show(?: me)?|read|check|open|do i have)\\s+(?:me\\s+)?(?:on\\s+|any(?:thing)?\\s+(?:on\\s+)?)?(?:my\\s+|the\\s+)?(?:calendar|schedule|agenda|events?|meetings?|appointments?|plans?)(?:\\s+(?:look like\\s+)?(?:for\\s+|on\\s+)?(today|tomorrow))?$")

        val agendaAny = rx("^(?:do i have|have i got|is there) (?:anything|something|any plans)(?: (?:on|planned|scheduled|to do))?(?: (?:for|on))?(?: (today|tomorrow))?$")

        val back = rx("^(?:go back|back|press back|previous (?:screen|page))$")
        val home = rx("^(?:go home|go to (?:the )?home ?screen|home ?screen|(?:show|press) home|home|minimi[sz]e)$")
        val recents = rx("^(?:(?:show|open|see) )?(?:me )?(?:my )?(?:recent apps|recents|app switcher|open apps|running apps)$")
        val scrollDown = rx("^(?:scroll|page|swipe)(?: the (?:screen|page))? down$|^scroll$")
        val scrollUp = rx("^(?:scroll|page|swipe)(?: the (?:screen|page))? up$")
        val screenshot = rx("^(?:take (?:a )?)?screen ?shot$|^(?:take|capture) (?:a |the )?screen(?: shot)?$")
        val lock = rx("^lock\\s+(?:the |my )?(?:phone|screen|device)$|^turn off (?:the |my )?(?:screen|display)$|^lock$")
        val shade = rx("^(?:open|show|pull down|expand)\\s+(?:me\\s+)?(?:the |my )?(?:notifications?|notification (?:panel|shade|bar))$")
        val quick = rx("^(?:open|show|pull down)\\s+(?:the |my )?(?:quick settings|control (?:center|centre|panel))$")
        val tap = rx("^(?:tap|click|press|hit|select)\\s+(?:on\\s+)?(?:the\\s+)?(.+?)(?:\\s+button)?$")

        val website = rx("^(?:open|go to|visit|launch|show me|browse(?: to)?)\\s+(?:the\\s+)?(?:website\\s+)?((?:https?://)?(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:/\\S*)?)$")
        val settings = rx("^(?:open|show|go to|launch)\\s+(?:me\\s+)?(?:the\\s+|my\\s+)?(?:phone\\s+)?(.*?)\\s*settings$")
        val open = rx("^(?:open|launch|start|run|go to|bring up|show me|switch to)\\s+(?:up\\s+)?(?:the\\s+|my\\s+)?(.+?)(?:\\s+(?:app|application))?$")

        val greeting = rx("^(?:hi|hello|hey|hello there|hi there|good (?:morning|afternoon|evening)|assalamu alaikum|salam)$")
        val howAreYou = rx("^how(?: are|'re) (?:you|things)(?: doing)?(?: today)?$|^how's it going$|^what's up$")
        val thanks = rx("^(?:thanks|thank you)(?: (?:so much|very much|a lot|nova))*$|^(?:great|good|nice|awesome|perfect|well done|good job)(?: (?:job|work))?$")
        val whoAreYou = rx("^(?:who|what) are you$|^what(?:'s| is) your name$|^who (?:made|created|built) you$|^introduce yourself$")
        val help = rx("^(?:help|help me|what can you do|what can i (?:say|ask)|show (?:me )?(?:the )?commands|how do you work|what do you do)$")
        val joke = rx("^(?:(?:tell|say|give) (?:me )?)?(?:a |another )?(?:funny )?joke$|^make me laugh$")
        val coin = rx("^(?:flip|toss) (?:a )?coin$|^heads or tails$")
        val dice = rx("^roll (?:a |the |some )?(?:dice|die)$")
        val bye = rx("^(?:bye|goodbye|good night|see you|see you later|bye bye)$")
        val bangla = rx("^(?:(?:speak|talk|switch|change|reply)(?: language)?(?: in| to)? )?(?:bangla|bengali)$")
        val english = rx("^(?:(?:speak|talk|switch|change|reply)(?: language)?(?: in| to)? )?english$")

        val close = rx("^(?:close|exit|quit|leave)\\s+(?:the\\s+|this\\s+)?.+$")
        val power = rx("^(?:turn off|switch off|shut down|power off|restart|reboot)(?:\\s+(?:the |my |this )?(?:phone|device|mobile))?$|^power (?:menu|off)$")
        val news = rx("^(?:(?:what(?:'s| is)|show me|read|tell me|get|open)\\s+)?(?:me\\s+)?(?:the\\s+|today's\\s+)?(?:latest\\s+|top\\s+)?(?:news|headlines)(?:\\s+today)?$")
        val question = rx("^(?:who|whose|what|what's|when|where|why|how|which|is|are|was|were|do|does|did|can|should|tell me|define|explain|describe|meaning of)\\b.+")
        val domainDot = rx("\\s+dot\\s+(?=(?:com|org|net|gov|edu|io|co|info|bd)\\b)")

        val thenJoin = rx("\\s*,?\\s+(?:and then|then|after that|and after that)\\s+")
        val andJoin = rx("\\s*,?\\s+and\\s+(?:also\\s+)?|\\s*,\\s*(?:also\\s+)?")
        val carried = rx("^((?:turn|switch) (?:on|off)|open|launch|enable|disable)\\s+")

        val panels = listOf(
            rx("wi-?\\s?fi|wireless|why fi") to Panel.WIFI,
            rx("blue ?tooth") to Panel.BLUETOOTH,
            rx("(?:mobile |cellular |my )?(?:data|internet)|mobile network|network") to Panel.MOBILE_DATA,
            rx("(?:air ?plane|flight|aeroplane)(?: mode)?") to Panel.AIRPLANE,
            rx("(?:mobile |personal |wifi )?hot ?spot|tethering") to Panel.HOTSPOT,
            rx("location|gps|location services?") to Panel.LOCATION,
            rx("nfc") to Panel.NFC,
            rx("battery(?: saver| saving)?|power saving(?: mode)?|power saver") to Panel.BATTERY,
            rx("display|screen|dark mode|dark theme|night light|wallpaper") to Panel.DISPLAY,
            rx("sound|volume|ringtone") to Panel.SOUND,
            rx("apps?|applications?") to Panel.APPS,
            rx("storage|memory") to Panel.STORAGE,
            rx("security|privacy|fingerprint") to Panel.SECURITY,
        )
        val flashlight = rx("(?:flash ?light|torch|flash|torch ?light|light|lights)")
        val dnd = rx("(?:do not disturb|don't disturb|dnd|focus mode)(?: mode)?")
    }

    fun parse(raw: String): Command {
        var text = Text.clean(raw).replace(domainDot, ".")
        val afterWake = text.replace(wake, "")
        if (afterWake.isBlank()) return Command.SmallTalk(Chat.GREETING)
        text = afterWake.replace(polite, "").ifBlank { afterWake }

        song(text)?.let { return it }
        text.split(thenJoin).takeIf { it.size > 1 }?.map(::one)?.let { steps ->
            if (steps.all(::understood)) return Command.Several(steps)
        }
        val whole = one(text)
        if (!carriesText(whole)) several(text)?.let { return it }
        return whole
    }

    private fun player(name: String) = name.lowercase().replace("you tube", "youtube").replace("sound cloud", "soundcloud").replace("jio saavn", "jiosaavn")

    /** "Open Spotify, search for Shape of You and play it" is one wish, not three. */
    private fun song(text: String): Command? {
        val s = text.replace(politeEnd, "").trim().trimEnd('?', '!', '.')
        openAndPlay.find(s)?.let { m ->
            val (app, verb, what, playIt) = m.destructured
            return Command.Play(what.trimEnd(','), player(app), start = playIt.isNotEmpty() || verb.startsWith("p", true))
        }
        searchOnAndPlay.find(s)?.let { return Command.Play(it.groupValues[2].trimEnd(','), player(it.groupValues[1])) }
        searchInAndPlay.find(s)?.let { return Command.Play(it.groupValues[1], player(it.groupValues[2])) }
        mediaIn.find(s)?.let { m ->
            val action = when (m.groupValues[1].lowercase()) {
                "pause", "stop" -> MediaAction.PAUSE
                "next", "skip" -> MediaAction.NEXT
                "previous" -> MediaAction.PREVIOUS
                else -> MediaAction.PLAY
            }
            return Command.Media(action, player(m.groupValues[2]))
        }
        return null
    }

    private fun several(text: String): Command? {
        val parts = text.split(andJoin).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val verb = carried.find(parts[0])?.groupValues?.get(1)
        val steps = parts.mapIndexed { i, part ->
            val direct = one(part)
            // "turn on wifi and bluetooth": the second half borrows the verb from the first.
            if (i > 0 && !understood(direct) && verb != null) one("$verb $part") else direct
        }
        // "open salt and pepper" is one name, not two apps, so unknown names never split.
        return if (steps.all(::understood)) Command.Several(steps) else null
    }

    private fun understood(c: Command) = c !is Command.Unknown && c !is Command.Ask

    /** Commands holding free text may contain "and" as part of that text. */
    private fun carriesText(c: Command) = when (c) {
        is Command.SendMessage, is Command.AddNote, is Command.Remind, is Command.WebSearch, is Command.TypeText,
        is Command.AddEvent, is Command.Answer, is Command.Play -> true
        else -> false
    }

    private fun one(text: String): Command {
        withText(text)?.let { return it }
        val s = text.replace(politeEnd, "").trim().trimEnd('?', '!', '.').replace(Regex("^(?:is|are) there "), "is there ")
        return simple(s) ?: device(s) ?: planning(s) ?: places(s) ?: screen(s) ?: apps(s) ?: knowledge(s) ?: Command.Unknown(text)
    }

    /** Commands whose payload must be kept word for word. */
    private fun withText(t: String): Command? {
        if (readNotes.matches(t)) return Command.ReadNotes
        if (clearNotes.matches(t)) return Command.ClearNotes
        listAdd.find(t)?.let { m ->
            val list = m.groupValues[2].lowercase()
            return Command.AddNote(if (list == "notes") m.groupValues[1] else "${list.replaceFirstChar { it.uppercase() }}: ${m.groupValues[1]}")
        }
        addNote.find(t)?.let { return Command.AddNote(it.groupValues[1].orNull()) }
        jotNote.find(t)?.let { return Command.AddNote(it.groupValues[1].orNull()) }

        if (listReminders.matches(t)) return Command.ListReminders
        if (clearReminders.matches(t)) return Command.ClearReminders
        remind.find(t)?.let { m ->
            var body = m.groupValues[1].replace(politeEnd, "")
            val days = Times.repeatDays(body)
            if (days.isNotEmpty()) {
                // "every morning" also says roughly when.
                val part = Regex("every (morning|evening|night)", IC).find(body)?.groupValues?.get(1)
                body = body.replace(everyDays, if (part != null && !Regex("\\d").containsMatchIn(Times.prepare(body))) " in the $part " else " ").replace(Regex("\\s+"), " ").trim()
            }
            // Read a repeating time as on any other day, so "every day at 9" is not tonight at 9.
            val hit = Times.find(if (days.isEmpty()) body else "tomorrow $body", now(), Bias.REMINDER)
            var what = (hit?.rest ?: body).trim()
            repeat(2) { what = what.replace(remindLead, "") }
            what = what.replace(Regex("\\s+(?:at|on|by|to|for)$", IC), "")
            return Command.Remind(what.orNull(), if (days.isEmpty()) hit?.at else hit?.at?.let { Times.nextOn(it.toLocalTime(), days, now()) }, days)
        }
        message(t)?.let { return it }

        searchOn.find(t)?.let { return Command.Play(it.groupValues[2], player(it.groupValues[1]), start = false) }
        searchIn.find(t)?.let { return Command.Play(it.groupValues[1], player(it.groupValues[2]), start = false) }
        if (!near.matches(t)) search.find(t)?.let { return Command.WebSearch(it.groupValues[1]) }

        addEvent.find(t)?.let { m ->
            val hit = Times.find(m.groupValues[3], now(), Bias.REMINDER)
            val rest = (hit?.rest ?: m.groupValues[3]).replace(eventLead, "").trim()
            val kind = (m.groupValues[1] + m.groupValues[2]).lowercase().replaceFirstChar { it.uppercase() }
            val title = when {
                rest.isEmpty() -> kind.takeIf { m.groupValues[1].isNotBlank() }
                rest.startsWith("with ", true) -> "$kind $rest"
                else -> rest.replaceFirstChar { it.uppercase() }
            }
            return Command.AddEvent(title, hit?.at)
        }
        typeText.find(t)?.let { return Command.TypeText(it.groupValues[1]) }
        return null
    }

    private fun message(t: String): Command? {
        fun channel(word: String) = if (word.startsWith("what", true)) Channel.WHATSAPP else Channel.SMS
        if (sendBare.matches(t) && t.contains(Regex("message|msg|text|sms|what", IC))) {
            return Command.SendMessage(null, null, channel(sendBare.find(t)!!.groupValues[1]))
        }
        sendWho.find(t)?.let { m ->
            if (!m.groupValues[1].startsWith("a ", true)) {
                return Command.SendMessage(m.groupValues[1], m.groupValues[3].orNull(), channel(m.groupValues[2]))
            }
        }
        val (via, body) = sendTo.find(t)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: textWho.find(t)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: tellWho.find(t)?.let { "" to it.groupValues[1] }
            ?: return null

        var rest = body
        var channel = channel(via)
        saying.find(rest)?.let { m ->
            var who = m.groupValues[1]
            viaEnd.find(who)?.let { v ->
                channel = channel(v.groupValues[1])
                who = who.removeRange(v.range)
            }
            return Command.SendMessage(who.removePrefix("to ").trim(), m.groupValues[2], channel)
        }
        viaEnd.find(rest)?.let { v ->
            channel = channel(v.groupValues[1])
            rest = rest.removeRange(v.range)
        }
        val words = rest.trim().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return Command.SendMessage(null, null, channel)
        val nameLength = contactWords(words).coerceIn(1, words.size)
        val who = words.take(nameLength).joinToString(" ").trimEnd(',', ':')
        return Command.SendMessage(who, words.drop(nameLength).joinToString(" ").orNull(), channel)
    }

    private fun simple(s: String): Command? = when {
        stop.matches(s) -> Command.Stop
        time.matches(s) -> Command.TellTime
        date.matches(s) -> Command.TellDate
        greeting.matches(s) -> Command.SmallTalk(Chat.GREETING)
        howAreYou.matches(s) -> Command.SmallTalk(Chat.HOW_ARE_YOU)
        thanks.matches(s) -> Command.SmallTalk(Chat.THANKS)
        whoAreYou.matches(s) -> Command.SmallTalk(Chat.WHO_ARE_YOU)
        help.matches(s) -> Command.SmallTalk(Chat.HELP)
        joke.matches(s) -> Command.SmallTalk(Chat.JOKE)
        coin.matches(s) -> Command.SmallTalk(Chat.COIN)
        dice.matches(s) -> Command.SmallTalk(Chat.DICE)
        bye.matches(s) -> Command.SmallTalk(Chat.BYE)
        bangla.matches(s) -> Command.SwitchLanguage(Lang.BN)
        english.matches(s) -> Command.SwitchLanguage(Lang.EN)
        else -> null
    }

    private fun device(whole: String): Command? {
        val s = whole.replace(aBit, "").ifBlank { whole }
        val n = Numbers.digitize(s)
        fun level(m: MatchResult) = Level.Set(m.groupValues[1].toInt().coerceIn(0, 100))
        volumeSet.find(n)?.let { return Command.Volume(level(it)) }
        brightnessSet.find(n)?.let { return Command.Brightness(level(it)) }
        when {
            volumeMax.matches(s) -> return Command.Volume(Level.Max)
            volumeUp.matches(s) -> return Command.Volume(Level.Up)
            volumeDown.matches(s) -> return Command.Volume(Level.Down)
            mute.matches(s) -> return Command.Volume(Level.Mute)
            unmute.matches(s) -> return Command.Volume(Level.Unmute)
            brightnessMax.matches(s) -> return Command.Brightness(Level.Max)
            brightnessUp.matches(s) -> return Command.Brightness(Level.Up)
            brightnessDown.matches(s) -> return Command.Brightness(Level.Down)
            pause.matches(s) -> return Command.Media(MediaAction.PAUSE)
            resume.matches(s) -> return Command.Media(MediaAction.PLAY)
            next.matches(s) -> return Command.Media(MediaAction.NEXT)
            previous.matches(s) -> return Command.Media(MediaAction.PREVIOUS)
            lock.matches(s) -> return Command.Screen(ScreenAction.LOCK)
            showAlarms.matches(s) -> return Command.ShowAlarms
            showTimers.matches(s) -> return Command.ShowTimers
            power.matches(s) -> return Command.Screen(ScreenAction.POWER)
        }
        ringer.find(s)?.let { m ->
            return Command.Ringer(
                when (m.groupValues[1].lowercase()) {
                    "silent" -> RingerMode.SILENT
                    "vibrate", "vibration" -> RingerMode.VIBRATE
                    else -> RingerMode.NORMAL
                },
            )
        }
        val (target, on) = toggleFront.find(s)?.let { it.groupValues[2] to it.groupValues[1].equals("on", true) }
            ?: toggleBack.find(s)?.let { it.groupValues[1] to it.groupValues[2].equals("on", true) }
            ?: enable.find(s)?.let { it.groupValues[2] to it.groupValues[1].lowercase().let { v -> v == "enable" || v == "activate" || v == "start" } }
            ?: return if (batterySaver.containsMatchIn(s) || !battery.containsMatchIn(s)) null else Command.TellBattery
        if (flashlight.matches(target)) return Command.Flashlight(on)
        if (dnd.matches(target)) return Command.DoNotDisturb(on)
        if (Regex("(?:ringer|ring(?:tone)?|sound mode)", IC).matches(target)) return Command.Ringer(if (on) RingerMode.NORMAL else RingerMode.SILENT)
        if (Regex("silent(?: mode)?", IC).matches(target)) return Command.Ringer(if (on) RingerMode.SILENT else RingerMode.NORMAL)
        if (Regex("vibrat(?:e|ion)(?: mode)?", IC).matches(target)) return Command.Ringer(if (on) RingerMode.VIBRATE else RingerMode.NORMAL)
        if (Regex("(?:the )?(?:music|song|video)", IC).matches(target)) return Command.Media(if (on) MediaAction.PLAY else MediaAction.PAUSE)
        panels.firstOrNull { it.first.matches(target) }?.let { return Command.OpenPanel(it.second, on) }
        return if (on && toggleFront.matches(s)) Command.OpenApp(target) else null
    }

    private fun planning(s: String): Command? {
        if (timer.containsMatchIn(s)) return Command.SetTimer(Times.duration(s))
        if (alarm.containsMatchIn(s)) {
            val label = alarmLabel.find(s)
            val days = Times.repeatDays(s)
            val body = (if (label == null) s else s.removeRange(label.range)).replace(alarmWords, " ")
            val at = Times.find(body, now(), Bias.ALARM)
            val exact = at?.takeIf { it.exact }?.at
            return Command.SetAlarm(exact?.toLocalTime(), days, label?.groupValues?.get(1), if (days.isEmpty()) Times.laterThanNext(exact, now()) else null)
        }
        (agenda.find(s) ?: agendaAny.find(s))?.let {
            return Command.ReadAgenda(if (it.groupValues[1].equals("tomorrow", true)) Day.TOMORROW else Day.TODAY)
        }
        if (notifications.matches(s)) return Command.ReadNotifications
        when {
            selfie.containsMatchIn(s) -> return Command.Camera(CameraMode.SELFIE)
            video.matches(s) -> return Command.Camera(CameraMode.VIDEO)
            photo.matches(s) -> return Command.Camera(CameraMode.PHOTO)
        }
        if (callHistory.matches(s)) return Command.CallHistory
        if (callBare.matches(s)) return Command.Call("")
        if (!s.startsWith("give", true) || callUp.matches(s)) {
            call.find(s)?.let { m ->
                var who = m.groupValues[1]
                val speaker = speakerTail.containsMatchIn(who)
                who = who.replace(speakerTail, "").replace(callTail, "").trim()
                return Command.Call(who, speaker)
            }
        }
        play.find(s)?.let { return Command.Play(it.groupValues[1], player(it.groupValues[2]).orNull()) }
        return null
    }

    private fun places(s: String): Command? {
        navigate.find(s)?.let { return Command.Navigate(it.groupValues[1]) }
        whereIs.find(s)?.let { return Command.FindPlace(it.groupValues[1]) }
        near.find(s)?.let { return Command.FindPlace(it.groupValues[1]) }
        WorldTime.answer(s, now)?.let { return Command.Answer(it) }
        if (news.matches(s)) return Command.WebSearch("latest news")
        Units.convert(s)?.let { return Command.Answer(it) }
        Maths.evaluate(s)?.let { value ->
            return Command.Answer(if (value.isNaN() || value.isInfinite()) "That has no answer." else "That's ${Numbers.format(value)}.")
        }
        if (weather.containsMatchIn(s) && !s.startsWith("open", true)) {
            val city = weatherCity.find(s)?.groupValues?.get(1)?.trim()
            return Command.Weather(city, if (tomorrow.containsMatchIn(s)) Day.TOMORROW else Day.TODAY)
        }
        return null
    }

    private fun screen(s: String): Command? {
        val action = when {
            back.matches(s) -> ScreenAction.BACK
            home.matches(s) -> ScreenAction.HOME
            recents.matches(s) -> ScreenAction.RECENTS
            scrollDown.matches(s) -> ScreenAction.SCROLL_DOWN
            scrollUp.matches(s) -> ScreenAction.SCROLL_UP
            screenshot.matches(s) -> ScreenAction.SCREENSHOT
            shade.matches(s) -> ScreenAction.NOTIFICATIONS
            quick.matches(s) -> ScreenAction.QUICK_SETTINGS
            else -> null
        }
        if (action != null) return Command.Screen(action)
        // Android lets no app close another; the home screen is as near as it gets.
        if (close.matches(s)) return Command.Screen(ScreenAction.HOME)
        return tap.find(s)?.let { Command.Tap(it.groupValues[1]) }
    }

    private fun apps(s: String): Command? {
        settings.find(s)?.let { m ->
            val name = m.groupValues[1]
            if (name.isEmpty()) return Command.OpenPanel(Panel.ALL)
            return Command.OpenPanel(panels.firstOrNull { it.first.matches(name) }?.second ?: Panel.ALL)
        }
        website.find(s)?.let { return Command.OpenWebsite(it.groupValues[1].lowercase()) }
        open.find(s)?.let { return Command.OpenApp(it.groupValues[1]) }
        return null
    }

    private fun knowledge(s: String): Command? = if (question.matches(s)) Command.Ask(s) else null

    private fun String.orNull() = trim().ifEmpty { null }
}

object Text {
    private val spaces = Regex("\\s+")

    fun clean(raw: String): String = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFC)
        .replace("\u200D", "").replace("\u200C", "")
        .replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201C', '"').replace('\u201D', '"')
        .replace(spaces, " ").trim().trimEnd('.', '!', '।', ',').trim()
}
