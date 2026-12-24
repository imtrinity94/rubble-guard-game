package com.imtrinity94.rubbleguard

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
class Tank(val id: Int, val kind: String, var x: Float, var y: Float, var dir: Int) {
    var speed = 2.5f; var hp = 1; var max = 0; var cool = 30; var think = 0; var arrive = 0; var armour = 0; var walk = 0f
    var moving = false; var flash = 0; var recoil = 0; var carrier = false; var friend = false; var life = 0; var keep = false
    var gun = 0; var seen = 0; var hover = 0; var slide = 0; var aim = 0f; var stuck = 0; var age = 0
    @Transient var route: ShortArray? = null
    val hero get() = kind == "hero"
    val foe get() = !hero && !friend
    val ours get() = hero || friend
}
@Serializable class Shell(var x: Float, var y: Float, val dir: Int, val v: Float, val dmg: Int, val from: Int, val ours: Boolean, val byHero: Boolean, val byFriend: Boolean, val steel: Boolean, var dead: Boolean = false)
@Serializable class Drop(val kind: String, var x: Float, var y: Float, var life: Int = 900)
@Serializable class Shed(var x: Float, var y: Float, var full: Boolean = true, var goat: Boolean = false) { val c get() = (x / T).toInt(); val r get() = (y / T).toInt() }
@Serializable class Mine(var x: Float, var y: Float, var arm: Int, var dead: Boolean = false)
@Serializable class Strike(var sx: Float, var sy: Float, var x: Float, var y: Float, var life: Int = 120)
@Serializable class Wreck(var x: Float, var y: Float, var hold: Int = 0)
@Serializable class Plane(var y: Float, val dir: Int, val foe: Boolean, var t: Int = 0, val max: Int = 70)
@Serializable class Gun(val dx: Float, val dy: Float, var hp: Int, var cool: Int, var a: Float = PI.toFloat())
@Serializable class Fortress(var x: Float, var y: Float, var vx: Float, var flash: Int, val guns: List<Gun>)
@Serializable class Dam(var phase: Int = 0, var t: Int = 0, var row: Int = 0, var cells: List<Int> = listOf())
class Mission(val text: String, val done: Boolean)

/** What the rules tell the outside: things to show, play and remember. */
interface Show {
    fun sound(name: String) {}
    fun puff(kind: String, x: Float, y: Float, n: Int, r: Float) {}
    fun chips(kind: String, x: Float, y: Float, n: Int) {}
    fun boom(x: Float, y: Float, big: Boolean) {}
    fun muzzle(x: Float, y: Float, dir: Int, big: Boolean) {}
    fun spark(x: Float, y: Float) {}
    fun points(n: Int, x: Float, y: Float) {}
    fun tracks(t: Tank) {}
    fun shake(n: Float) {}
    fun rumble(ms: Int) {}
    fun rubble(x: Float, y: Float) {}
    /** Walls, water or the floor changed. */
    fun changed() {}
    fun tally(k: String, n: Int = 1) {}
    fun feat(k: String) {}
    fun medal(egg: Boolean) {}
    fun finished() {}
}

/** The same numbers for the same seed, so a map always gets the same ice, mud and sheds. */
class SeededRandom(seed: Long) {
    private var s = seed and 0xffffffffL
    fun next(): Double { s = (s * 1664525 + 1013904223) and 0xffffffffL; return s / 4294967296.0 }
    fun <A> pick(l: List<A>) = l[(next() * l.size).toInt()]
}

fun rnd(a: Float, b: Float) = a + Random.nextFloat() * (b - a)
fun chance(p: Float) = Random.nextFloat() < p
fun clock(ticks: Int): String { val c = (ticks + 59) / 60; return if (c > 59) "${c / 60}:${(c % 60).toString().padStart(2, '0')}" else "${c}s" }

/** The whole battle and its rules. One call to [step] is 1/60 of a second. Everything not marked Transient is saved. */
@Serializable
data class Entry(val score: Int, val lives: Int, val level: Int, val fast: Boolean, val mon: Boolean, val gunUps: Int, val xt: Int, val crew: Int, val saved: Int, val homeTotal: Int, val angelLost: Boolean)

@Serializable
class World {
    var cols = 13; var rows = 15
    /** Tiles closed off in both lower corners, across and up, because the on-screen buttons lie over them. Set before a map starts. */
    var cornerC = 0; var cornerR = 0
    /** 1 when the map was checked for a way round the closed corners. Battles saved by 0.19.4 have 0 and can be shut in. */
    var wayOut = 0
    fun inCorner(c: Int, r: Int) = r >= rows - cornerR && (c < cornerC || c >= cols - cornerC)
    val mid get() = cols shr 1
    val w get() = cols * T
    val h get() = rows * T
    val gw get() = cols * 4
    val gh get() = rows * 4
    val bx get() = mid * T
    val by get() = (rows - 1) * T

    var demo = false; var stage = 1; var score = 0; var lives = 3; var level = 0
    /** Extreme mode: the four-gun tank and the platinum base for the whole battle. Always together with [god] and [horde]. */
    var extreme = false
    var horde = false; var god = false; var angelMode = false; var daily = 0; var dailyNight = false; var dailyWeather = ""; var diffKey = "medium"
    var ups = mapOf<String, Int>()
    var grid = ByteArray(0); var wear = ByteArray(0); var floor = ByteArray(0); var bridgeDir = ByteArray(0)
    var trees = listOf<Int>() // row * 100 + column
    var tanks = mutableListOf<Tank>(); var shells = mutableListOf<Shell>(); var drop: Drop? = null; var queue = mutableListOf<String>()
    var sheds = mutableListOf<Shed>(); var mines = mutableListOf<Mine>(); var strikes = mutableListOf<Strike>()
    var wreck: Wreck? = null; var plane: Plane? = null; var fortress: Fortress? = null; var dam: Dam? = null
    var t = 0; var made = 0; var tries = 0; var spawnIn = 40; var jam = 0; var fort = 0; var titan = 0; var bossDue = 0; var frozen = 0
    var fortDue = false; var fortIn = 0; var carry = 0; var mapDeaths = 0; var mapSaved = 0; var strikeDue = 0; var dark = false; var colossus = false; var forts = 0; var monsters = 0
    var specIn = 240; var artyAt = 0; var waveBoss = 0; var back = 0; var relay = true; var endIn = 0; var won = false
    var night = false; var weather = ""; var storm = 0; var stormIn = 900; var ring0 = 0; var startCount = 10
    var xt = 0; var xwave = 0; var xkills = 0; var bossIn = 0
    var fast = false; var mon = false; var gunUps = 0; var hover = 0; var rescued = false; var angelLost = false; var cheated = false
    var saved = 0; var homeTotal = 0; var crew = 0; var prank = 0; var startLives = 3; var sigT = 0; var sig = false; var ids = 1
    var entry: Entry? = null
    @Transient var note = ""; @Transient var sub = ""; @Transient var noteT = 0; @Transient var noteMax = 1; @Transient var noteId = 0
    @Transient var show: Show = object : Show {}
    @Transient var dir = -1
    @Transient var fire = false

    val d get() = DIFFICULTY[if (daily != 0) "medium" else diffKey] ?: DIFFICULTY.getValue("medium")
    private fun up(k: String) = if (daily != 0) 0 else ups[k] ?: 0
    val monster get() = god || xt > 0 || mon
    fun big(t: Tank) = if (t.hero) monster else t.kind == "boss" || t.friend
    val hero get() = tanks.find { it.hero }
    fun hovers(t: Tank) = if (t.hero) hover > 0 else t.hover > 0
    val mapsMode get() = !horde && !demo
    val left get() = queue.size + tanks.count { it.foe }
    /** Which hand-made map this is, from 1, in the map-based modes only; the set pieces hang off this. */
    val special get() = if (!horde && !god && !demo) (stage - 1) % MAPS.size + 1 else 0
    private fun has(piece: String) = special > 0 && piece in PIECES[special - 1]
    /** How far past the first 16 maps this is; enemies get a little stronger along the way. */
    private fun late(n: Int) = if (horde || demo) 0 else (min(n, MAPS.size) - 16).coerceAtLeast(0)
    /** Fortresses this map still has to send. It can't be won before. */
    private val fortsOwed get() = (if (has("twins")) 2 else if (has("colossus") || has("fortress")) 1 else 0) - max(forts, if (colossus) 1 else 0)
    val modeName get() = if (daily != 0) "Daily challenge" else if (extreme) "Extreme mode" else if (god) "God mode" else if (horde) "Last stand" else if (angelMode) "Angel mode" else "Maps"

    fun say(s: String) = sayTwo(s, "", 110)
    fun sayTwo(a: String, b: String, n: Int = 200) { note = a; sub = b; noteT = n; noteMax = n; noteId++ }
    private fun sound(s: String) { if (!demo) show.sound(s) }
    private fun tally(k: String, n: Int = 1) { if (!demo && !cheated) show.tally(k, n) }
    private fun feat(k: String) { if (!demo && !cheated) show.feat(k) }

    /* ---- the grid ---- */
    fun at(i: Int, j: Int): Int = if (i < 0 || j < 0 || i >= gw || j >= gh) -1 else grid[j * gw + i].toInt()
    private fun cell(v: Float) = floor(v / Q).toInt()
    fun under(x: Float, y: Float) = at(cell(x), cell(y))
    private fun set(i: Int, j: Int, v: Int) { if (i in 0 until gw && j in 0 until gh) grid[j * gw + i] = v.toByte() }
    private fun fill(x: Int, y: Int, fw: Int, fh: Int, v: Int) { for (j in y / Q until (y + fh) / Q) for (i in x / Q until (x + fw) / Q) set(i, j, v) }
    fun inRing(i: Int, j: Int) = j * Q >= by - 32 && i * Q >= bx - 32 && i * Q < bx + 96
    fun ringWalls(v: Int) {
        // cells under a tank are left open so nobody gets walled in
        for (j in (by - 32) / Q until gh) for (i in (bx - 32) / Q until (bx + 96) / Q) {
            val n = j * gw + i; val x = i * Q + 8; val y = j * Q + 8
            if (grid[n].toInt() == BASE || tanks.any { abs(it.x - x) < 39 && abs(it.y - y) < 39 }) continue
            grid[n] = v.toByte(); wear[n] = 0
        }
        show.changed()
    }
    fun doors() = if (horde) listOf(0, cols - 1, mid, mid shr 1, cols - 1 - (mid shr 1)) else listOf(0, mid, cols - 1)
    fun ringCount(): Int { var n = 0; for (j in 0 until gh) for (i in 0 until gw) if (inRing(i, j) && at(i, j) in RING) n++; return n }
    fun tree(c: Int, r: Int) = r * 100 + c in trees
    fun tileFree(c: Int, r: Int): Boolean { for (j in 0..3) for (i in 0..3) if (at(c * 4 + i, r * 4 + j) != 0) return false; return !tree(c, r) }
    fun floorAt(x: Float, y: Float) = floor.getOrElse((y / T).toInt() * cols + (x / T).toInt()) { 0 }.toInt()

    fun setSize(c: Int, r: Int) {
        cols = c; rows = r; grid = ByteArray(gw * gh); wear = ByteArray(gw * gh); floor = ByteArray(c * r); bridgeDir = ByteArray(c * r)
    }

    private fun loadMap(n: Int) {
        val m = if (horde) HORDE_MAP else MAPS[(n - 1) % MAPS.size]
        grid.fill(0); wear.fill(0); val wood = mutableListOf<Int>(); val open = doors()
        // maps are drawn as 7 x 15 halves, or 13 x 15 whole; taller fields repeat rows, wider fields mirror outwards
        for (r in 0 until rows) for (c in 0 until cols) {
            val d = abs(c - mid); val row = m[if (r == 0) 0 else if (r >= rows - 2) 15 - rows + r else 1 + (r - 1) % 12]
            val whole = row.length > 7; val far = if (d < 7) 0 else (d - 7) % 7
            var k = if (!whole) row[if (d < 7) 6 - d else far] else row[if (d < 7) 6 + c - mid else if (c < mid) far else 12 - far]
            if (if (whole) d > 6 else (c > mid) != (d > 6)) k = when (k) { '[' -> ']'; ']' -> '['; else -> k }
            val x = c * T; val y = r * T
            if (r == 0 && c in open || r == rows - 1 && (c == mid - 2 || c == mid)) continue
            when (k) {
                '#' -> fill(x, y, T, T, BRICK); 'S' -> fill(x, y, T, T, STEEL); '~' -> fill(x, y, T, T, WATER); '-' -> fill(x, y, T, 32, BRICK)
                '_' -> fill(x, y + 32, T, 32, BRICK); '[' -> fill(x, y, 32, T, BRICK); ']' -> fill(x + 32, y, 32, T, BRICK); 'T' -> wood += r * 100 + c
            }
        }
        trees = wood
        fill(bx, by, T, T, BASE); ringWalls(if (titan > 0) TITAN else if (horde) STONE else BRICK); closeCorners(open); terrain(n)
        ring0 = ringCount(); startCount = queue.size; show.changed()
    }

    /** Whether a tank can never get through this tile with the first gun: steel, water, a closed corner, the relay or its walls. Bridges only count as a way with [bridges], because they can break. */
    private fun shutTile(c: Int, r: Int, bridges: Boolean = false): Boolean { for (j in r * 4..r * 4 + 3) for (i in c * 4..c * 4 + 3) if (at(i, j).let { it == STEEL || it == WATER || it == BRIDGE && !bridges || it == CORNER || it == BASE } || inRing(i, j)) return true; return false }
    /** The tiles your tank can get to from where it starts, shooting only brick. */
    fun reach(bridges: Boolean = false): BooleanArray {
        val seen = BooleanArray(cols * rows); val todo = ArrayDeque(listOf(mid - 2 to rows - 1)); seen[(rows - 1) * cols + mid - 2] = true
        while (todo.isNotEmpty()) { val (c, r) = todo.removeLast(); for (k in 0..3) { val a = c + DX[k]; val b = r + DY[k]; if (a in 0 until cols && b in 0 until rows && !seen[b * cols + a] && !shutTile(a, b, bridges)) { seen[b * cols + a] = true; todo += a to b } } }
        return seen
    }
    /** How many steel or water tiles were opened to keep every place reachable. */
    @Transient var opened = 0
    /** Closes the corners under the buttons, then opens steel or water where that cut off a place you could reach before, or where only bridges led to a [gates] column. */
    private fun closeCorners(gates: List<Int>) {
        opened = 0; wayOut = 1; val doors = BooleanArray(cols * rows); for (c in gates) doors[c] = true
        openWays(doors); if (cornerC == 0) return
        val before = reach(); for (r in 0 until rows) for (c in 0 until cols) if (inCorner(c, r)) fill(c * T, r * T, T, T, CORNER)
        trees = trees.filter { !inCorner(it % 100, it / 100) }; openWays(before)
    }
    /** Opens steel or water, as little as possible, until your tank can get to every tile of [before]. */
    private fun openWays(before: BooleanArray) {
        while (true) {
            val now = reach(); if (before.indices.none { before[it] && !now[it] && !inCorner(it % cols, it / cols) }) return
            // the cheapest way from where you can go to a place that was cut off
            val cost = IntArray(cols * rows) { Int.MAX_VALUE }; val from = IntArray(cols * rows) { -1 }; val todo = mutableListOf<Int>()
            for (i in now.indices) if (now[i]) { cost[i] = 0; todo += i }
            var goal = -1
            while (todo.isNotEmpty()) {
                val n = todo.minByOrNull { cost[it] }!!; todo.remove(n); if (before[n] && !now[n] && !inCorner(n % cols, n / cols)) { goal = n; break }
                for (k in 0..3) {
                    val a = n % cols + DX[k]; val b = n / cols + DY[k]; if (a !in 0 until cols || b !in 0 until rows || inCorner(a, b)) continue
                    if ((0..15).any { inRing(a * 4 + it % 4, b * 4 + it / 4) }) continue
                    val m = b * cols + a; val v = cost[n] + 1 + if (shutTile(a, b)) (if (at(a * 4 + 1, b * 4 + 1) == WATER) 30 else 20) else 0
                    if (v < cost[m]) { cost[m] = v; from[m] = n; if (m !in todo) todo += m }
                }
            }
            if (goal < 0) return
            var n = goal; while (n >= 0 && !now[n]) { if (shutTile(n % cols, n / cols)) { fill(n % cols * T, n / cols * T, T, T, 0); opened++ }; n = from[n] }
        }
    }

    private fun terrain(n: Int) {
        val rand = SeededRandom(n * 7919L + daily); floor.fill(0); bridgeDir.fill(0); sheds.clear()
        val open = mutableListOf<Pair<Int, Int>>(); for (r in 1 until rows - 2) for (c in 0 until cols) if (tileFree(c, r)) open += c to r
        // ice and mud from map 3 (and in the daily challenge): odd maps ice, even maps mud, both from map 6
        if (mapsMode && (n >= 3 || daily != 0) && open.isNotEmpty()) {
            val kinds = if (daily != 0 || n >= 6) listOf(ICE, MUD) else listOf(if (n % 2 == 1) ICE else MUD)
            for (p in 0 until 4 + (n shr 1)) {
                val (c, r) = rand.pick(open)
                for ((a, b) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)) if (c + a < cols && r + b < rows - 2 && tileFree(c + a, r + b)) floor[(r + b) * cols + c + a] = kinds[p % kinds.size].toByte()
            }
        }
        // bridges: one straight crossing over every pool of water
        fun wet(c: Int, r: Int) = c in 0 until cols && r in 0 until rows && at(c * 4 + 2, r * 4 + 2) == WATER
        val seen = HashSet<Int>()
        for (r in 0 until rows) for (c in 0 until cols) {
            if (!wet(c, r) || !seen.add(r * cols + c)) continue
            val pool = mutableListOf<Pair<Int, Int>>(); val todo = ArrayDeque(listOf(c to r))
            while (todo.isNotEmpty()) { val p = todo.removeLast(); pool += p; for (k in 0..3) { val a = p.first + DX[k]; val b = p.second + DY[k]; if (wet(a, b) && seen.add(b * cols + a)) todo += a to b } }
            if (pool.size < 2) continue
            val x0 = pool.minOf { it.first }; val x1 = pool.maxOf { it.first }; val y0 = pool.minOf { it.second }; val y1 = pool.maxOf { it.second }
            val vert = x1 - x0 >= y1 - y0; val at = if (vert) x0 + (x1 - x0) / 2 else y0 + (y1 - y0) / 2
            for ((x, y) in pool) if ((if (vert) x else y) == at) { fill(x * T, y * T, T, T, BRIDGE); bridgeDir[y * cols + x] = if (vert) 1 else 2 }
        }
        // prisoner sheds: two per map in the map-based modes
        if (mapsMode) {
            val ways = reach(true); val top = open.filter { (c, r) -> r < rows - 4 && floor[r * cols + c].toInt() == 0 && ways[r * cols + c] }
            if (top.isNotEmpty()) for (i in 0 until if (has("sheds")) 5 else 2) {
                var best = top[0]; var bd = -1.0
                for (k in 0 until 12) { val p = rand.pick(top); val d = sheds.firstOrNull()?.let { hypot((p.first - it.c).toDouble(), (p.second - it.r).toDouble()) } ?: 9.0; if (d > bd && sheds.none { it.c == p.first && it.r == p.second }) { bd = d; best = p } }
                sheds += Shed(best.first * T + 32f, best.second * T + 32f)
            }
            if (special == 11 && sheds.size > 2) sheds.last().goat = true
        }
    }

    private fun breakBridges(x: Float, y: Float, rad: Float) {
        var n = 0
        for (j in cell(y - rad)..cell(y + rad)) for (i in cell(x - rad)..cell(x + rad)) if (at(i, j) == BRIDGE && hypot(i * Q + 8 - x, j * Q + 8 - y) < rad) { set(i, j, WATER); n++ }
        if (n == 0) return
        show.changed(); say("Bridge destroyed")
        for (t in tanks.toList()) if (t.arrive == 0 && !hovers(t) && under(t.x, t.y) == WATER) { show.puff("dust", t.x, t.y, 6, 24f); kill(t) }
    }

    /* ---- starting ---- */
    private fun newTank(kind: String, x: Float, y: Float, dir: Int) = Tank(ids++, kind, x, y, dir).apply { val k = KINDS.getValue(kind); speed = k.speed; hp = k.hp; arrive = if (kind == "hero") 0 else 70 }
    private fun spawnHero() {
        tanks += newTank("hero", bx - 2 * T + 32f, by + 32f, 0).apply {
            armour = max(200, up("armour") * 300); if (monster) hp = MONSTER_HP; speed = (if (fast) FAST else 2.5f) * (1 + .06f * up("engine")) }
    }
    private fun makeQueue(n: Int): MutableList<String> {
        val total = ((if (horde) 20 + n * 10 else min(24, 10 + n * 2) + late(n) / 4) * d.count).roundToInt(); val hard = min(5, if (horde) n + 1 else n - 1) + late(n) * .03f
        return MutableList(total) { val r = Random.nextFloat(); if ((horde || n >= 3) && chance(if (has("ghosts")) .4f else .1f)) "ghost" else if (r < .08f * hard) "heavy" else if (r < .16f * hard) "gunner" else if (r < .16f * hard + .28f) "scout" else "line" }
    }

    /** A new game. Set the mode first. */
    fun fresh(n: Int, size: Pair<Int, Int>) {
        startLives = d.lives + up("spare"); lives = startLives; xt = 0; hover = 0; crew = 0; homeTotal = 0; saved = 0; prank = 0; fast = false; mon = false; angelLost = false; gunUps = 0
        wreck = null; cheated = false; score = 0; level = 0; startStage(n, size)
    }
    fun startDaily(size: Pair<Int, Int>) {
        val seed = today(); val rand = SeededRandom(seed.toLong()); daily = seed; horde = false; god = false; angelMode = false
        val map = 1 + (rand.next() * DAILY_MAPS).toInt(); dailyNight = rand.next() < .35; dailyWeather = listOf("", "rain", "sand")[(rand.next() * 3).toInt()]; val lv = (rand.next() * 3).toInt()
        fresh(map, size); level = lv; entry = entry?.copy(level = lv)
    }
    fun startStage(n: Int, size: Pair<Int, Int>) {
        if (wreck != null) angelLost = true
        if (extreme) { xt = EXTREME_TIME; xwave = 0; xkills = 0; bossIn = 600 }
        entry = Entry(score, lives, level, fast, mon, gunUps, xt, crew, saved, homeTotal, angelLost)
        wreck = null; rescued = false; stage = n; tanks.clear(); shells.clear(); drop = null; queue = makeQueue(n); made = 0; tries = 0; spawnIn = 40; jam = 0; fort = 0
        titan = if (xt > 0) xt else if (god) TITAN_TIME else 0; bossDue = 0; frozen = 0; mines.clear(); strikes.clear(); fortress = null; fortDue = false; carry = 0; mapDeaths = 0; mapSaved = 0
        plane = null; strikeDue = 0; dark = false; colossus = false; forts = 0; monsters = 0; dam = null; sigT = 0; specIn = 240; artyAt = 0; waveBoss = 0; back = 0; relay = true; endIn = 0; t = 0; noteT = 0
        if (horde) level = 3
        setSize(size.first, size.second)
        night = !demo && (if (daily != 0) dailyNight else !horde && n % 4 == 0)
        weather = if (demo || horde) "" else if (daily != 0) dailyWeather else if (n % 4 == 2) "rain" else if (n % 4 == 3) "sand" else ""
        storm = 0; stormIn = 900; loadMap(n); spawnHero(); setupSpecial()
        if (!demo && angelMode && !angelLost) spawnAngel(bx + 2 * T + 32f, by + 32f, 0, true)
    }
    private fun setupSpecial() {
        if (has("angel") && !angelMode) spawnAngel(bx + 2 * T + 32f, by + 32f, 1800, false)
        if (has("mines")) {
            val rand = SeededRandom(special * 101L); val open = mutableListOf<Pair<Int, Int>>()
            for (r in 3 until rows - 4) for (c in 0 until cols) if (abs(c - mid) > 1 && tileFree(c, r)) open += c to r
            repeat(10) { if (open.isNotEmpty()) { val (c, r) = open.removeAt((rand.next() * open.size).toInt()); mines += Mine(c * T + 32f, r * T + 32f, 0) } }
        }
    }

    fun missions(live: Boolean): List<Mission> {
        val lim = (60 + 6 * startCount) * 60
        val third = when (stage % 3) {
            1 -> Mission("Lose no tanks", mapDeaths == 0)
            2 -> Mission("Rescue every prisoner group", mapSaved >= max(1, sheds.count { !it.goat }))
            else -> Mission("Clear it in under ${clock(lim)}", t < lim)
        }
        return listOf(Mission("Clear the map", !live), Mission("Keep your base walls whole", ringCount() >= ring0), third)
    }

    /* ---- moving ---- */
    fun solid(x: Float, y: Float, fly: Boolean = false): Boolean {
        val s = SZ / 2; if (x < s || y < s || x > w - s || y > h - s) return true
        for (j in cell(y - s)..cell(y + s - .01f)) for (i in cell(x - s)..cell(x + s - .01f)) { val v = at(i, j); if (v != 0 && v != BRIDGE && !(fly && v == WATER)) return true }
        return false
    }
    private fun bump(t: Tank, x: Float, y: Float): Boolean {
        fortress?.let { f -> val nx = abs(f.x - x); val ny = abs(f.y - y); if (nx < 92 && ny < 92 && max(nx, ny) < max(abs(f.x - t.x), abs(f.y - t.y))) return true }
        return tanks.any { o -> val nx = abs(o.x - x); val ny = abs(o.y - y); o !== t && nx < SZ && ny < SZ && max(nx, ny) < max(abs(o.x - t.x), abs(o.y - t.y)) }
    }
    private fun blocked(x: Float, y: Float, gap: Float = SZ) = tanks.any { abs(it.x - x) < gap && abs(it.y - y) < gap }
    private fun crush(t: Tank, x: Float, y: Float) {
        if (!big(t) && t.kind != "bomb") return
        var n = 0
        for (j in cell(y - 36)..cell(y + 35)) for (i in cell(x - 36)..cell(x + 35)) if (at(i, j) == BRICK && !inRing(i, j)) { set(i, j, 0); n++; if (chance(.4f)) show.chips("brick", i * Q + 8f, j * Q + 8f, 2) }
        if (n > 0) { show.changed(); show.puff("dust", x, y, 2, 22f); if (this.t % 5 == 0) sound("brick") }
    }
    private fun turn(t: Tank, d: Int) {
        if (t.dir == d) return
        val side = (t.dir + d) % 2 == 1; t.dir = d; if (!side) return
        fun snap(v: Float) = (v / 32).roundToInt() * 32f
        val x = if (d % 2 == 1) t.x else snap(t.x).coerceIn(32f, w - 32f); val y = if (d % 2 == 1) snap(t.y).coerceIn(32f, h - 32f) else t.y
        crush(t, x, y); if (!solid(x, y, hovers(t)) && !bump(t, x, y)) { t.x = x; t.y = y }
    }
    private fun drive(t: Tank): Boolean {
        val f = floorAt(t.x, t.y); val sp = t.speed * (if (hovers(t)) 1f else if (f == MUD) .55f else if (f == ICE) 1.2f else 1f); val s = SZ / 2
        val x = (t.x + DX[t.dir] * sp).coerceIn(s, w - s); val y = (t.y + DY[t.dir] * sp).coerceIn(s, h - s)
        t.moving = true; t.walk += sp; if (f == MUD && this.t % 9 == 0) show.puff("mud", t.x - DX[t.dir] * 28, t.y - DY[t.dir] * 28, 1, 8f)
        crush(t, x, y)
        if (x == t.x && y == t.y || solid(x, y, hovers(t)) || bump(t, x, y)) return false
        t.x = x; t.y = y; if (!hovers(t) && t.walk.toInt() % 6 < t.speed) show.tracks(t)
        return true
    }

    /* ---- shooting ---- */
    private fun shoot(t: Tank) {
        val lv = if (t.hero) (if (xt > 0) 3 else level) else t.gun; val god = big(t); val boss = t.kind == "boss"
        val off = if (god && t.hero && xt > 0) XGUNS else if (god) BIGGUNS else if (lv == 3) TWIN else SINGLE
        val most = if (boss) 3 else if (god) off.size * 2 else SHOTS[lv]
        if (t.cool > 0 || shells.count { it.from == t.id } > most - off.size) return
        t.cool = if (t.hero) 14 else 20; t.recoil = 6; if (t.kind == "ghost") t.seen = 50
        val x = t.x + DX[t.dir] * 30; val y = t.y + DY[t.dir] * 30
        val v = if (t.hero) (if (lv > 0) 14.5f else 11f) * (1 + .08f * up("powder")) else max(KINDS.getValue(t.kind).shell, if (lv > 0) 10.5f else 0f) * (if (t.ours) 1f else d.shell)
        for (o in off) shells += Shell(x + DY[t.dir] * o, y + DX[t.dir] * o, t.dir, v, if (god || lv == 3) 2 else 1, t.id, t.ours, t.hero, t.friend, god || lv >= 3)
        for (o in off) show.muzzle(x + DY[t.dir] * o + DX[t.dir] * 10, y + DX[t.dir] * o + DY[t.dir] * 10, t.dir, god)
        if (t.hero) { sound(if (god) "shotbig" else "shot"); if (!demo) show.rumble(12) } else sound("shotfoe")
    }
    private fun boom(x: Float, y: Float, big: Boolean) {
        show.boom(x, y, big); breakBridges(x, y, if (big) 64f else 40f); show.shake(if (big) 14f else 6f); sound(if (big) "big" else "boom")
    }
    /** True when the shell stops here. */
    private fun hitWall(s: Shell): Boolean {
        val px = DX[s.dir]; val py = DY[s.dir]; val fx = s.x + px * 5; val fy = s.y + py * 5; var hit = 0; var ci = 0; var cj = 0
        for (o in intArrayOf(-5, 5)) { val i = cell(fx + if (px != 0) 0 else o); val j = cell(fy + if (py != 0) 0 else o); val v = at(i, j); if (v == -1 || v == BRICK || v == STEEL || v == STONE || v == TITAN || v == BASE) { if (hit != BASE) hit = v; ci = i; cj = j } }
        if (hit == 0) return false
        if (hit == BASE) { show.spark(fx, fy); if (s.byHero && !demo) relayPrank(); if (!s.ours && relay && titan == 0) loseRelay(); return true }
        var broke = 0; var rang = false; var worn = false; val c = if (px != 0) (s.y / Q).roundToInt() else (s.x / Q).roundToInt()
        for (deep in 0 until if (s.steel) 2 else 1) for (o in -2..1) {
            val i = if (px != 0) ci + px * deep else c + o; val j = if (px != 0) c + o else cj + py * deep; val v = at(i, j)
            val spare = s.byFriend && inRing(i, j) // the angel never damages the base walls
            if (!spare && (v == BRICK || v == STEEL && s.steel && !(s.ours && inRing(i, j)))) { set(i, j, 0); broke++; show.chips(if (v == BRICK) "brick" else "metal", i * Q + 8f, j * Q + 8f, 2) }
            else if (v == STEEL || v == TITAN || spare && v == BRICK) rang = true
            else if (v == STONE && deep == 0) { rang = true; if (!s.ours) { val n = j * gw + i; wear[n] = (wear[n] + s.dmg).toByte(); if (wear[n] >= 6) { set(i, j, 0); show.chips("stone", i * Q + 8f, j * Q + 8f, 3) }; worn = true } }
        }
        if (worn || broke > 0) show.changed()
        if (broke > 0) { show.puff("dust", fx, fy, 4, 14f); sound("brick"); show.rubble(fx, fy) } else if (s.ours && (rang || hit == -1)) sound("steel")
        show.spark(fx, fy); if (rang) show.chips("spark", fx, fy, 5)
        return true
    }
    private fun relayPrank() {
        prank++
        if (prank == 3) sayTwo("Radio: Hold your fire, Sergeant!", "That's our relay you're hitting.", 160)
        if (prank == 10) { show.medal(true); sayTwo("Radio: Fine. Have a medal.", "For persistence.", 170) }
    }
    private fun airStrike() {
        for (t in tanks.filter { it.foe && it.arrive == 0 }) { if (t.kind == "boss") { t.hp -= 3; if (t.hp > 0) { t.flash = 20; continue } }; t.carrier = false; kill(t) }
        fortress?.let { f -> hitGun(f, f.guns.find { it.hp > 0 }, 6) }; show.shake(10f)
    }
    private fun loseRelay() { relay = false; boom(bx + 32f, by + 32f, true); endIn = 150; won = false; show.rumble(400) }
    private fun kill(t: Tank, quiet: Boolean = false) {
        boom(t.x, t.y, big(t)); tanks.remove(t)
        if (t.friend) { angelDown(t); return }
        if (t.hero) {
            mapDeaths++; carry = 0; fast = false; mon = false; hover = 0; gunUps = 0; if (!horde) level = 0; if (xt > 0 && !extreme) endExtreme()
            if (!demo) { lives--; show.rumble(140); if (lives > 0) { crew++; sayTwo("Crew $crew gave everything", "The next crew rolls out.", 170) } }
            if (lives > 0 || demo) back = 70 else if (endIn == 0) { endIn = 120; won = false }
            return
        }
        if (!quiet && !demo) {
            val pts = (KINDS.getValue(t.kind).points * d.points).roundToInt() * (if (angelMode && tanks.any { it.friend }) 2 else 1); score += pts; show.points(pts, t.x, t.y)
            tally("kills"); if (t.kind == "ghost") tally("ghosts"); if (t.kind == "boss") tally("bosses")
        }
        if (t.kind == "arty") artyAt = this.t + 1500
        if (t.carrier) addDrop()
        if (t.kind == "boss" && xt > 0) { xkills++; addTime(1200) }
    }

    /* ---- powers ---- */
    private fun addDrop() {
        repeat(80) {
            val x = Random.nextInt(cols) * T + 32f; val y = (1 + Random.nextInt(rows - 2)) * T + 32f
            for (a in -1..1) for (b in -1..1) { val v = under(x + a * 20, y + b * 20); if (v == WATER || v == STEEL || v == STONE || v == TITAN || v == BASE || v == CORNER) return@repeat }
            val wet = grid.any { it.toInt() == WATER }
            drop = Drop(if (chance(.02f)) "extreme" else if (god && chance(.4f)) "upgrade" else DROPS.filter { it != "hover" || wet }.random(), x, y); return
        }
    }
    private fun dropNear(kind: String) {
        val h = hero ?: return; val c0 = (h.x / T).toInt(); val r0 = (h.y / T).toInt()
        for (d in 1..5) for ((a, b) in listOf(0 to -1, 1 to 0, -1 to 0, 0 to 1, 1 to -1, -1 to -1, 1 to 1, -1 to 1)) {
            val c = c0 + a * d; val r = r0 + b * d; if (c < 0 || r < 1 || c >= cols || r >= rows - 1) continue
            val x = c * T + 32f; val y = r * T + 32f; if (!solid(x, y)) { drop = Drop(kind, x, y); return }
        }
        addDrop()
    }
    fun take(k: String) {
        sound("get"); show.rumble(30); if (!demo) score += 500
        val h = hero; say(DROP_TEXT.getValue(k))
        when (k) {
            "upgrade" -> {
                if (angelMode) tanks.find { it.friend }?.let { it.hp = it.max }
                if (level < 3) { if (++level == 3) feat("full_barrel") }
                // two more upgrades after level 4 make a monster tank, until it is destroyed (not in Last stand or God mode)
                else if (h != null && !monster && !horde && ++gunUps >= 2) { mon = true; gunUps = 0; h.hp = MONSTER_HP; h.armour = 180; feat("monster_made"); say("Monster tank"); sound("big"); show.shake(8f) }
                else if (h != null) { h.armour = 400; if (monster) h.hp = MONSTER_HP }
            }
            "strike" -> { plane = Plane(h() * rnd(.25f, .65f), if (chance(.5f)) 1 else -1, false); strikeDue = 33; sound("jet") }
            "armour" -> h?.armour = 600
            "jam" -> jam = 480
            "tank" -> if (!demo) lives++
            "fortify" -> fortify()
            "extreme" -> { feat("crowned"); goExtreme() }
            "angel" -> callAngel()
            "hover" -> if (h != null) hover = 1800
            "speed" -> if (h != null) { if (fast) h.armour = max(h.armour, 300); fast = true; h.speed = FAST * (1 + .06f * up("engine")) }
        }
    }
    private fun h() = h.toFloat()
    private fun fortify() {
        if (titan > 0 && !god) titan = min(EXTREME_TIME, titan + 1200)
        else if (god) { titan = max(titan, TITAN_TIME); ringWalls(TITAN) } else if (horde) ringWalls(STONE) else { fort = 1000; ringWalls(STEEL) }
    }
    fun fullPower() {
        cheated = true; level = 3; hero?.let { fast = true; it.speed = FAST; it.armour = 1800; if (monster) it.hp = MONSTER_HP }; fortify(); say("Full power"); sound("win")
    }

    /* ---- the angel ---- */
    private fun spawnAngel(x: Float, y: Float, life: Int, keep: Boolean): Boolean {
        for ((a, b) in listOf(0 to 0, 64 to 0, -64 to 0, 0 to -64, 128 to 0, -128 to 0, 0 to -128, 64 to -64, -64 to -64, 192 to 0, -192 to 0, 0 to -192)) {
            val px = (x + a).coerceIn(32f, w - 32f); val py = (y + b).coerceIn(32f, h - 32f); if (solid(px, py) || blocked(px, py)) continue
            tanks += newTank("angel", px, py, 0).apply { friend = true; hp = MONSTER_HP; max = MONSTER_HP; arrive = 40; this.life = life; this.keep = keep }; return true
        }
        return false
    }
    private fun angelDown(t: Tank) {
        if (!t.keep) say("Angel tank destroyed")
        else if (rescued) { angelLost = true; sayTwo("The angel crew has fallen", "We will not forget them.", 200) } else { wreck = Wreck(t.x, t.y); say("Park by the wreck to rescue it") }
    }
    private fun callAngel() {
        val a = tanks.find { it.friend }; val w = wreck
        if (a != null) { a.hp = a.max; a.armour = 300; if (!a.keep) a.life = max(a.life, 1800) }
        else if (w != null) { wreck = null; spawnAngel(w.x, w.y, 0, true); say("Angel rescued") }
        else spawnAngel(hero?.x ?: (bx - 2 * T + 32f), (hero?.y ?: (by + 32f)) - T, 1800, false)
    }
    private fun wreckStep() {
        val w = wreck ?: return; val h = hero; if (t % 8 == 0) show.puff("smoke", w.x, w.y, 1, 14f)
        if (h != null && hypot(h.x - w.x, h.y - w.y) < 96) w.hold++ else w.hold = max(0, w.hold - 2)
        if (w.hold >= 180 && spawnAngel(w.x, w.y, 0, true)) { wreck = null; rescued = true; feat("guardian_angel"); say("Angel rescued"); sound("win") }
    }

    /* ---- extreme god mode, artillery, mines and the fortress ---- */
    fun goExtreme() {
        if (xt == 0) { xwave = 0; xkills = 0 }
        bossIn = 0; xt = max(xt, EXTREME_TIME); titan = max(titan, EXTREME_TIME); fort = 0; ringWalls(TITAN); hero?.let { it.hp = MONSTER_HP; it.armour = 180 }
        sendBoss(); say("Extreme god mode"); show.shake(10f); sound("big")
    }
    private fun sendBoss() { xwave++; bossDue += if (xwave > 2) 2 else 1 }
    private fun addTime(n: Int) { xt = min(9000, xt + n); val had = titan; titan = min(9000, titan + n); if (had == 0) ringWalls(TITAN) }
    private fun endExtreme() { xt = 0; bossIn = 0; if (!god && !mon) hero?.hp = 1; if (titan > 0) ringWalls(TITAN) }
    private fun hurt(t: Tank, n: Int) { if (t.arrive > 0 || t.armour > 0) return; t.hp -= n; if (t.hp > 0) t.flash = 12 else kill(t) }
    private fun blast(x: Float, y: Float, rad: Float, n: Int, spare: Tank? = null) { boom(x, y, rad > 70); for (t in tanks.toList()) if (t !== spare && t in tanks && hypot(t.x - x, t.y - y) < rad) hurt(t, n) }
    private fun count(k: String) = tanks.count { it.kind == k }
    private fun extremeStep() {
        if (xt > 0 && endIn == 0) {
            if (count("boss") == 0 && bossDue == 0 && fortress == null && !fortDue) {
                if (xkills >= 5) { xkills = 0; fortDue = true; fortIn = 200; say("Fortress incoming"); sound("alarm") }
                else if (bossIn == 0) bossIn = 1200
                else if (--bossIn == 0) { sendBoss(); say(if (xwave > 2) "Two monsters" else "Monster returns"); sound("alarm") }
            }
            if ((horde || queue.isNotEmpty()) && --specIn <= 0) { specIn = 400; addSpecial() }
        }
        if (fortDue && --fortIn <= 0) { fortDue = false; fortress = Fortress(bx + 32f, -70f, .8f, 0, listOf(Gun(-36f, 26f, 16, 120), Gun(36f, 26f, 16, 160), Gun(0f, -26f, 16, 200))) }
        if (jam == 0) fortress?.let { fortressStep(it) }
        for (q in strikes.toList()) if (--q.life == 0) {
            blast(q.x, q.y, 62f, 2)
            for (j in cell(q.y - 40)..cell(q.y + 40)) for (i in cell(q.x - 40)..cell(q.x + 40)) if (at(i, j) == BRICK && !inRing(i, j)) set(i, j, 0)
            show.changed()
        }
        strikes.removeAll { it.life <= 0 }
        for (q in strikes) if (q.life % 4 == 0) { val m = missileAt(q, q.life + 3f); show.puff("trail", m[0], m[1], 1, 5 * m[2]) }
        for (m in mines.toList()) if (m.arm > 0) m.arm-- else if (!m.dead && tanks.any { it.kind != "miner" && it.arrive == 0 && abs(it.x - m.x) < 36 && abs(it.y - m.y) < 36 }) { m.dead = true; blast(m.x, m.y, 54f, 2) }
        mines.removeAll { it.dead }
    }
    /** Where a missile is: it climbs out of the gun, arcs over and falls on the red circle. x, y, size, and its shadow's x, y. */
    fun missileAt(q: Strike, life: Float): FloatArray { val u = 1 - life / 120; val up = sin(PI * u).toFloat(); val x = q.sx + (q.x - q.sx) * u; val y = q.sy + (q.y - q.sy) * u; return floatArrayOf(x, y - up * 210, 1 + up * .35f, x, y) }
    private fun ridge(): List<Pair<Float, Float>> { val shut = doors(); return (0 until cols).flatMap { c -> (0..1).filter { !(it == 0 && c in shut) }.map { c * T + 32f to it * T + 32f } } }
    private fun addSpecial(only: String? = null) {
        val k = only ?: listOf("arty", "miner", "bomb").filter { count(it) == 0 && (it != "arty" || t >= artyAt) }.randomOrNull() ?: return
        val (x, y) = (if (k == "arty") ridge() else doors().map { it * T + 32f to 32f }).filter { (x, y) -> !solid(x, y) && !blocked(x, y, SZ + 4) }.randomOrNull() ?: return
        tanks += newTank(k, x, y, 2).apply { cool = if (k == "arty") 120 else 60 }; if (k == "bomb") { say("Bomb truck"); sound("alarm") }
    }
    private fun spawnArty() {
        val (x, y) = ridge().filter { (x, y) -> !solid(x, y) && !blocked(x, y, SZ + 4) }.randomOrNull() ?: return
        tanks += newTank("arty", x, y, 2).apply { cool = 150 }; say("Artillery on the ridge"); sound("alarm")
    }
    /** Distance in tiles from the base, around steel and water, straight through brick. */
    fun baseRoute(): ShortArray {
        val d = ShortArray(cols * rows) { -1 }; val q = mutableListOf(mid to rows - 2, mid - 1 to rows - 1, mid + 1 to rows - 1)
        fun shut(c: Int, r: Int): Boolean { for (j in 0..3) for (i in 0..3) { val v = at(c * 4 + i, r * 4 + j); if ((v == STEEL || v == WATER || v == CORNER) && !inRing(c * 4 + i, r * 4 + j)) return true }; return false }
        for ((c, r) in q) d[r * cols + c] = 0
        var n = 0
        while (n < q.size) { val (c, r) = q[n++]; for (k in 0..3) { val a = c + DX[k]; val b = r + DY[k]; if (a < 0 || b < 0 || a >= cols || b >= rows || d[b * cols + a] >= 0 || a == mid && b == rows - 1 || shut(a, b)) continue; d[b * cols + a] = (d[r * cols + c] + 1).toShort(); q += a to b } }
        return d
    }
    private fun artyStep(t: Tank) {
        val h = hero ?: return; t.aim = atan2(h.x - t.x, t.y - h.y)
        if (t.cool == 0) { t.cool = 320; t.recoil = 6; strikes += Strike(t.x, t.y, h.x.coerceIn(32f, w - 32f), h.y.coerceIn(32f, this.h - 32f)); show.puff("smoke", t.x, t.y, 4, 14f); sound("shotbig"); sound("fall") }
    }
    private fun minerStep(t: Tank) {
        if (--t.think <= 0) think(t); if (!drive(t) && chance(.12f)) think(t)
        if (t.cool == 0) { t.cool = 130; if (mines.none { hypot(it.x - t.x, it.y - t.y) < 60 } && hypot(t.x - bx - 32, t.y - by - 32) > 150) { mines += Mine(t.x, t.y, 50); if (mines.size > 9) mines.removeAt(0) } }
    }
    private fun bombStep(t: Tank) {
        val h = hero; val near = h != null && abs(h.x - t.x) < 70 && abs(h.y - t.y) < 70; val home = max(abs(t.x - bx - 32), abs(t.y - by - 32)) < 106
        if (home || near || t.stuck > 150) {
            kill(t, true); blast(t.x, t.y, 96f, 2)
            if (home && relay) { if (titan > 0) { titan = max(1, titan - 900); say("Base guard hit") } else if (ringCount() > 4) { fort = 0; ringWalls(0); say("Base walls destroyed") } else loseRelay() }
            return
        }
        if (t.route == null || t.age++ % 90 == 0) t.route = baseRoute()
        val route = t.route!!; val c = (t.x / T).toInt(); val r = (t.y / T).toInt(); val here = route[r * cols + c]; var go = -1
        for (k in 0..3) { val a = c + DX[k]; val b = r + DY[k]; if (a < 0 || b < 0 || a >= cols || b >= rows) continue; val v = route[b * cols + a]; if (v >= 0 && (here < 0 || v < here)) { go = k; break } }
        if (go < 0) go = if (t.y < by) 2 else if (t.x < bx) 1 else 3
        val mx = c * T + 32f; val my = r * T + 32f; val off = if (go % 2 == 1) my - t.y else mx - t.x
        if (abs(off) > t.speed) t.dir = if (go % 2 == 1) (if (off > 0) 2 else 0) else (if (off > 0) 1 else 3) else { if (go % 2 == 1) t.y = my else t.x = mx; t.dir = go }
        t.stuck = if (drive(t)) 0 else t.stuck + 1
    }
    private fun fortressStep(f: Fortress) {
        val h = hero; val low = min(170f, this.h * .24f); val nx = if (f.y < low) f.x else f.x + f.vx; val ny = if (f.y < low) f.y + .7f else f.y
        if (nx < 74 || nx > w - 74 || h != null && abs(h.x - nx) < 96 && abs(h.y - ny) < 96) f.vx *= -1 else { f.x = nx; f.y = ny }
        for (t in tanks.toList()) if (t.foe && abs(t.x - f.x) < 84 && abs(t.y - f.y) < 84) kill(t, true)
        var n = 0
        for (j in max(0, cell(f.y - 62))..cell(f.y + 62)) for (i in cell(f.x - 62)..cell(f.x + 62)) { val v = at(i, j); if (v == BRICK || v == STEEL) { set(i, j, 0); n++; if (chance(.3f)) show.chips("brick", i * Q + 8f, j * Q + 8f, 2) } }
        if (n > 0) { show.changed(); show.puff("dust", f.x, f.y + 40, 3, 40f) }
        if (f.flash > 0) f.flash--
        if (h != null) for (u in f.guns) {
            if (u.hp <= 0) continue
            val x = f.x + u.dx; val y = f.y + u.dy; val ax = h.x - x; val ay = h.y - y; val d = if (abs(ax) > abs(ay)) (if (ax > 0) 1 else 3) else (if (ay > 0) 2 else 0)
            var by = d * 1.5708f - u.a; by = atan2(sin(by), cos(by)); u.a += by.coerceIn(-.08f, .08f)
            if (f.y > 20 && --u.cool <= 0 && abs(by) < .2f) { u.cool = rnd(55f, 105f).toInt(); val sx = x + DX[d] * 46; val sy = y + DY[d] * 46; shells += Shell(sx, sy, d, 8f, 2, -1, false, false, false, true); show.muzzle(sx, sy, d, true); sound("shotbig") }
        }
    }
    private fun hitFortress(s: Shell): Boolean {
        val f = fortress ?: return false; if (!s.ours || abs(s.x - f.x) > 64 || abs(s.y - f.y) > 66) return false
        hitGun(f, f.guns.filter { it.hp > 0 }.minByOrNull { hypot(f.x + it.dx - s.x, f.y + it.dy - s.y) }, 1); show.chips("spark", s.x, s.y, 5); show.spark(s.x, s.y); sound("steel"); return true
    }
    private fun hitGun(f: Fortress, u: Gun?, n: Int) {
        f.flash = 5; if (u == null) return
        u.hp -= n; if (u.hp > 0) return
        boom(f.x + u.dx, f.y + u.dy, true); if (!demo) score += 1000
        if (f.guns.all { it.hp <= 0 }) {
            fortress = null; for ((a, b) in listOf(-40 to -30, 40 to -30, 0 to 30)) boom(f.x + a, f.y + b, true)
            if (!demo) score += 10000; show.points(10000, f.x, f.y); tally("forts"); say("Fortress destroyed"); sound("win"); show.rumble(500); if (xt > 0) addTime(1800); addDrop()
        } else say("Turret destroyed")
    }
    /** The enemy monster tank can use every power, each turned against you. */
    private fun steal(t: Tank, k: String) {
        val h = hero; drop = null; t.flash = 20; say("Enemy took " + DROP_TEXT.getValue(k).lowercase())
        if (k == "upgrade" || k == "extreme") t.hp = t.max; if (k == "armour" || k == "extreme") t.armour = 600
        when (k) {
            "speed" -> t.speed = 2.4f; "hover" -> t.hover = 1800; "jam" -> frozen = 240; "tank" -> repeat(3) { queue.add(0, "line") }
            "fortify" -> if (titan > 0) titan = max(1, titan - 1200) else { fort = 0; ringWalls(BRICK) }
            "strike" -> { plane = Plane(h() * rnd(.25f, .65f), if (chance(.5f)) 1 else -1, true); sound("jet"); if (h != null && h.armour == 0) { h.hp -= 3; if (h.hp > 0) { h.flash = 10; boom(h.x, h.y, false) } else kill(h) } }
        }
    }

    /* ---- the enemy crews ---- */
    private fun siege() = if (horde) .3f else min(.6f, .14f + stage * .06f)
    private fun think(t: Tank) {
        val foe = if (t.ours) tanks.filter { it.foe && it.arrive == 0 }.minByOrNull { hypot(it.x - t.x, it.y - t.y) } ?: (if (t.friend) hero else null) else hero
        val dr = drop; val bait = !t.ours && dr != null && (t.kind == "boss" || god && dr.kind == "upgrade") && chance(.6f)
        val base = !t.ours && (chance(siege()) || foe == null)
        val ax = (if (bait) dr!!.x else if (base) bx + 32f else foe?.x ?: t.x) - t.x; val ay = (if (bait) dr!!.y else if (base) by + 32f else foe?.y ?: t.y) - t.y
        var d = Random.nextInt(4)
        if ((bait || base || foe != null) && chance(if (t.ours) .6f else .3f + siege() * .5f)) d = if (Random.nextFloat() * (abs(ax) + abs(ay)) < abs(ax)) (if (ax > 0) 1 else 3) else (if (ay > 0) 2 else 0)
        turn(t, d); t.think = rnd(if (t.friend) 25f else 30f, if (t.friend) 80f else 130f).toInt()
    }
    private fun auto(t: Tank) {
        if (--t.think <= 0) think(t); if (!drive(t) && chance(.09f)) think(t)
        fun line(x: Float, y: Float) = if (DX[t.dir] != 0) abs(y - t.y) < 24 && (x - t.x) * DX[t.dir] > 0 else abs(x - t.x) < 24 && (y - t.y) * DY[t.dir] > 0
        val aimed = if (t.ours) tanks.any { it.foe && it.arrive == 0 && line(it.x, it.y) } else hero?.let { line(it.x, it.y) } == true || line(bx + 32f, by + 32f) || tanks.any { it.friend && line(it.x, it.y) }
        if (chance(if (aimed) (if (t.ours) .09f else (.02f + siege() * .05f) * d.fire) else if (t.friend) 0f else .016f)) shoot(t)
    }

    /* ---- set pieces ---- */
    private fun specialStep() {
        val sp = special; if (sp == 0 || endIn > 0) return
        if (has("angel") && !angelMode && t == 240) sayTwo("Angel crew rolls with you", "For the first 30 seconds.", 170)
        // easter egg: wait 5 seconds in the top-left corner of map 1
        if (sp == 1 && !sig) hero?.let { if (it.x < 70 && it.y < 70) { if (++sigT == 300) { sig = true; score += 500; sayTwo("Built by imtrinity94", "Thanks for playing, Sergeant.", 220); sound("win") } } else sigT = 0 }
        if (has("dam")) damStep()
        val part = { p: Float -> kotlin.math.ceil(startCount * p).toInt() }
        if (has("dark") && !dark && made >= part(.4f)) { dark = true; night = true; repeat(4) { queue.add(0, "ghost") }; sayTwo("They cut the floodlights", "Ghost tanks inbound.", 200); sound("alarm"); show.shake(8f) }
        if (has("arty") && queue.isNotEmpty() && t % 1500 == 600 && count("arty") == 0) spawnArty()
        if (has("trucks") && queue.isNotEmpty() && t % 1300 == 700 && count("bomb") == 0) addSpecial("bomb")
        if (has("boss") && monsters < 2 && made >= part(if (monsters == 0) .4f else .85f)) { monsters++; bossDue++; sayTwo("Enemy monster", "Three guns. Aim for its side.", 170); sound("alarm") }
        if (fortsOwed > 0 && queue.isEmpty() && bossDue == 0 && !fortDue && fortress == null && tanks.none { it.foe }) {
            val again = colossus; colossus = true; forts++; fortDue = true; fortIn = 240; sound("alarm"); show.shake(12f)
            if (has("colossus")) sayTwo("The Iron Colossus", "Their last weapon. Bring it down.", 240) else sayTwo(if (again) "One more Fortress" else "Fortress incoming", if (again) "This is the last one." else "Break its guns, one by one.", 240)
        }
    }
    // map 12: halfway through, the dam cracks, then bursts; the flood sinks enemy tanks and drains after 25 seconds
    private fun damStep() {
        val m = dam ?: Dam().also { dam = it }
        when (m.phase) {
            0 -> if (made >= kotlin.math.ceil(startCount * .45f).toInt()) { m.phase = 1; m.t = 300; sayTwo("The dam is cracking", "Get ready to move!", 200); sound("alarm"); show.shake(6f); dropNear("hover") }
            1 -> if (--m.t == 0) { m.phase = 2; m.row = 3; sayTwo("The dam has broken", "Find high ground!", 200); sound("big"); show.shake(14f) }
            2 -> if (++m.t % 20 == 0) { floodRow(m, m.row++); if (m.row > rows - 6) { m.phase = 3; m.t = 1500 } }
            3 -> if (--m.t == 0) { m.phase = 4; for (n in m.cells) if (n in grid.indices && grid[n].toInt() == WATER) grid[n] = 0; show.changed(); say("The water drains away") }
        }
    }
    private fun floodRow(m: Dam, r: Int) {
        for (c in 0 until cols) {
            if ((c + r) % 3 == 0) continue
            var free = true; for (j in 0..3) for (i in 0..3) if (at(c * 4 + i, r * 4 + j) != 0) free = false; if (!free) continue
            val x = c * T + 32f; val y = r * T + 32f
            if (tanks.any { it.ours && abs(it.x - x) < 70 && abs(it.y - y) < 70 } || sheds.any { it.c == c && it.r == r } || drop?.let { abs(it.x - x) < 48 && abs(it.y - y) < 48 } == true) continue
            fill(c * T, r * T, T, T, WATER); m.cells = m.cells + (0..15).map { (r * 4 + it / 4) * gw + c * 4 + it % 4 }; show.puff("spray", x, y, 3, 30f)
        }
        show.changed()
        for (t in tanks.toList()) if (t.arrive == 0 && !hovers(t) && t.foe && under(t.x, t.y) == WATER) { show.puff("spray", t.x, t.y, 6, 24f); kill(t, true) }
    }
    private fun shedStep(t: Tank) {
        for (d in sheds) if (d.full && abs(d.x - t.x) < 46 && abs(d.y - t.y) < 46) {
            d.full = false; sound("get")
            if (d.goat) { score += 777; show.points(777, t.x, t.y - 30); feat("goat"); sayTwo("It's a goat.", "He's coming with us.", 170); continue }
            carry++; say("Prisoners aboard: bring them to base")
        }
        if (carry > 0 && hypot(t.x - bx - 32, t.y - by - 32) < 130) {
            val n = carry; carry = 0; mapSaved += n; homeTotal += n; tally("rescued", n); score += 1000 * n; show.points(1000 * n, t.x, t.y - 30); saved += n
            if (saved >= 2) { saved -= 2; lives++; sayTwo("They're home", "Prisoners safe. Extra tank.", 170) } else sayTwo("They're home", "Prisoners safe.", 170)
            sound("win")
        }
    }
    private fun hoverStep() {
        if (hover > 0) { val h = hero; if (t % 20 == 0 && h != null && under(h.x, h.y) == WATER) feat("walk_on_water"); hover--; if (hover == 600) say("Hover: 10 seconds left"); if (hover == 0 && h != null) landing(h) }
        for (t in tanks.toList()) { if (t.hover > 0 && --t.hover == 0) landing(t); if (hovers(t) && t.arrive == 0 && this.t % 3 == 0) show.puff(if (under(t.x, t.y) == WATER) "spray" else "hoverdust", t.x + rnd(-34f, 34f), t.y + rnd(-34f, 34f), 1, 8f) }
    }
    private fun landing(t: Tank) {
        if (!solid(t.x, t.y)) return
        val p = nearest(t.x, t.y) { x, y -> !solid(x, y) && tanks.none { it !== t && abs(it.x - x) < SZ && abs(it.y - y) < SZ } }
        if (p == null) { kill(t); return }
        show.puff("spray", t.x, t.y, 8, 26f); t.x = p.first; t.y = p.second; show.puff("dust", t.x, t.y, 4, 22f); if (t.hero) say("Back on land")
    }
    private fun nearest(x: Float, y: Float, ok: (Float, Float) -> Boolean): Pair<Float, Float>? {
        var best: Pair<Float, Float>? = null; var bd = 1e9f
        for (j in 32..h - 32 step 32) for (i in 32..w - 32 step 32) { val d = hypot(i - x, j - y); if (d < bd && ok(i.toFloat(), j.toFloat())) { bd = d; best = i.toFloat() to j.toFloat() } }
        return best
    }

    /* ---- one tick ---- */
    fun step() {
        t++; if (noteT > 0) noteT--
        if (jam > 0) jam--; if (fort > 0 && --fort == 0) ringWalls(BRICK); if (titan > 0 && !extreme && --titan == 0) { ringWalls(if (horde) STONE else BRICK); say("Guard gone") }
        if (frozen > 0) frozen--; hoverStep(); plane?.let { if (++it.t >= it.max) plane = null }; if (strikeDue > 0 && --strikeDue == 0) airStrike(); wreckStep()
        if (weather == "sand") { if (storm > 0) { if (--storm == 0) stormIn = 1800 } else if (--stormIn <= 0) { storm = 720; say("Sandstorm"); sound("wind") } }
        if (xt > 0 && !extreme && fortress == null && --xt == 0) endExtreme(); extremeStep(); specialStep()
        if (back > 0 && --back == 0) { if (blocked(bx - 2 * T + 32f, by + 32f)) back = 10 else spawnHero() }
        if (bossDue > 0) { val x = doors().random() * T + 32f; if (!blocked(x, 32f, SZ + 4)) { bossDue--; tanks += newTank("boss", x, 32f, 2).apply { speed *= d.speed; carrier = true; hp = if (xt > 0) min(15, 3 + 3 * xwave) else MONSTER_HP; max = hp } } }
        val foes = tanks.count { it.foe && !KINDS.getValue(it.kind).special }; val cap = (if (horde) min(12, 7 + stage) else min(6, 3 + (stage + 1 shr 1)) + late(stage) / 17) + d.cap; val gates = doors()
        if (queue.isNotEmpty() && foes < cap && --spawnIn <= 0) {
            val x = gates[(made + tries) % gates.size] * T + 32f
            if (!blocked(x, 32f, SZ + 4)) {
                tanks += newTank(queue.removeAt(0), x, 32f, 2).apply { speed *= (1 + min(.25f, (stage - 1) * .02f)) * d.speed; carrier = made % d.drop == d.drop - 1 }; made++
                spawnIn = ((if (horde) max(22, 50 - stage * 4) else max(70 - late(stage) / 2, 170 - stage * 8)) * d.gap).toInt()
            } else { spawnIn = if (horde) 6 else 20; if (horde) tries++ }
        }
        for (t in tanks.toList()) {
            if (t !in tanks) continue
            t.moving = false; if (t.seen > 0) t.seen--; if (t.arrive > 0) { t.arrive--; continue }
            if (t.cool > 0) t.cool--; if (t.armour > 0) t.armour--; if (t.recoil > 0) t.recoil--; if (t.flash > 0) t.flash--
            if (t.hero && !demo) {
                if (endIn > 0 && !won || frozen > 0) continue
                if (dir >= 0) { turn(t, dir); drive(t); t.slide = if (floorAt(t.x, t.y) == ICE && hover == 0) 18 else 0 } else if (t.slide > 0) { t.slide--; if (floorAt(t.x, t.y) != ICE || !drive(t)) t.slide = 0 }
                if (fire) shoot(t); shedStep(t)
                drop?.let { if (abs(it.x - t.x) < 50 && abs(it.y - t.y) < 50) { drop = null; take(it.kind) } }
            } else if (t.friend && t.life > 0 && --t.life == 0) { tanks.remove(t); show.puff("dust", t.x, t.y, 8, 30f); say("Angel tank leaves") }
            else if (t.ours || jam == 0) {
                when (t.kind) { "arty" -> { artyStep(t); continue }; "miner" -> { minerStep(t); continue }; "bomb" -> { bombStep(t); continue } }
                auto(t); val d = drop ?: continue
                if (t.kind == "boss") { if (abs(d.x - t.x) < 52 && abs(d.y - t.y) < 52) steal(t, d.kind) }
                else if (god && t.foe && d.kind == "upgrade" && abs(d.x - t.x) < 46 && abs(d.y - t.y) < 46) { drop = null; t.gun = min(3, t.gun + 1); t.flash = 20; say("Enemy gun upgraded") }
            }
        }
        drop?.let { if (--it.life <= 0) drop = null }
        for (s in shells.toList()) fly(s)
        shells.removeAll { it.dead }
        if (god && endIn == 0 && queue.isEmpty() && waveBoss != stage) { waveBoss = stage; if (xt == 0) { bossDue++; say("Monster tank"); sound("alarm") } }
        if (horde && endIn == 0 && queue.isEmpty() && bossDue == 0 && !fortDue && fortress == null && foes < 4 && (!god || xt > 0 || count("boss") == 0)) { stage++; if (stage == 10 && !god) feat("last_one_standing"); queue = makeQueue(stage); say("Wave $stage"); sound("win") }
        if (endIn == 0 && queue.isEmpty() && bossDue == 0 && !fortDue && fortress == null && fortsOwed <= 0 && tanks.none { it.foe }) { endIn = 110; won = true; sound("win") }
        if (endIn > 0 && --endIn == 0) show.finished()
    }
    private fun fly(s: Shell) {
        var n = 0
        while (n++ < 2 && !s.dead) {
            s.x += DX[s.dir] * s.v / 2; s.y += DY[s.dir] * s.v / 2
            if (hitWall(s) || hitFortress(s)) { s.dead = true; return }
            if (s.ours) mines.find { !it.dead && abs(it.x - s.x) < 18 && abs(it.y - s.y) < 18 }?.let { it.dead = true; s.dead = true; blast(it.x, it.y, 54f, 2, hero); return }
            for (o in shells) if (o !== s && !o.dead && o.ours != s.ours && abs(o.x - s.x) < 11 && abs(o.y - s.y) < 11) { o.dead = true; s.dead = true; show.chips("spark", s.x, s.y, 6); show.spark(s.x, s.y); return }
            for (t in tanks) {
                val reach = if (s.ours) (if (big(t)) 45 else 36) else (if (big(t)) 37 else 30)
                if (t.ours == s.ours || t.arrive > 0 || abs(t.x - s.x) >= reach || abs(t.y - s.y) >= reach) continue
                s.dead = true
                if (t.armour == 0) t.hp -= if (big(t)) 1 else s.dmg
                if (t.armour > 0 || t.hp > 0) { t.flash = 6; show.chips("spark", s.x, s.y, 7); show.spark(s.x, s.y); sound("steel"); if (t.hero) show.rumble(40) } else kill(t)
                break
            }
        }
    }

    /** Starts the current map again from its beginning, on a field of a new size. Score, spare tanks and gun go back to what they were when the map began. */
    fun restart(size: Pair<Int, Int>) {
        entry?.let { score = it.score; lives = it.lives; level = it.level; fast = it.fast; mon = it.mon; gunUps = it.gunUps; xt = it.xt; crew = it.crew; saved = it.saved; homeTotal = it.homeTotal; angelLost = it.angelLost }
        wreck = null; hover = 0; startStage(stage, size)
    }

    fun toJson() = JSON.encodeToString(serializer(), this)
    companion object {
        private val RING = setOf(BRICK, STEEL, STONE, TITAN)
        private val SINGLE = intArrayOf(0); private val TWIN = intArrayOf(-7, 7); private val BIGGUNS = intArrayOf(-15, 0, 15); private val XGUNS = intArrayOf(-21, -7, 7, 21); private val SHOTS = intArrayOf(1, 1, 2, 4)
        fun read(json: String?): World? = json?.takeIf { it.isNotBlank() }?.let { runCatching { JSON.decodeFromString(serializer(), it) }.getOrNull() }?.takeIf { it.grid.size == it.gw * it.gh && it.wear.size == it.grid.size && it.floor.size == it.cols * it.rows && it.bridgeDir.size == it.floor.size }
    }
}
