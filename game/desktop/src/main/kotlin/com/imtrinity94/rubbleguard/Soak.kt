package com.imtrinity94.rubbleguard

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Plays every map and mode without a screen, folding and saving along the way, and checks that the rules hold. */
object Soak {
    private val sizes = listOf(13 to 15, 13 to 23, 17 to 13, 27 to 11, 13 to 13, 21 to 13)
    private fun check(w: World, where: String) {
        fun need(ok: Boolean, what: String) = check(ok) { "$what ($where, ${w.cols}x${w.rows}, t=${w.t})" }
        need(w.grid.size == w.gw * w.gh, "grid size"); need(w.tanks.count { it.hero } <= 1, "two heroes")
        for (t in w.tanks) { need(t.x in 0f..w.w.toFloat() && t.y in 0f..w.h.toFloat(), "${t.kind} outside"); need(t.x == t.x && t.y == t.y, "${t.kind} lost"); need(!w.inCorner((t.x / T).toInt(), (t.y / T).toInt()), "${t.kind} under the buttons") }
        for (r in 0 until w.rows) for (c in 0 until w.cols) if (w.inCorner(c, r)) need(w.at(c * 4 + 1, r * 4 + 1) == CORNER, "corner opened"); w.drop?.let { need(!w.inCorner((it.x / T).toInt(), (it.y / T).toInt()), "drop under the buttons") }; need(w.sheds.none { w.inCorner(it.c, it.r) }, "shed under the buttons")
        need(w.at(w.mid * 4 + 1, (w.rows - 1) * 4 + 1) == BASE, "base missing"); need(w.shells.size < 200, "too many shells")
    }
    /** Drives an imaginary tank in half-tile steps from the start. Only plain brick gives way; the base walls, steel, water and bridges do not. */
    private fun drive(w: World, bridges: Boolean = false): Set<Pair<Int, Int>> {
        fun fits(x: Int, y: Int): Boolean { if (x < 32 || y < 32 || x > w.w - 32 || y > w.h - 32) return false; for (j in (y - 32) / 16 until (y + 32) / 16) for (i in (x - 32) / 16 until (x + 32) / 16) { val v = w.at(i, j); if (v != 0 && v != BRICK && !(bridges && v == BRIDGE) || w.inRing(i, j)) return false }; return true }
        val seen = HashSet<Pair<Int, Int>>(); val todo = ArrayDeque(listOf(w.bx - 2 * T + 32 to w.by + 32)); seen += todo.first()
        while (todo.isNotEmpty()) { val (x, y) = todo.removeLast(); for (k in 0..3) { val p = x + DX[k] * 32 to y + DY[k] * 32; if (p !in seen && fits(p.first, p.second)) { seen += p; todo += p } } }
        return seen
    }
    /** Closing the corners under the buttons must never cut off a gate, a shed or any other place. */
    private fun corners(part: Int, parts: Int) {
        var maps = 0; var opened = 0
        for (cols in 13..27 step 2) for (rows in 11..if (cols == 13) 23 else 16) for (cc in 0..min(6, (cols shr 1) - 3)) for (cr in (if (cc == 0) 0..0 else 2..(rows * .4f).toInt())) for (n in 0..MAPS.size) if (n % parts == part) {
            fun make(c: Int, r: Int) = World().apply { horde = n == 0; cornerC = c; cornerR = r; fresh(max(1, n), cols to rows) }
            val free = drive(make(0, 0)); val w = make(cc, cr); val now = drive(w); maps++; opened += w.opened
            val lost = free.filter { (x, y) -> it(w, x, y) && (x to y) !in now }
            check(lost.isEmpty()) { "map $n ${cols}x$rows, corners ${cc}x$cr: cut off at ${lost.first().first / 64f},${lost.first().second / 64f} and ${lost.size} more" }
            for (c in w.doors()) check((c * T + 32 to 32) in now) { "map $n ${cols}x$rows, corners ${cc}x$cr: gate $c only over a bridge" }
            for (s in w.sheds) check(drive(w, true).any { (x, y) -> kotlin.math.abs(x - s.x) < 46 && kotlin.math.abs(y - s.y) < 46 }) { "map $n ${cols}x$rows, corners ${cc}x$cr: shed out of reach" }
            if (cols == 13 && rows == 14 && cc == 3 && cr == 3) println("Fold, map $n: opened ${w.opened}, gates reached ${w.doors().count { (it * T + 32 to 32) in now }} of ${w.doors().size}, before ${w.doors().count { (it * T + 32 to 32) in free }}")
        }
        println("Checked $maps closed-corner maps, $opened tiles opened")
    }
    private fun it(w: World, x: Int, y: Int) = listOf(-31 to -31, 31 to -31, -31 to 31, 31 to 31).none { (a, b) -> w.inCorner((x + a) / T, (y + b) / T) } && x % 64 == 32 && y % 64 == 32
    /** Maps that end with a Fortress can't be won before it has come and gone, and an act's last map leads on to the next. */
    private fun endings() {
        for ((map, want) in listOf(1 to 0, 16 to 1, 28 to 1, 40 to 1, 49 to 0, 50 to 2)) {
            var over = false; val w = World(); w.show = object : Show { override fun finished() { over = true } }; w.fresh(map, 13 to 15); w.lives = 99; var seen = 0; var n = 0
            while (!over && n++ < 20000) {
                w.queue.clear(); w.bossDue = 0; w.tanks.removeAll { it.foe }; w.step(); w.relay = true
                if (w.fortress != null && w.fortress!!.y > 100) { seen++; w.fortress = null }
            }
            check(over && w.won && seen == want) { "map $map ended with $seen Fortresses instead of $want" }
        }
        println("Endings are right")
    }
    @JvmStatic fun main(a: Array<String>) {
        if (a.getOrNull(2) != "maps" && (a.getOrNull(0) ?: "0") == "0") endings()
        val part = a.getOrNull(0)?.toInt() ?: 0; val parts = a.getOrNull(1)?.toInt() ?: 1; if (a.getOrNull(2) == "maps") { corners(part, parts); return }; if (parts == 1) corners(0, 1)
        var ends = 0; var wins = 0; var folds = 0; val powers = DROPS + "extreme"
        for (kind in Battle.entries) for (map in 1..if (kind == Battle.MAPS || kind == Battle.ANGEL) MAPS.size else 4) if (map % parts == part) {
            var w = World(); val name = "$kind $map"; w.diffKey = listOf("easy", "medium", "hard").random(); w.angelMode = kind == Battle.ANGEL; w.extreme = kind == Battle.EXTREME; w.god = kind == Battle.GOD || w.extreme; w.horde = kind == Battle.HORDE || w.god
            var over = false; val show = object : Show { override fun finished() { over = true } }; w.show = show
            fun corner(size: Pair<Int, Int>) = size.also { (c, r) -> val on = chance(.7f); w.cornerC = if (on) Random.nextInt(1, (c shr 1) - 2) else 0; w.cornerR = if (on) Random.nextInt(1, (r * .4f).toInt() + 1) else 0 }
            if (kind == Battle.DAILY) w.startDaily(corner(sizes.random())) else w.fresh(if (w.horde) 1 else map, corner(sizes.random())); w.lives = 12
            for (n in 1..14000) {
                if (n % 20 == 0) w.dir = if (chance(.15f)) -1 else Random.nextInt(4); w.fire = n % 40 < 30; w.step()
                if (n % 50 == 0) check(w, name)
                if (n % 900 == 0 && w.hero != null) w.take(powers.random())
                if (n % 1100 == 0) { val before = w.toJson(); w = World.read(before) ?: error("could not read the save: $name"); check(w.toJson() == before) { "save differs: $name" }; w.show = show }
                if (n % 2300 == 0) {
                    val was = w.entry; val map0 = w.stage; w.restart(corner(sizes.random())); folds++; check(w, "$name after folding")
                    check(w.tanks.count { it.hero } == 1 && w.stage == map0 && w.entry == was && w.score == was?.score && w.lives == was.lives) { "map did not start again properly: $name" }
                    check(w.tanks.none { a -> w.tanks.any { b -> a !== b && kotlin.math.abs(a.x - b.x) < 50 && kotlin.math.abs(a.y - b.y) < 50 } }) { "tanks overlap: $name" }
                    val route = w.baseRoute(); for (d in w.doors()) check(route[d] >= 0) { "gate $d shut: $name" }
                }
                if (over) { ends++; if (w.won) wins++; break }
            }
        }
        println("Played $ends battles to the end ($wins won), folded $folds times, no faults")
    }
}
