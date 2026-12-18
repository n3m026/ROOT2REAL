package io.github.luffy016.roottoreal.widget

import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.nowMs

import kotlin.random.Random

/** One line of dialogue: mixed EN+JP, English, romaji, and an optional clean variant used while profanity is off. */
class Line(val mx: String, val en: String, val jp: String, val clean: String? = null)

/** A widget mood: nicknames and lines (its animation is Clips.mood(key)). Source of truth: widget/app.js MOODS. */
class Mood(val key: String, val label: String, val nicks: List<String>, val lines: List<Line>)

object Swigo {
    val MOODS = listOf(
        Mood("happy", "Happy · Cool Boss", listOf("Boss", "Legend", "Superstar"), listOf(
            Line("Yatta! Look at you, {n}!", "Nice work! Look at you, {n}!", "Yatta! Sugoi ne, {n}!"),
            Line("Ehehe~ That's my {n}!", "Hehe, that's my {n}!", "Ehehe~ Ore no {n} da!"))),
        Mood("angry", "Angry · Baka", listOf("Baka", "Dummy"), listOf(
            Line("BAKA! You know what needs to be done!", "Hey! You know what needs to be done!", "BAKA! Yaru koto wakatteru deshou!"),
            Line("Mouuuu! Open your session!", "Ugh! Open your session!", "Mouuuu! Session hiraite!"))),
        Mood("frustrated", "Frustrated · Chaos", listOf("Idiot", "You menace"), listOf(
            Line("YOU ASSHOLE. DO YOUR SESSION, YOU MF.", "YOU ABSOLUTE IDIOT. DO YOUR SESSION.", "BAKA BAKA BAKA! SESSION. IMA!", "YOU MENACE. DO YOUR SESSION. NOW."),
            Line("BOSS. THE SESSION. NOW.", "{N}. THE SESSION. NOW.", "BOSS. SESSION. IMA SUGU."))),
        Mood("sleepy", "Sleepy", listOf("Sleepyhead"), listOf(
            Line("Oyasumi~ {n}, even stars need sleep.", "Good night~ {n}, even stars need sleep.", "Oyasumi~ {n}, hoshi mo nemuru no yo."))),
        Mood("focused", "Focused", listOf("Soldier", "Champion"), listOf(
            Line("Yoshi! No distractions.", "Alright! No distractions, {n}.", "Yoshi! Shuuchuu da, {n}!"))),
        Mood("proud", "Proud", listOf("My genius", "Big Boss"), listOf(
            Line("Sugoi! I'm genuinely proud of you.", "Amazing! I'm genuinely proud of you, {n}.", "Sugoi! Hontou ni hokorashii yo, {n}."))),
        Mood("celebrating", "Celebrating", listOf("THE GOAT"), listOf(
            Line("YATTA!!! WE DID IT!", "WE DID IT!!!", "YATTA!!! YARIMASHITA!"))),
        Mood("comeback", "Comeback", listOf("Senpai", "You little rascal"), listOf(
            Line("OKAERIII, BOSS!", "WELCOME BACK, {n}!", "OKAERI NASAI, {n}!"))),
        Mood("curious", "Curious", listOf("Boss"), listOf(
            Line("Nani?! What's this?", "Huh?! What's this?", "Nani kore?! Nani nani?"))),
    ).associateBy { it.key }

    val PATS = listOf(
        Line("Ehehe~ more pats, {n}!", "Hehe, more pats, {n}!", "Ehehe~ moto moto, {n}!"),
        Line("Nyaa~ ...don't stop.", "Mmm... don't stop.", "Nyaa~ yamenai de..."),
        Line("H-hey! ...okay, one more.", "H-hey! ...okay, one more.", "Chotto! ...mou ikkai."),
    )
    val CELEBRATE = Line("YATTA!!! WE DID IT!", "WE DID IT!!!", "YATTA!!! YARIMASHITA!")
    val QUEST_DONE = Line("YATTA! {xp}! Next one, {n}!", "Quest done! {xp}! Next one, {n}!", "Yatta! {xp}! Tsugi mo ne, {n}!")
    val ALL_DONE = Line("ALL DONE! Nothing left, {n}!", "ALL DONE! Nothing left, {n}!", "ZENBU OWATTA! {n}!")

    const val CELEBRATE_MS = 2400L

    private fun prefs() = store("swigo")

    // ---- settings (defaults chosen by the owner: mixed, normal, clean) ----
    fun lang() = prefs().getString("lang", "mx")!!          // mx | en | jp
    fun intensity() = prefs().getString("inten", "normal")!! // calm | normal | chaotic
    fun profanity() = prefs().getBoolean("prof", false)
    fun moodOverride() = prefs().getString("mood", "auto")!!
    fun pats() = prefs().getInt("pats", 0)
    fun set(key: String, value: Any) = prefs().edit().apply {
        when (value) { is String -> putString(key, value); is Boolean -> putBoolean(key, value); is Int -> putInt(key, value) }
        remove("line") // re-pick the line so the change shows at once
    }.apply()

    fun format(l: Line, nick: String) = format(l, nick, lang(), intensity(), profanity())

    /** Formats a line per language, profanity and intensity (handoff §6). Pure, so it is unit-tested. */
    fun format(l: Line, nick: String, lang: String, intensity: String, profanity: Boolean): String {
        var t = when (lang) { "en" -> l.en; "jp" -> l.jp; else -> l.mx }
        if (!profanity && l.clean != null) t = l.clean
        t = t.replace("{n}", nick).replace("{N}", nick.uppercase())
        return when (intensity) {
            "calm" -> t.replace(Regex("!+"), ".").let { if (it == it.uppercase()) it.first() + it.drop(1).lowercase() else it }
            "normal" -> t.replace(Regex("!{2,}"), "!")
            else -> t.replace(Regex("[.!]+$"), "") + "!!"
        }
    }

    /** The mood's line and nickname stay put until the mood changes, so the bubble doesn't reshuffle on every refresh. */
    fun lineFor(mood: Mood): Pair<String, String> {
        val p = prefs()
        val saved = p.getString("line", null)?.split('|')
        if (saved != null && saved.size == 3 && saved[0] == mood.key) {
            val l = mood.lines.getOrNull(saved[1].toInt()); if (l != null) return format(l, saved[2]) to saved[2]
        }
        val i = Random.nextInt(mood.lines.size); val nick = mood.nicks.random()
        p.edit().putString("line", "${mood.key}|$i|$nick").apply()
        return format(mood.lines[i], nick) to nick
    }

    // ---- reactions: a short clip + line after a tap, shown until [until] ----
    data class Temp(val clip: String, val text: String, val until: Long)

    fun temp(now: Long = nowMs()): Temp? {
        val p = prefs(); val until = p.getLong("tempUntil", 0)
        if (now >= until) return null
        return Temp(p.getString("tempClip", "pat")!!, p.getString("tempText", "")!!, until)
    }

    fun setTemp(clip: String, line: Line, ms: Long, vars: Map<String, String> = emptyMap()) {
        val nick = prefs().getString("line", null)?.split('|')?.getOrNull(2) ?: "Boss"
        val text = vars.entries.fold(format(line, nick)) { t, (k, v) -> t.replace("{$k}", v) }
        prefs().edit().putString("tempClip", clip).putString("tempText", text).putLong("tempUntil", nowMs() + ms).apply()
    }

    /**
     * A world event SWIGO remembers for a while (castle conquered, floor cleared, achievement...). The widget shows it
     * as a still pose with its line until it expires. [key] dedupes: the same event never fires twice, so refreshes
     * and re-opened screens can't repeat it.
     */
    fun event(key: String, mood: String, line: Line, hours: Int = 3, vars: Map<String, String> = emptyMap()) {
        val p = prefs()
        if (p.getString("eventKeys", "")!!.split('|').contains(key)) return
        val nick = p.getString("line", null)?.split('|')?.getOrNull(2) ?: "Boss"
        val text = vars.entries.fold(format(line, nick)) { t, (k, v) -> t.replace("{$k}", v) }
        val keys = (listOf(key) + p.getString("eventKeys", "")!!.split('|').filter { it.isNotEmpty() }).take(200).joinToString("|")
        p.edit().putString("eventKeys", keys).putString("eventMood", mood).putString("eventText", text)
            .putLong("eventUntil", nowMs() + hours * 3_600_000L).apply()
    }

    /** The current world event, if one is still fresh: (mood key, text). */
    fun activeEvent(now: Long = nowMs()): Pair<String, String>? {
        val p = prefs()
        if (now >= p.getLong("eventUntil", 0)) return null
        return p.getString("eventMood", "happy")!! to p.getString("eventText", "")!!
    }

    val CAMP = Line("Resting at camp. I'll keep watch, {n}.", "Resting at camp. I'll keep watch, {n}.", "Camp de yasumi. Mimamotteru yo, {n}.")
    val FLOOR_CLEARED = Line("Floor {floor} cleared! YATTA! Rest up, {n}.", "Floor {floor} cleared! Rest up, {n}.", "Floor {floor} kuria! Yasunde ne, {n}.")
    val CASTLE_CONQUERED = Line("{castle} is OURS! The banner flies, {n}!", "{castle} conquered! The banner is yours, {n}!", "{castle} seifuku! Hata ga tatta yo, {n}!")
    val REGION_FOUND = Line("Nani?! A new region: {castle}!", "A new region appears: {castle}!", "Atarashii chiiki: {castle}!")
    val TRAINING_DONE = Line("Training done! {right} right. Sugoi brain, {n}!", "Training done! {right} right. Big brain, {n}!", "Training owari! {right} seikai!")
    val ACHIEVEMENT = Line("New trophy: {title}! Ehehe~", "New trophy: {title}!", "Atarashii trophy: {title}!")

    /** What the widget last showed, so a tap can react to the current mood without reloading everything. */
    fun remember(mood: String, level: Int, xpLeft: Int) =
        prefs().edit().putString("shownMood", mood).putInt("shownLevel", level).putInt("shownXpLeft", xpLeft).apply()

    class Reaction(val clip: String, val line: Line, val ms: Long)

    const val COMBO_WINDOW_MS = 6_000L

    /**
     * How SWIGO answers a touch. [zone]: head, tail or pendant. [combo]: taps in a row within [COMBO_WINDOW_MS].
     * [patNo]: this pat's lifetime number. Pure, so the whole personality is unit-tested.
     */
    fun reaction(zone: String, combo: Int, mood: String, patNo: Int): Reaction = when {
        zone == "tail" -> Reaction("tail", TAIL.random(), 1600)
        zone == "pendant" -> Reaction("pendant", PENDANT, 2600)
        mood == "sleepy" -> Reaction("sleepy", SLEEPY_PAT, 2000)
        (mood == "angry" || mood == "frustrated") && combo < 3 -> Reaction("nope", NOPE.random(), 2000)
        (mood == "angry" || mood == "frustrated") && combo == 3 -> Reaction("pat", GIVE_IN, 2200)
        combo >= 7 -> Reaction("dizzy", DIZZY.random(), 2600)
        patNo % 50 == 0 -> Reaction("love", MILESTONE, 3000)
        combo >= 4 -> Reaction("love", LOVE.random(), 2400)
        else -> Reaction("pat", PATS.random(), 1800)
    }

    /** Handles a touch: counts combos and pats, picks the reaction, stores it. Returns how long it shows. */
    fun touch(zone: String, now: Long = nowMs()): Long {
        val p = prefs()
        val combo = if (now - p.getLong("tapAt", 0) < COMBO_WINDOW_MS) p.getInt("combo", 0) + 1 else 1
        val patNo = pats() + if (zone == "head") 1 else 0
        val r = reaction(zone, combo, p.getString("shownMood", "happy")!!, patNo)
        p.edit().putLong("tapAt", now).putInt("combo", if (r.clip == "dizzy") 0 else combo).putInt("pats", patNo).apply()
        val level = p.getInt("shownLevel", 1)
        setTemp(r.clip, r.line, r.ms, mapOf("c" to "$patNo", "lv" to "$level", "next" to "${level + 1}", "left" to "${p.getInt("shownXpLeft", 0)}"))
        return r.ms
    }

    val TAIL = listOf(
        Line("KYAA! Not the tail!", "HEY! Not the tail!", "KYAA! Shippo wa dame!"),
        Line("Oi oi, hands off the tail, {n}!", "Hands off the tail, {n}!", "Oi oi, shippo sawaranaide, {n}!"),
    )
    val PENDANT = Line("My pendant says: LV {lv}, {left} XP to LV {next}!", "Pendant check: level {lv}, {left} XP to level {next}!", "Pendant: LV {lv}, ato {left} XP de LV {next}!")
    val SLEEPY_PAT = Line("Mmm... five more minutes...", "Mmm... five more minutes...", "Mmm... ato go-fun...")
    val NOPE = listOf(
        Line("No pats until you open a session, {n}!", "No pats until you start a session, {n}!", "Session hiraku made nade nade kinshi, {n}!"),
        Line("Hmph. Earn those pats first, BAKA.", "Hmph. Earn those pats first.", "Fun! Mazu wa benkyou, BAKA."),
    )
    val GIVE_IN = Line("...Fine. ONE pat. Then work!", "...Fine. ONE pat. Then work!", "...Shou ga nai. Ikkai dake. Sorekara benkyou!")
    val DIZZY = listOf(
        Line("S-stop! Everything's spinning~", "S-stop! Everything's spinning!", "Y-yamete~ me ga mawaru~"),
        Line("Too many pats! Go study, {n}!", "Too many pats! Go study, {n}!", "Nade sugi! Benkyou shite, {n}!"),
    )
    val LOVE = listOf(
        Line("Ehehe~ okay okay, I love you too, {n}!", "Hehe, okay okay, I love you too, {n}!", "Ehehe~ wakatta wakatta, daisuki da yo, {n}!"),
        Line("Kyun~ my heart can't take this!", "My heart can't take this!", "Kyun~ mune ga...!"),
    )
    val MILESTONE = Line("That's pat #{c}! You're my favourite human.", "That's pat #{c}! You're my favourite human.", "{c}-kaime no nade nade! Ichiban suki na ningen da yo.")
    val UNDO = Line("Eh? Taking it back?", "Wait, taking it back?", "Eh? Torikesu no?")
    val STREAK = Line("STREAK +1! {s} days, {n}!", "Streak saved! {s} days, {n}!", "Streak keep! {s}-nichi da yo, {n}!")
    val OPEN_APP = Line("Open the app for this one, {n}!", "Open the app for this one, {n}!", "App de yatte ne, {n}!")
}
