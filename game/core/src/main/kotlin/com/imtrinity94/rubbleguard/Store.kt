package com.imtrinity94.rubbleguard

import com.badlogic.gdx.utils.Base64Coder
import java.util.Calendar
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Progress kept between games. The names match the web game's save, so its progress codes work here too. */
@Serializable
class Store {
    var best = 0; var hordeBest = 0; var godBest = 0; var angelBest = 0; var extremeBest = 0
    var open = 1; var medals = 0; var veteran = 0; var storySeen = false
    var sound = true; var music = true; var swap = false; var haptics = true
    var diff = "medium"; var paint = 1; var paints = listOf(1); var newsreel = false
    var eggGold = 0; var eggRelay = 0
    var ups = mapOf<String, Int>(); var stars = mapOf<String, Int>(); var stats = mapOf<String, Int>(); var feats = mapOf<String, Int>()
    var trophies = mapOf<String, Long>(); var log = listOf<LogEntry>(); var daily: Daily? = null

    fun stat(k: String) = stats[k] ?: 0
    fun starsOf(map: Int) = stars["m$map"] ?: 0
    fun starTotal() = (1..MAPS.size).sumOf { Integer.bitCount(starsOf(it)) }
    fun log(e: LogEntry) { log = (listOf(e) + log).take(50); stats = stats + ("games" to stat("games") + 1) }
    fun dailyFor(date: Int) = daily?.takeIf { it.date == date } ?: Daily(date).also { daily = it }

    fun toJson() = JSON.encodeToString(serializer(), this)
    fun toCode() = String(Base64Coder.encode(toJson().toByteArray()))

    companion object {
        fun read(json: String?): Store = json?.takeIf { it.isNotBlank() }?.let { runCatching { JSON.decodeFromString(serializer(), it) }.getOrNull() }?.also { it.tidy() } ?: Store()
        fun fromCode(code: String): Store? = runCatching { JSON.decodeFromString(serializer(), String(Base64Coder.decode(code.trim().replace(Regex("\\s"), "")))) }.getOrNull()?.also { it.tidy() }
    }
    private fun tidy() {
        paints = (paints + 1).distinct().filter { it in PAINTS.indices }
        if (paint !in PAINTS.indices) paint = 1
        if (diff !in DIFFICULTY) diff = "medium"
        open = open.coerceIn(1, MAPS.size); medals = medals.coerceAtLeast(0)
        while (open < MAPS.size && starsOf(open) and 1 != 0) open++ // maps added since
        if (best > 0 || open > 1) veteran = 1
    }
}
@Serializable class Daily(val date: Int, var best: Int = 0, var done: Boolean = false)
@Serializable class LogEntry(val t: Long, val m: String, val n: Int, val p: Int, val w: Int = 0, val f: String = "medium", val c: Int = 0)

val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true; isLenient = true }

fun today(): Int = Calendar.getInstance().let { it.get(Calendar.YEAR) * 10000 + (it.get(Calendar.MONTH) + 1) * 100 + it.get(Calendar.DAY_OF_MONTH) }

/** One trophy: how to earn it and how far along the player is. [steps] above 1 means it counts up. */
class Trophy(val key: String, val name: String, val how: String, val steps: Int, val picture: String, val hidden: Boolean = false, val value: (Store) -> Int)
private fun feat(k: String): (Store) -> Int = { it.feats[k] ?: 0 }
val TROPHIES = listOf(
    Trophy("first_blood", "First Blood", "Destroy your first enemy tank.", 1, "line") { it.stat("kills") },
    Trophy("yard_secured", "Yard Secured", "Clear map 1.", 1, "hero") { it.starsOf(1) and 1 },
    Trophy("bring_them_home", "Bring Them Home", "Bring a prisoner group back to base.", 1, "shed_full") { it.stat("rescued") },
    Trophy("full_barrel", "Full Barrel", "Reach gun level 4 by collecting Gun upgrades.", 1, "hero3", value = feat("full_barrel")),
    Trophy("daily_duty", "Daily Duty", "Clear a daily challenge.", 1, "scout") { it.stat("dailies") },
    Trophy("walk_on_water", "Walk on Water", "Cross water in a hover tank.", 1, "drop_hover", value = feat("walk_on_water")),
    Trophy("monster_made", "Monster Made", "Turn into a monster tank with Gun upgrades.", 1, "monster", value = feat("monster_made")),
    Trophy("monster_hunter", "Monster Hunter", "Destroy an enemy monster tank.", 1, "boss") { it.stat("bosses") },
    Trophy("guardian_angel", "Guardian Angel", "Rescue the angel tank from its wreck.", 1, "angel", value = feat("guardian_angel")),
    Trophy("perfect_orders", "Perfect Orders", "Earn all three stars on one map.", 1, "drop_upgrade") { s -> if ((1..MAPS.size).any { s.starsOf(it) == 7 }) 1 else 0 },
    Trophy("lone_wolf", "Lone Wolf", "Clear a map on your last tank.", 1, "hero1", value = feat("lone_wolf")),
    Trophy("crowned", "Crowned", "Collect the ultra-rare crown.", 1, "drop_extreme", value = feat("crowned")),
    Trophy("ghostbuster", "Ghostbuster", "Destroy 25 ghost tanks.", 25, "ghost") { it.stat("ghosts") },
    Trophy("the_valley_holds", "The Valley Holds", "Clear map 8 and hold the relay.", 1, "relay") { it.starsOf(8) and 1 },
    Trophy("last_one_standing", "Last One Standing", "Reach wave 10 in Last stand.", 1, "drop_fortify", value = feat("last_one_standing")),
    Trophy("hard_target", "Hard Target", "Clear a map on Hard.", 1, "heavy", value = feat("hard_target")),
    Trophy("scrap_dealer", "Scrap Dealer", "Destroy 500 enemy tanks.", 500, "gunner") { it.stat("kills") },
    Trophy("week_of_duty", "Week of Duty", "Clear 7 daily challenges.", 7, "drop_jam") { it.stat("dailies") },
    Trophy("fortress_breaker", "Fortress Breaker", "Destroy a Fortress.", 1, "fortress") { it.stat("forts") },
    Trophy("no_one_left_behind", "No One Left Behind", "Bring 50 prisoner groups home.", 50, "shed_open") { it.stat("rescued") },
    Trophy("tank_graveyard", "Tank Graveyard", "Destroy 2500 enemy tanks.", 2500, "drop_strike") { it.stat("kills") },
    Trophy("colossus_down", "Colossus Down", "Clear map 16 and bring down the Iron Colossus.", 1, "miner") { it.starsOf(16) and 1 },
    Trophy("highly_decorated", "Highly Decorated", "Earn 48 mission stars.", 48, "drop_armour") { it.starTotal() },
    Trophy("the_goat", "The Goat", "Find the prisoner nobody expected.", 1, "goat", true, feat("goat")))
