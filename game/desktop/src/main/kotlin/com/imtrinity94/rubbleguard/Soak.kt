package com.imtrinity94.rubbleguard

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
    @JvmStatic fun main(a: Array<String>) {
        var ends = 0; var wins = 0; var folds = 0; val powers = DROPS + "extreme"
        for (kind in Battle.entries) for (map in 1..if (kind == Battle.MAPS || kind == Battle.ANGEL) 16 else 4) {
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
