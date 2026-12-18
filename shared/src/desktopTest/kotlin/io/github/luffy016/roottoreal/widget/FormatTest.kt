package io.github.luffy016.roottoreal.widget

import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {
    private val rude = Swigo.MOODS.getValue("frustrated").lines[0]
    private val shout = Swigo.MOODS.getValue("frustrated").lines[1]
    private val happy = Swigo.MOODS.getValue("happy").lines[0]

    @Test fun profanityOffUsesTheCleanLine() =
        assertEquals("YOU MENACE. DO YOUR SESSION. NOW.", Swigo.format(rude, "Idiot", "mx", "normal", profanity = false))

    @Test fun profanityOnUsesTheRealLine() =
        assertEquals("YOU ASSHOLE. DO YOUR SESSION, YOU MF.", Swigo.format(rude, "Idiot", "mx", "normal", profanity = true))

    @Test fun intensity() {
        assertEquals("Boss. the session. now.", Swigo.format(shout, "Boss", "mx", "calm", false))      // calm: no '!', no shouting
        assertEquals("Nice work. Look at you, Legend.", Swigo.format(happy, "Legend", "en", "calm", false))
        assertEquals("Yatta! Look at you, Legend!", Swigo.format(happy, "Legend", "mx", "normal", false))
        assertEquals("Yatta! Look at you, Legend!!", Swigo.format(happy, "Legend", "mx", "chaotic", false))
        assertEquals("WE DID IT!", Swigo.format(Swigo.CELEBRATE, "x", "en", "normal", false))          // normal: '!!!' -> '!'
    }

    @Test fun nicknameUppercasePlaceholder() =
        assertEquals("BOSS. THE SESSION. NOW!!", Swigo.format(shout, "Boss", "en", "chaotic", false)) // {N} = nickname in capitals
}
