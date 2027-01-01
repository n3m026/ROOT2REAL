package io.github.luffy016.roottoreal.hooks

/**
 * SWIGO's story, one short chapter at a time, unlocked by cleared floors. The first ones come fast (floors 0, 1, 2,
 * 4, 7), the rest spread over the plan, so there's always a next chapter a few floors ahead.
 */
object Story {
    val CHAPTERS = listOf(
        "The lantern in the dark" to "Before you came, I floated alone on floor zero, guarding a door nobody opened. Then you walked in with a plan. I'm SWIGO. I think I've been waiting for you.",
        "The pendant" to "You asked about my pendant. Honestly? I don't remember where it came from. It only glows when someone climbs. It glowed today.",
        "First footprints" to "The dust on these stairs hasn't moved in years, Boss. Your footprints are the first. I'm keeping count.",
        "A crack of light" to "The pendant cracked open a little tonight. Inside: a map, half burned. It shows the way up. The top is labelled REAL.",
        "The rule of the dungeon" to "An old note on the wall: \"The dungeon doesn't care how fast you climb. Only that you come back.\" I think it's my handwriting.",
        "Before" to "I remember something. I wasn't always a ghost. I was the one who stopped climbing. One missed day became two, then a month. I faded.",
        "Why I nag" to "So that's why I send reminders. Not to annoy you. I just know what the quiet feels like when nobody comes back.",
        "The cold lantern" to "We found another lantern today, cold. Someone climbed this far once. They left a journal: \"Tomorrow I'll do double.\" The journal ends there.",
        "Small is enough" to "Here's my secret, Boss: the days you only did five minutes kept the door open. Small days hold the whole tower up.",
        "Boss gates" to "The gates aren't walls. They're mirrors. Each one shows who you were on floor one, so you can see how far you came.",
        "The map fills in" to "Every floor you clear, the burned map mends a little. Tonight a river appeared on it. I didn't know the dungeon had water.",
        "The river of almost" to "The river is made of plans people almost started. It's very wide. We crossed it by walking, one floor at a time.",
        "The echo" to "On quiet floors I hear footsteps ahead of us. Not a monster. I think it's you, from later, already near the top.",
        "Longer, not harder" to "We're past the part where most people turn back. The stairs look the same as always. That's the trick: they never get harder, only longer.",
        "Half a key" to "The map says my pendant is half of a key. The other half waits at the door to REAL. I wonder what it opens.",
        "Tired days" to "Some days you climbed tired. I saw. Those floors count double in my book, whatever the XP says.",
        "The library" to "A floor full of books nobody read. You've read more than all of them now. The shelves lean toward you when you pass, I swear.",
        "Warm again" to "The cold lantern is warm again. Whoever left it came back to climb. Your light reached down the stairs.",
        "What REAL is" to "I asked the dungeon what REAL means. It showed me a window: a city I don't know, a morning, you with a bag, leaving. Is that your dream?",
        "Fear" to "You're scared of the last floors. So was I. Fear is just the dungeon checking whether you still want it. Answer by showing up.",
        "The long corridor" to "No gates for a while, only corridor. This is where streaks are made: quiet floors, the same small work. You're good at this now.",
        "Glow" to "The pendant glows all the time now, even while you sleep. It knows. It's counting down with you.",
        "The other half" to "We found the other half of the key! It was never at the top. It was in every floor you cleared, a sliver at a time.",
        "The ordinary day" to "I remember the day I stopped. It wasn't a bad day. It was an ordinary one, when I said \"tomorrow\". You keep saying \"today\".",
        "The last gates" to "The final gates are in sight. They aren't bigger than the others. You are.",
        "City lights" to "From here the window to REAL is always in view. I can see the city lights. Do you see them too?",
        "The door" to "The door to REAL has no handle. The key fits. It turns a little with every floor you clear.",
        "Thank you" to "Whatever happens at the top, Boss: you came back every time. That's the thing I couldn't do. Watching you did it for me.",
        "Less of a ghost" to "I feel less like a ghost lately. The pendant is warm and so am I. Climbing with someone undoes the fade, I think.",
        "REAL" to "The door opens. It's bright, and it's yours. I'll be right here if you ever want to climb something again, Boss.",
    )

    /** Cleared floors needed for chapter [i] (0-based) in a plan of [duration] floors. */
    fun unlockAt(i: Int, duration: Int): Int {
        val early = listOf(0, 1, 2, 4, 7)
        if (i < early.size) return early[i]
        val end = maxOf(8, duration * 95 / 100)
        return 7 + (end - 7) * (i - 4) / (CHAPTERS.size - 5)
    }

    fun unlocked(cleared: Int, duration: Int): Int = CHAPTERS.indices.count { unlockAt(it, duration) <= cleared }
}
