package io.github.luffy016.roottoreal.hooks

import kotlinx.datetime.LocalDate
import kotlin.random.Random

/**
 * Chests, coins and the shop. Every quest gives coins and a chest; what's inside varies (the pull of the unknown),
 * but the pity rule guarantees a rare one at least every [PITY] + 1 chests. Nothing here can be bought with money.
 */
object Rewards {
    /** Something for the shop or a chest. [kind]: outfit (SWIGO wears it), skin (the Android widget), look (an app theme). */
    data class Item(val id: String, val kind: String, val name: String, val price: Int)

    val OUTFITS = listOf(
        Item("halo", "outfit", "Halo", 150), Item("party", "outfit", "Party hat", 150), Item("blossom", "outfit", "Blossom crown", 200),
        Item("phones", "outfit", "Headphones", 200), Item("wizard", "outfit", "Wizard hat", 250), Item("crown", "outfit", "Crown", 300),
    )
    val SKINS = listOf(Item("neon", "skin", "Neon widget", 200), Item("sakura", "skin", "Sakura widget", 200), Item("gold", "skin", "Gold widget", 250))
    val LOOKS = listOf(Item("sakuranight", "look", "Sakura Night", 400), Item("arcade", "look", "Neon Arcade", 400))
    fun item(id: String?) = (OUTFITS + SKINS + LOOKS).firstOrNull { it.id == id }

    const val PITY = 7
    const val QUEST_COINS = 10
    const val FREEZE_PRICE = 50
    const val MAX_FREEZES = 3
    const val DOUBLE_MINUTES = 60

    /**
     * What's in one chest. Common (70%): coins or XP. Uncommon (18%): a streak freeze. Rare (12%, or forced by the pity
     * rule or a [big] chest): a cosmetic you don't own yet, or a double-XP hour. Returns the rewards and whether it was rare.
     */
    fun roll(s: HookState, rnd: Random, skins: Boolean, big: Boolean = false): Pair<List<Reward>, Boolean> {
        val p = rnd.nextInt(100)
        val rare = big || s.sinceRare >= PITY || p < 12
        val r = when {
            rare -> {
                val pool = (OUTFITS + if (skins) SKINS else emptyList()).filter { it.id !in s.owned }
                if (pool.isNotEmpty() && (big || rnd.nextBoolean())) Reward("item", item = pool[rnd.nextInt(pool.size)].id) else Reward("double", DOUBLE_MINUTES)
            }
            p < 30 -> if (s.freezes < MAX_FREEZES) Reward("freeze", 1) else Reward("coins", 50)
            rnd.nextBoolean() -> Reward("coins", 10 + rnd.nextInt(21))
            else -> Reward("xp", 10 + rnd.nextInt(21))
        }
        return listOfNotNull(r, if (big) Reward("coins", 100) else null) to rare
    }

    /** Puts rewards in the bag. XP is not here: it goes in the XP ledger. An item already owned turns into coins. */
    fun apply(s: HookState, rewards: List<Reward>, rare: Boolean, now: Long): HookState = rewards.fold(s.copy(sinceRare = if (rare) 0 else s.sinceRare + 1)) { a, r ->
        when (r.type) {
            "coins" -> a.copy(coins = a.coins + r.amount)
            "freeze" -> if (a.freezes < MAX_FREEZES) a.copy(freezes = a.freezes + 1) else a.copy(coins = a.coins + FREEZE_PRICE)
            "item" -> if (r.item in a.owned) a.copy(coins = a.coins + (item(r.item)?.price ?: 100) / 2) else a.copy(owned = a.owned + r.item!!)
            "double" -> a.copy(doubleUntil = maxOf(a.doubleUntil, now) + r.amount * 60_000L)
            else -> a
        }
    }

    fun words(r: Reward): String = when (r.type) {
        "coins" -> "+${r.amount} coins"
        "xp" -> "+${r.amount} XP"
        "freeze" -> "Streak freeze"
        "double" -> "Double XP for ${r.amount} minutes"
        "item" -> "New: ${item(r.item)?.name ?: r.item}"
        else -> r.type
    }

    /** Buys [it] if affordable; a freeze is bought by passing null. Returns the new state, or null when it can't be bought. */
    fun buy(s: HookState, it: Item?): HookState? = when {
        it == null -> if (s.coins >= FREEZE_PRICE && s.freezes < MAX_FREEZES) s.copy(coins = s.coins - FREEZE_PRICE, freezes = s.freezes + 1) else null
        it.id in s.owned || s.coins < it.price -> null
        else -> s.copy(coins = s.coins - it.price, owned = s.owned + it.id)
    }

    /** Today's side quest: one a day, the same all day, gone at day end. [goal] in its own unit. */
    data class Bonus(val id: String, val title: String, val goal: Int)

    private val BONUSES = listOf(
        Bonus("cards", "Answer 10 training cards", 10), Bonus("early", "Finish a quest before noon", 1), Bonus("two", "Finish 2 quests", 2),
        Bonus("focus", "Focus for 10 minutes", 1), Bonus("journal", "Write a journal note", 1), Bonus("floor", "Clear the whole floor", 1),
    )

    /** Picked from the date, so it's the same on every screen all day. Cards only when the roadmap has questions. */
    fun bonusFor(date: LocalDate, hasCards: Boolean): Bonus {
        val pool = BONUSES.filter { hasCards || it.id != "cards" }
        return pool[((date.toEpochDays() * 7 + 3) % pool.size).toInt().let { if (it < 0) it + pool.size else it }]
    }
}
