package com.imtrinity94.rubbleguard

import kotlin.math.min
import kotlin.math.sin

/** The opening scene: a dark yard, a tank rolls in by its headlight, the floodlights come on over the name built in brick, and the guns answer. */
class Intro(private val view: BattleView, private val cols: Int, private val rows: Int, private val sound: (String) -> Unit) {
    val world = World(); var t = 0; private set
    val done get() = t >= END
    private val top: Int; private val tank: Tank; private val wide = cols * 4 >= 36
    init {
        world.demo = true; world.setSize(cols, rows); world.floor.fill(0)
        val lines = listOf("RUBBLE", "GUARD"); top = maxOf(4, world.gh / 2 - 13)
        lines.forEachIndexed { n, line -> val w = line.length * 6 - 1; val x0 = (world.gw - w) / 2; line.forEachIndexed { k, c -> LETTERS.getValue(c).forEachIndexed { r, bits -> for (i in 0..4) if (bits[i] == '#') world.grid[(top + n * 10 + r) * world.gw + x0 + k * 6 + i] = BRICK.toByte() } } }
        tank = Tank(1, "hero", world.w / 2f, world.h + 60f, 0).apply { speed = 3f }; world.tanks += tank
        view.attach(world); view.dawn = 0f
    }
    private fun flood(i: Int, on: Float) { val l = view.floods[i]; l[3] = on }
    fun step() {
        t++; world.t++
        if (t == 1) { view.floods.clear(); val y = (top + 8) * 16f; for (k in 0..3) view.floods += floatArrayOf(world.w * (.14f + .24f * k), y, 330f, 0f) }
        val goal = (top + 22) * 16f
        if (tank.y > goal && t > 10) { tank.moving = true; tank.y -= 4.4f; tank.walk += 4.4f; if (t % 2 == 0) view.tracks(tank); if (t % 5 == 0) view.puff("dust", tank.x, tank.y + 34, 1, 9f) } else tank.moving = false
        for (k in 0..3) { val at = 96 + k * 13; if (t == at) { sound("steel"); flood(k, .9f) } else if (t in at + 1..at + 8) flood(k, if (t % 4 < 2) .25f else .9f) else if (t > at) flood(k, .8f + .03f * sin(t * .3f + k)) }
        if (t > 150) view.dawn = min(.5f, (t - 150) * .012f)
        for ((n, hit) in HITS.withIndex()) if (t == 168 + n * 16) {
            view.muzzle(tank.x + (n - 1) * 12, tank.y - 40, 0, true); sound("shotbig"); val x = world.w * hit.first; val y = (top + hit.second) * 16f; view.boom(x, y, n == 2); if (n == 2) { sound("big"); view.shakeBy(14f) } else { sound("boom"); view.shakeBy(6f) }
            val r = if (n == 2) 3 else 2; val ci = (x / 16).toInt(); val cj = (y / 16).toInt(); for (j in cj - r..cj + r) for (i in ci - r..ci + r) if (world.at(i, j) == BRICK && (i - ci) * (i - ci) + (j - cj) * (j - cj) <= r * r) { world.grid[j * world.gw + i] = 0; view.chips("brick", i * 16f + 8, j * 16f + 8, 2) }
            view.changed()
        }
        view.step()
    }
    fun end() { view.dawn = -1f; view.floods.clear() }
    companion object {
        const val END = 262
        private val HITS = listOf(.2f to 2f, .82f to 12f, .5f to 17f)
        private val LETTERS = mapOf('R' to listOf("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"), 'U' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."), 'B' to listOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
            'L' to listOf("#....", "#....", "#....", "#....", "#....", "#....", "#####"), 'E' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"), 'G' to listOf(".####", "#....", "#....", "#.###", "#...#", "#...#", ".####"),
            'A' to listOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"), 'D' to listOf("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."))
    }
}
