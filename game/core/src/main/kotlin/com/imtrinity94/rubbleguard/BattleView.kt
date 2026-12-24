package com.imtrinity94.rubbleguard

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.Texture.TextureFilter
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.utils.Align
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** One bit of smoke, fire, brick or light. Positions use the rules' units, y down. */
private class Bit(val pic: String, val add: Boolean, var x: Float, var y: Float, var vx: Float, var vy: Float, var r: Float, val grow: Float, var life: Float, val color: Color, val alpha: Float = 1f, var turn: Float = 0f, val spin: Float = 0f, val drag: Float = 1f, val lamp: Float = 0f, val fades: Boolean = true) { val max = life }
private class Rise(val text: String, val x: Float, var y: Float, var life: Int = 60)
private class Mark(val pic: String, val x: Float, val y: Float, val size: Float, val turn: Float, val alpha: Float)

/** Draws the battle: ground with marks, water, walls with height and shadow, tanks, smoke and fire, then light, glow and weather over it all. */
class BattleView(private val art: Art) {
    private val batch = SpriteBatch(4000)
    private val water = shader(WATER_SHADER); private val blur = shader(BLUR_SHADER); private val bright = shader(BRIGHT_SHADER); private val last = shader(FINAL_SHADER)
    private val cam = OrthographicCamera(); private val flat = Matrix4()
    private var ground: FrameBuffer? = null; private var walls: FrameBuffer? = null; private var shade: FrameBuffer? = null; private var scene: FrameBuffer? = null; private var light: FrameBuffer? = null; private var glowA: FrameBuffer? = null; private var glowB: FrameBuffer? = null
    private var world = World(); private var pw = 0; private var ph = 0
    private var dirtyWalls = true; private var dirtyGround = true
    private val bits = ArrayList<Bit>(600); private val rises = ArrayList<Rise>(); private val marks = ArrayList<Mark>()
    private var time = 0f; private var shake = 0f; private var hurt = 0f; var sepia = false; var calm = false
    private val white by lazy { art["white"] }
    private val H get() = world.h.toFloat()
    private val W get() = world.w.toFloat()
    private val snow = Array(45) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), rnd(.5f, 1.4f), rnd(0f, 6f)) }
    var holiday = false
    /** For the opening scene: how lit the yard is (0 to 1, below 0 for the battle's own light), and floodlights as x, y, size, strength. */
    var dawn = -1f; val floods = ArrayList<FloatArray>()

    fun attach(w: World) { world = w; bits.clear(); rises.clear(); marks.clear(); dirtyWalls = true; dirtyGround = true; hurt = 0f; shake = 0f }
    /** The graphics memory was lost, or the look changed: paint everything again. */
    fun repaint() { dirtyWalls = true; dirtyGround = true }

    /* ---- what the rules ask to show ---- */
    private fun bit(b: Bit) { if (bits.size > 560) bits.removeAt(0); bits += b }
    fun changed() { dirtyWalls = true }
    fun shakeBy(n: Float) { if (!calm) shake = max(shake, n) }
    fun hurt() { hurt = 1f }
    fun points(n: Int, x: Float, y: Float) { rises += Rise("%,d".format(n), x, y) }
    fun tracks(t: Tank) { val big = world.big(t); marks += Mark("trackmark", t.x - DX[t.dir] * 22, t.y - DY[t.dir] * 22, if (big) 82f else 64f, -90f * t.dir, .17f) }
    fun rubble(x: Float, y: Float) { marks += Mark("litter${Random.nextInt(3)}", x, y, rnd(40f, 58f), rnd(0f, 360f), .95f) }
    fun puff(kind: String, x: Float, y: Float, n: Int, r: Float) = repeat(n) {
        val c = when (kind) { "dust" -> DUST; "mud" -> MUDC; "spray" -> SPRAY; "hoverdust" -> DUST; "trail" -> PALE; else -> SMOKE }
        val a = when (kind) { "spray" -> .7f; "hoverdust" -> .22f; "trail" -> .55f; "dust" -> .5f; else -> .6f }
        val s = if (kind == "trail") 0f else r
        bit(Bit("smoke${Random.nextInt(4)}", false, x + rnd(-s, s), y + rnd(-s, s), rnd(-.5f, .5f), if (kind == "trail") -.1f else rnd(-.8f, .1f), rnd(r * .8f, r * 1.5f), .45f, rnd(20f, 44f), c, a, rnd(0f, 360f), rnd(-1f, 1f)))
    }
    fun chips(kind: String, x: Float, y: Float, n: Int) {
        if (kind == "spark") { repeat(n + 2) { val a = rnd(0f, 6.28f); val v = rnd(2f, 8f); bit(Bit("streak", true, x, y, cos(a) * v, sin(a) * v, rnd(7f, 13f), -.2f, rnd(8f, 18f), HOT, 1f, -Math.toDegrees(a.toDouble()).toFloat() + 90, 0f, .9f)) }; return }
        val cols = when (kind) { "brick" -> BRICKS; "stone" -> STONES; "metal" -> METALS; else -> WRECKS }
        repeat(n) { val a = rnd(0f, 6.28f); val v = rnd(1f, 5.5f); bit(Bit("chip${Random.nextInt(3)}", false, x, y, cos(a) * v, sin(a) * v, rnd(2.5f, 6f), 0f, rnd(24f, 50f), cols.random(), 1f, rnd(0f, 360f), rnd(-14f, 14f), .91f)) }
    }
    fun muzzle(x: Float, y: Float, dir: Int, big: Boolean) {
        bit(Bit("flare", true, x, y, 0f, 0f, if (big) 34f else 26f, 1.4f, 6f, HOT, 1f, rnd(0f, 90f), 0f, 1f, 150f)); bit(Bit("fire${Random.nextInt(4)}", true, x + DX[dir] * 5, y + DY[dir] * 5, DX[dir] * .8f, DY[dir] * .8f, if (big) 20f else 15f, .8f, 8f, Color.WHITE, 1f, rnd(0f, 360f)))
        repeat(2) { bit(Bit("smoke${Random.nextInt(4)}", false, x, y, DX[dir] * rnd(.4f, 1.5f) + rnd(-.3f, .3f), DY[dir] * rnd(.4f, 1.5f) + rnd(-.3f, .3f), rnd(7f, 11f), .5f, rnd(16f, 28f), PALE, .4f, rnd(0f, 360f))) }
    }
    fun spark(x: Float, y: Float) { bit(Bit("flare", true, x, y, 0f, 0f, 22f, .8f, 8f, HOT, .9f, rnd(0f, 90f), 0f, 1f, 90f)); bit(Bit("fire${Random.nextInt(4)}", true, x, y, 0f, 0f, 13f, .9f, 9f, Color.WHITE, 1f, rnd(0f, 360f))) }
    fun boom(x: Float, y: Float, big: Boolean) {
        val k = if (big) 1.6f else 1f
        bit(Bit("glow", true, x, y, 0f, 0f, 78f * k, 3f, 14f, HOT, .9f, lamp = 330f * k)); bit(Bit("ring", true, x, y, 0f, 0f, 18f * k, 5.2f * k, 16f, PALE, .55f))
        repeat((9 * k).toInt()) { bit(Bit("smoke${Random.nextInt(4)}", false, x + rnd(-18f, 18f), y + rnd(-18f, 18f), rnd(-.9f, .9f), rnd(-1.7f, -.3f), rnd(17f, 30f) * k, .62f, rnd(45f, 95f), SOOT, .85f, rnd(0f, 360f), rnd(-1.2f, 1.2f), .985f)) }
        repeat((14 * k).toInt()) { val a = rnd(0f, 6.28f); val v = rnd(.3f, 3f) * k; bit(Bit("fire${Random.nextInt(4)}", true, x + cos(a) * 9, y + sin(a) * 9, cos(a) * v, sin(a) * v, rnd(16f, 34f) * k, .35f, rnd(15f, 36f), Color.WHITE, .95f, rnd(0f, 360f), rnd(-4f, 4f), .94f, 60f)) }
        repeat((16 * k).toInt()) { val a = rnd(0f, 6.28f); val v = rnd(3f, 10f) * k; bit(Bit("streak", true, x, y, cos(a) * v, sin(a) * v, rnd(9f, 18f), -.15f, rnd(14f, 30f), HOT, 1f, -Math.toDegrees(a.toDouble()).toFloat() + 90, 0f, .92f)) }
        chips("wreck", x, y, (13 * k).toInt()); marks += Mark("scorch${Random.nextInt(3)}", x, y, rnd(105f, 135f) * k, rnd(0f, 360f), .85f)
    }

    /** Moves smoke, fire and sparks on by one tick. */
    fun step() {
        if (shake > .3f) shake *= .87f else shake = 0f; if (hurt > 0) hurt = max(0f, hurt - .03f)
        val i = bits.iterator()
        while (i.hasNext()) { val b = i.next(); b.life--; if (b.life <= 0) { i.remove(); continue }; b.x += b.vx; b.y += b.vy; b.vx *= b.drag; b.vy *= b.drag; b.r = max(.5f, b.r + b.grow); b.turn += b.spin }
        rises.removeAll { it.y -= .55f; --it.life <= 0 }
        if (world.weather == "rain" && !calm) repeat(3) { bit(Bit("ring", true, rnd(0f, W), rnd(0f, H), 0f, 0f, 2f, .5f, 16f, RAINC, .3f)) }
    }

    /* ---- layers that only change now and then ---- */
    private fun fbo(w: Int, h: Int) = FrameBuffer(Pixmap.Format.RGBA8888, max(2, w), max(2, h), false).also { it.colorBufferTexture.setFilter(TextureFilter.Linear, TextureFilter.Linear) }
    private fun size(w: Int, h: Int) {
        if (w == pw && h == ph && ground != null) return
        disposeLayers(); pw = w; ph = h; ground = fbo(w, h); walls = fbo(w, h); shade = fbo(w / 4, h / 4); scene = fbo(w, h); light = fbo(w / 4, h / 4); glowA = fbo(w / 4, h / 4); glowB = fbo(w / 4, h / 4); dirtyWalls = true; dirtyGround = true
    }
    private fun disposeLayers() { for (f in listOf(ground, walls, shade, scene, light, glowA, glowB)) f?.dispose(); ground = null }
    private fun clear(r: Float, g: Float, b: Float, a: Float) { Gdx.gl.glClearColor(r, g, b, a); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT) }
    private fun normal() = batch.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA)
    private fun adding() = batch.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE, GL20.GL_ZERO, GL20.GL_ONE)
    private fun ink(c: Color, a: Float) = batch.setColor(c.r, c.g, c.b, c.a * a)
    private fun rect(x: Float, y: Float, w: Float, h: Float) = batch.draw(white, x, H - y - h, w, h)
    private fun put(name: String, x: Float, y: Float, size: Float, turn: Float = 0f) = batch.pic(art[name], x, H - y, size, turn)
    private inline fun into(f: FrameBuffer, draw: () -> Unit) { f.begin(); batch.projectionMatrix = cam.combined; batch.begin(); normal(); draw(); batch.setColor(Color.WHITE); batch.end(); f.end() }
    private fun whole(f: FrameBuffer, w: Float, h: Float) = batch.draw(f.colorBufferTexture, 0f, 0f, w, h, 0f, 0f, 1f, 1f)
    private inline fun cells(what: (Int) -> Boolean, draw: (Int, Int, Int) -> Unit) { val w = world; for (j in 0 until w.gh) for (i in 0 until w.gw) { val v = w.at(i, j); if (what(v)) draw(v, i, j) } }
    private fun tall(v: Int) = v == BRICK || v == STEEL || v == STONE || v == TITAN

    private fun paintGround() = into(ground!!) {
        dirtyGround = false; marks.clear(); val w = world; val r = Random(w.stage * 31 + if (w.horde) 5 else 0); val n = (w.stage - 1) % MAPS.size; val act = if (w.horde) 0 else actOf(n + 1)
        val tex = art.tex(if (w.horde) "ground_steelyard" else if (act == 2) listOf("ground_dust", "ground_yard")[n % 2] else if (act == 3) listOf("ground_asphalt", "ground_yard", "ground_asphalt")[n % 3] else if (act == 4) listOf("ground_steelyard", "ground_asphalt")[n % 2] else when (n) { 2, 6, 10, 14 -> "ground_dust"; 1, 3, 5, 11, 13 -> "ground_asphalt"; 7, 8, 12, 15 -> "ground_steelyard"; else -> "ground_yard" })
        val ox = r.nextFloat(); batch.color = when (act) { 2 -> Color(1f, .94f, .84f, 1f); 3 -> Color(.8f, .93f, 1f, 1f); 4 -> Color(1f, .85f, .82f, 1f); else -> Color.WHITE }; batch.draw(tex, 0f, 0f, W, H, ox, 0f, ox + W / 512, H / 512)
        // a road down the middle, stripes at the gates and round the base
        ink(Color.WHITE, .8f); var y = 100f; while (y < H - 190) { put("dash", w.bx + 32f, y, 26f); y += 128 }
        ink(Color.WHITE, .62f); for (c in w.doors()) put("hazard", c * T + 32f, 32f, 64f); for (c in -2..2) put("hazard", w.bx + 32f + c * 64, H - 132, 64f)
        repeat(w.cols * w.rows / 34) { ink(Color.WHITE, .9f); put("manhole", (r.nextInt(w.cols) + .5f) * T, (1 + r.nextInt(w.rows - 2) + .5f) * T, 46f) }
        repeat(w.cols * w.rows / 22) { ink(Color.WHITE, .75f); put("oil${r.nextInt(2)}", r.nextFloat() * W, r.nextFloat() * H, 70 + r.nextFloat() * 90, r.nextFloat() * 360) }
        repeat(w.cols * w.rows / 11) { ink(Color.WHITE, .8f); put("litter${r.nextInt(3)}", r.nextFloat() * W, r.nextFloat() * H, 60 + r.nextFloat() * 30, r.nextFloat() * 360) }
        // old tyre tracks that wander across the yard
        repeat(5) { var x = r.nextFloat() * W; var yy = r.nextFloat() * H; var a = r.nextFloat() * 6.28f; val bend = r.nextFloat() * .05f - .025f; ink(Color.WHITE, .55f); repeat(40) { put("trackmark", x, yy, 60f, Math.toDegrees(-a.toDouble()).toFloat() - 90); x += cos(a) * 14; yy += sin(a) * 14; a += bend } }
        for (k in listOf(MUD, ICE)) for (j in 0 until w.rows) for (i in 0 until w.cols) if (w.floor[j * w.cols + i].toInt() == k) { ink(Color.WHITE, 1f); put(if (k == ICE) "ice" else "mud", i * T + 32f, j * T + 32f, 82f, 90f * ((i * 7 + j * 3) % 4)) }
    }
    private fun paintMarks() { if (marks.isEmpty()) return; into(ground!!) { for (m in marks) { ink(Color.WHITE, m.alpha); put(m.pic, m.x, m.y, m.size, m.turn) } }; marks.clear() }

    private fun paintWalls() {
        dirtyWalls = false; val w = world; val q = Q.toFloat()
        // soft shadows, falling to the lower right
        into(glowA!!) { clear(0f, 0f, 0f, 0f); batch.setColor(0f, 0f, 0f, 1f); cells(::tall) { _, i, j -> rect(i * q - 3, j * q - 2, q + 20, q + 24) }; for (s in w.sheds) rect(s.x - 24, s.y - 22, 64f, 66f); rect(w.bx - 2f, w.by - 2f, 80f, 80f) }
        blurInto(glowA!!, shade!!, 1.6f, 0f); blurInto(shade!!, glowA!!, 0f, 1.6f); shade!!.begin(); clear(0f, 0f, 0f, 0f); copy(glowA!!); shade!!.end()
        into(walls!!) {
            clear(0f, 0f, 0f, 0f)
            // banks round the water, planks over it
            cells({ it == WATER || it == BRIDGE }) { v, i, j ->
                val x = i * q; val y = j * q; fun dry(a: Int, b: Int) = w.at(a, b).let { it != WATER && it != BRIDGE && it != -1 }
                if (dry(i, j - 1)) { ink(BANK, 1f); rect(x, y - 2, q, 5f); batch.setColor(0f, 0f, 0f, .5f); rect(x, y + 3, q, 8f); batch.setColor(0f, 0f, 0f, .22f); rect(x, y + 11, q, 5f) }
                if (dry(i - 1, j)) { ink(BANK, 1f); rect(x - 2, y, 5f, q); batch.setColor(0f, 0f, 0f, .38f); rect(x + 3, y, 5f, q) }
                if (dry(i + 1, j)) { ink(BANKD, 1f); rect(x + q - 3, y, 4f, q) }; if (dry(i, j + 1)) { ink(BANKD, 1f); rect(x, y + q - 3, q, 4f) }
                if (v == BRIDGE) {
                    val vert = w.bridgeDir[(j shr 2) * w.cols + (i shr 2)].toInt() == 1; val p = art["planks"]; val u = (p.u2 - p.u) / 4; val t = (p.v2 - p.v) / 4; val a = i and 3; val b = j and 3
                    batch.setColor(0f, 0f, 0f, .5f); if (vert) { if (w.at(i + 1, j) != BRIDGE) rect(x + q, y, 9f, q) } else if (w.at(i, j + 1) != BRIDGE) rect(x, y + q, q, 11f)
                    batch.setColor(Color.WHITE)
                    if (vert) batch.draw(p.texture, x, H - y - q, q, q, p.u + a * u, p.v + (b + 1) * t, p.u + (a + 1) * u, p.v + b * t)
                    else batch.draw(p.texture, x, H - y - q, q / 2, q / 2, q, q, 1f, 1f, 90f, (p.regionX + b * 32), (p.regionY + a * 32), 32, 32, false, false)
                    ink(BEAM, 1f); if (vert) { if (w.at(i - 1, j) != BRIDGE) rect(x, y, 4f, q); if (w.at(i + 1, j) != BRIDGE) rect(x + q - 4, y, 4f, q) } else { if (w.at(i, j - 1) != BRIDGE) rect(x, y, q, 4f); if (w.at(i, j + 1) != BRIDGE) rect(x, y + q - 4, q, 4f) }
                }
            }
            for (kind in listOf(BRICK, STEEL, STONE, TITAN)) {
                val tex = art.tex(when (kind) { BRICK -> "w_brick"; STEEL -> "w_steel"; STONE -> "w_stone"; else -> if (w.xt > 0) "w_plat" else "w_titan" }); val u = q / T
                // the front, which gives a wall its height
                cells({ it == kind }) { _, i, j -> if (!tall(w.at(i, j + 1))) { val v = (j and 3) * u; batch.setColor(.40f, .36f, .36f, 1f); batch.draw(tex, i * q, H - j * q - q - 11, q, 11f, i * u, v + u, (i + 1) * u, v); batch.setColor(0f, 0f, 0f, .42f); rect(i * q, j * q + q + 7, q, 4f) } }
                cells({ it == kind }) { _, i, j ->
                    val hash = (i * 7349 xor j * 9151) and 15; val sh = .93f + hash * .009f; batch.setColor(sh, sh, sh, 1f); val v = (j and 3) * u; batch.draw(tex, i * q, H - j * q - q, q, q, i * u, v + u, (i + 1) * u, v)
                }
                cells({ it == kind }) { _, i, j ->
                    val x = i * q; val y = j * q; batch.setColor(1f, .9f, .76f, .5f); if (!tall(w.at(i, j - 1))) rect(x, y, q, 2f); batch.setColor(1f, .9f, .76f, .34f); if (!tall(w.at(i - 1, j))) rect(x, y, 2f, q)
                    batch.setColor(0f, 0f, 0f, .45f); if (!tall(w.at(i + 1, j))) rect(x + q - 2, y, 2f, q); if (!tall(w.at(i, j + 1))) rect(x, y + q - 1.5f, q, 1.5f)
                    // broken edges: bites out of the brick where a neighbour is gone
                    if (kind == BRICK) { val h = (i * 31 xor j * 17) and 7; batch.setColor(.14f, .08f, .06f, .9f); if (!tall(w.at(i + 1, j)) && h < 3) rect(x + q - 4, y + h * 4 + 1, 4f, 4f); if (!tall(w.at(i - 1, j)) && h in 2..4) rect(x, y + h * 2 + 1, 3f, 4f) }
                    val worn = w.wear[j * w.gw + i].toInt(); if (kind == STONE && worn > 1) { batch.setColor(.07f, .05f, .04f, .85f); val c = if (worn > 3) 2.4f else 1.4f; line(x + 3, y + 1, x + 9, y + 7, c); line(x + 9, y + 7, x + 6, y + 15, c); if (worn > 3) line(x + 9, y + 7, x + 15, y + 10, c) }
                }
            }
        }
    }
    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float) { val a = kotlin.math.atan2(-(y1 - y0), x1 - x0) * 57.2958f; batch.draw(white, x0, H - y0 - w / 2, 0f, w / 2, hypot(x1 - x0, y1 - y0), w, 1f, 1f, a) }
    private fun copy(from: FrameBuffer) { batch.projectionMatrix = flat.setToOrtho2D(0f, 0f, 1f, 1f); batch.shader = null; batch.begin(); batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ZERO); batch.setColor(Color.WHITE); whole(from, 1f, 1f); batch.end(); batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA) }
    private fun blurInto(from: FrameBuffer, to: FrameBuffer, dx: Float, dy: Float) {
        to.begin(); batch.projectionMatrix = flat.setToOrtho2D(0f, 0f, 1f, 1f); batch.shader = blur; batch.begin(); blur.setUniformf("u_step", dx / from.width, dy / from.height); batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ZERO); batch.setColor(Color.WHITE); whole(from, 1f, 1f); batch.end(); batch.shader = null; batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA); to.end()
    }

    /* ---- tanks ---- */
    private fun skin(t: Tank) = when {
        t.hero && world.xt > 0 -> "t_extreme"; t.hero && world.monster -> "t_monster"
        t.hero -> "t_hero_${paint}${world.level.coerceIn(0, 3)}"; else -> "t_${t.kind}"
    }
    var paint = "olive"
    private fun trackOf(t: Tank) = if (world.big(t)) "b" else when (t.kind) { "scout", "ghost" -> "a"; "heavy" -> "c"; "hero" -> if (world.level > 1) "b" else "a"; else -> "b" }
    private fun ghost(t: Tank) = if (t.kind != "ghost" || t.seen > 0) 1f else if (world.tanks.any { it.ours && hypot(it.x - t.x, it.y - t.y) < 130 }) 1f else .05f
    private fun widthOf(t: Tank) = if (world.big(t)) (if (t.hero && world.xt > 0) 128f else 122f) else 101f
    private fun tank(t: Tank) {
        if (t.arrive > 0) {
            val k = t.arrive / 70f; ink(if (t.friend) GOLD else WARN, .9f * (1 - k * .5f)); put("ring", t.x, t.y, 60 + 50 * k, time * 90); ink(Color.WHITE, (1 - k) * .9f); if (t.kind == "arty") { put("arty_base", t.x, t.y, 96f); put("arty_gun", t.x, t.y, 96f, 180f) } else put("${skin(t)}_${t.dir}", t.x, t.y, widthOf(t) * (1 + k * .4f)); return
        }
        val a = ghost(t); val z = widthOf(t); val hov = world.hovers(t); val b = t.recoil * .7f; val bob = if (hov) sin(time * 5) * 1.5f - 4 else 0f; val x = t.x - DX[t.dir] * b; val y = t.y - DY[t.dir] * b + bob; val s = "${skin(t)}_${t.dir}"
        if (t.kind == "arty") { batch.setColor(0f, 0f, 0f, .45f); put("arty_base", t.x + 7, t.y + 9, 96f); ink(Color.WHITE, 1f); put("arty_base", t.x, t.y, 96f); val r = -t.aim * 57.2958f; val kx = sin(t.aim) * b; val ky = -cos(t.aim) * b; batch.setColor(0f, 0f, 0f, .4f); put("arty_gun", t.x + 5 - kx, t.y + 6 - ky, 96f, r); ink(Color.WHITE, 1f); put("arty_gun", t.x - kx, t.y - ky, 96f, r); if (t.flash > 0) flash("arty_gun", t.x, t.y, 96f, r); return }
        val tr = if (hov || t.kind == "miner" || t.kind == "bomb") null else "track${trackOf(t)}${((t.walk / 2.2f).toInt() % 4).let { if (t.dir == 0 || t.dir == 3) it else it }}_${t.dir}"
        batch.setColor(0f, 0f, 0f, .42f * a); val lift = if (hov) 15f else 7f; if (tr != null) put(tr, t.x + lift, t.y + lift + 3, z) else if (hov) put("hover_${t.dir}", t.x + lift, t.y + lift + 3, z); put(s, x + lift + 2, y + lift + 5, z)
        if (t.hero && world.fast && !hov) { adding(); ink(Color.WHITE, .9f); val l = if (t.moving) rnd(26f, 40f) else 16f; for (o in intArrayOf(-12, 12)) put("fire${Random.nextInt(4)}", t.x - DX[t.dir] * (z * .3f + l * .3f) + DY[t.dir] * o, t.y - DY[t.dir] * (z * .3f + l * .3f) + DX[t.dir] * o, l, rnd(0f, 360f)); normal() }
        ink(Color.WHITE, a); if (hov) put("hover_${t.dir}", t.x, t.y + bob, z) else if (tr != null) put(tr, t.x, t.y, z); put(s, x, y, if (hov) z * .92f else z)
        if (t.flash > 0) flash(s, x, y, z, 0f)
        if (t.carrier) { val on = world.t % 40 < 20; ink(if (on) WARN else BRICK_RED, 1f); put("disc", x, y + 3, 13f); if (on) { adding(); ink(WARN, .9f); put("glow", x, y + 3, 54f); normal() } }
        if (t.kind == "bomb") { ink(GOLD, .75f + .25f * sin(time * 9)); put("ring", t.x, t.y, 104f) }
        if (if (t.hero) world.frozen > 0 else !t.ours && world.jam > 0) { adding(); ink(JAMC, .35f); put("glow", t.x, t.y, 120f); normal(); if (world.t % 9 == t.id % 9) chips("spark", t.x + rnd(-20f, 20f), t.y + rnd(-20f, 20f), 0) }
        if (t.armour > 0 && (t.armour > 90 || t.armour % 16 < 9)) { adding(); val r = if (world.big(t)) 150f else 118f; ink(SHIELD, .8f); put("ring", t.x, t.y, r + sin(time * 6) * 3, time * 40); ink(SHIELD, .2f); put("disc", t.x, t.y, r * .82f); normal() }
        if (t.friend) { adding(); ink(GOLD, .9f); batch.pic(art["ring"], t.x, H - t.y + 58 + sin(time * 3) * 2, 40f, 0f, 14f); normal() }
    }
    private fun flash(s: String, x: Float, y: Float, z: Float, r: Float) { adding(); ink(Color.WHITE, .75f); put(s, x, y, z, r); normal() }

    /* ---- the whole picture ---- */
    /** Draws the battle into the given part of the screen, in pixels from the lower left. */
    /** How finely the battle is drawn. It drops a step whenever the phone can't keep up, so the game stays smooth. */
    private var detail = 1f; private var pace = 0f; private var slowFor = 0f
    private fun keepUp(dt: Float) {
        pace += (dt - pace) * .06f; slowFor = if (pace > 1 / 42f) slowFor + dt else 0f
        if (slowFor > 1.2f && detail > .4f) { detail = max(.4f, detail * .78f); slowFor = 0f; pace = 1 / 60f }
    }
    fun draw(x: Int, y: Int, w: Int, h: Int, dt: Float) {
        keepUp(dt); time += dt; size((w * detail).toInt(), (h * detail).toInt()); cam.setToOrtho(false, W, H); val g = world
        if (dirtyGround) paintGround(); if (dirtyWalls) paintWalls(); paintMarks()
        into(scene!!) {
            clear(0f, 0f, 0f, 1f); batch.disableBlending(); batch.setColor(Color.WHITE); whole(ground!!, W, H); batch.enableBlending()
            // water, joined into strips
            batch.flush(); batch.shader = water; water.setUniformf("u_time", time); val rip = art.tex("ripples"); val q = Q.toFloat()
            for (j in 0 until g.gh) { var i = 0; while (i < g.gw) { if (g.at(i, j).let { it != WATER && it != BRIDGE }) { i++; continue }; val a = i; while (i < g.gw && g.at(i, j).let { it == WATER || it == BRIDGE }) i++; batch.draw(rip, a * q, H - (j + 1) * q, (i - a) * q, q, a * q / 512, (j + 1) * q / 512, i * q / 512, j * q / 512) } }
            batch.shader = null
            batch.setColor(1f, 1f, 1f, .62f); whole(shade!!, W, H); batch.setColor(Color.WHITE)
            for (m in g.mines) { batch.setColor(0f, 0f, 0f, .4f); put("mine", m.x + 3, m.y + 4, 38f); ink(Color.WHITE, 1f); put("mine", m.x, m.y, 38f) }
            for (s in g.sheds) { ink(Color.WHITE, 1f); put(if (s.full) "shed_full" else "shed_open", s.x, s.y, 80f) }
            batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA); batch.setColor(Color.WHITE); whole(walls!!, W, H); normal()
            batch.setColor(.82f, .82f, .82f, 1f); if (g.under(g.bx + 32f, g.by + 32f) == BASE) put(if (g.relay) "relay" else "relay_ruin", g.bx + 32f, g.by + 32f, 79f)
            g.drop?.let { d -> if (d.life > 180 || d.life % 24 < 15) { val lift = 3 + sin(time * 4) * 2; batch.setColor(0f, 0f, 0f, .4f); put("drop_${d.kind}", d.x + 6 + lift, d.y + 8 + lift, 64f); adding(); ink(HOT, .3f + .12f * sin(time * 5)); put("glow", d.x, d.y, 130f); normal(); ink(Color.WHITE, 1f); put("drop_${d.kind}", d.x, d.y - lift, 66f) } }
            g.wreck?.let { batch.setColor(.32f, .3f, .28f, 1f); put("trackb0_0", it.x, it.y, 118f); put("t_angel_0", it.x, it.y, 118f) }
            for (q2 in g.strikes) { val k = 1 - q2.life / 120f; ink(WARN, .35f + .5f * k); put("ring", q2.x, q2.y, 150 - 26 * k, time * 60); ink(BRICK_RED, .16f + .2f * k); put("disc", q2.x, q2.y, 122f); ink(WARN, .9f); put("ring", q2.x, q2.y, 122 * (1 - k) + 14) }
            for (t in g.tanks) if (t.kind != "boss") tank(t); for (t in g.tanks) if (t.kind == "boss") tank(t)
            g.fortress?.let(::fort)
            for (s in g.shells) { adding(); ink(if (s.ours) HOT else WARN, .55f); put("glow", s.x, s.y, if (s.dmg > 1) 46f else 36f); ink(if (s.ours) HOT else WARN, .7f); put("streak", s.x - DX[s.dir] * 15, s.y - DY[s.dir] * 15, 13f * (if (s.dir % 2 == 0) 1f else 1f), -90f * s.dir); normal(); ink(if (s.ours) Color.WHITE else FOESHELL, 1f); put("shell", s.x, s.y, if (s.dmg > 1) 15f else 13f, -90f * s.dir) }
            for (b in bits) if (!b.add) { val k = b.life / b.max; ink(b.color, b.alpha * min(1f, k * 1.6f)); put(b.pic, b.x, b.y, b.r * 2, b.turn) }
            for (v in g.trees) { val cx = v % 100 * T + 32f; val cy = v / 100 * T + 32f; batch.setColor(0f, 0f, 0f, .36f); val sway = if (calm) 0f else sin(time * 1.3f + v) * 1.6f; put("tree${v % 3}", cx + 12, cy + 15, 112f, v * 37f % 360); batch.setColor(.96f, .98f, .9f, 1f); put("tree${v % 3}", cx + sway, cy + sway * .5f, 108f) }
            adding(); for (b in bits) if (b.add) { val k = b.life / b.max; ink(b.color, b.alpha * min(1f, k * 1.7f)); put(b.pic, b.x, b.y, b.r * 2, b.turn) }; normal()
            for (q2 in g.strikes) { val m = g.missileAt(q2, q2.life.toFloat()); val n = g.missileAt(q2, max(0f, q2.life - 2f)); batch.setColor(0f, 0f, 0f, .35f); put("rocket", m[3] + 6, m[4] + 8, 46f, kotlin.math.atan2(-(n[1] - m[1]), n[0] - m[0]) * 57.2958f - 90); batch.setColor(Color.WHITE); put("rocket", m[0], m[1], 46 * m[2], kotlin.math.atan2(-(n[1] - m[1]), n[0] - m[0]) * 57.2958f - 90) }
            g.plane?.let { p -> val k = p.t / p.max.toFloat(); val px = if (p.dir > 0) -120 + (W + 240) * k else W + 120 - (W + 240) * k; val n = if (p.foe) "jet_foe" else "jet"; val r = if (p.dir > 0) -90f else 90f; batch.setColor(0f, 0f, 0f, .3f); put(n, px + 44, p.y + 64, 190f, r); for (o in intArrayOf(-7, 7)) { ink(Color.WHITE, .22f); batch.draw(white, if (p.dir > 0) px - 260 else px + 60, H - p.y + o, 200f, 3f) }; ink(Color.WHITE, 1f); put(n, px, p.y, 210f, r) }
            if (g.weather == "rain") { ink(RAINC, .3f); for (n in 0 until 120) { val v = 1.1f + (n % 7) * .1f; val px = ((n * 97.3f - time * 90) % W + W) % W; val py = (n * 61.7f + time * 900 * v) % (H + 40) - 20; batch.draw(white, px, H - py, 0f, 0f, 1.5f, 26 * v, 1f, 1f, -8f) } }
            val fall = flurry(); if (fall > 0) { ink(Color.WHITE, .8f * fall); for (f in snow) { f[1] = (f[1] + f[2] * dt * .09f) % 1; put("disc", ((f[0] + sin(time + f[3]) * .01f) % 1 + 1) % 1 * W, f[1] * H, 3 + f[2] * 4) } }
        }
        lights(); compose(x, y, w, h)
    }
    /** How hard it snows, 0 to 1: over the holidays only, a short flurry now and then, and never on maps with rain or sandstorms. */
    private fun flurry(): Float {
        if (!holiday || world.weather.isNotEmpty()) return 0f
        val t = time % 160 - 45; return if (t < 0 || t > 14) 0f else min(1f, min(t, 14 - t) / 2.5f)
    }
    private fun fort(f: Fortress) {
        batch.setColor(0f, 0f, 0f, .5f); put("fortress", f.x + 14, f.y + 18, 192f, 180f); ink(Color.WHITE, 1f); put("fortress", f.x, f.y, 192f, 180f); if (f.flash > 0) flash("fortress", f.x, f.y, 192f, 180f)
        for (u in f.guns) { val x = f.x + u.dx; val y = f.y + u.dy; if (u.hp <= 0) { ink(Color.WHITE, 1f); put("scorch1", x, y, 66f); if (world.t % 9 == 0) puff("smoke", x, y, 1, 12f); continue }; val r = -u.a * 57.2958f; batch.setColor(0f, 0f, 0f, .42f); put("turret", x + 6, y + 8, 128f, r); ink(Color.WHITE, 1f); put("turret", x, y, 128f, r) }
    }
    private fun lights() {
        val g = world; val f = light!!; val sand = g.weather == "sand"
        f.begin(); if (dawn >= 0) clear(.03f + .5f * dawn, .04f + .47f * dawn, .07f + .42f * dawn, 1f) else if (g.night) clear(.13f, .155f, .235f, 1f) else if (g.weather == "rain") clear(.37f, .42f, .49f, 1f) else if (sand) clear(.52f, .47f, .40f, 1f) else clear(.55f, .53f, .50f, 1f)
        batch.projectionMatrix = cam.combined; batch.begin(); adding(); val n = if (g.night || dawn in 0f..(.4f)) 1f else .25f
        fun lamp(x: Float, y: Float, r: Float, c: Color, a: Float) { ink(c, a); put("glow", x, y, r * 2) }
        for (t in g.tanks) if (t.arrive == 0) {
            if (t.ours) { lamp(t.x, t.y, 130f, WARM, .55f * n); ink(WARM, .85f * n); val far = if (floods.isNotEmpty()) 620f else 390f; put("beam", t.x + DX[t.dir] * far * .474f, t.y + DY[t.dir] * far * .474f, far, -90f * t.dir) } else if (t.kind != "ghost" || ghost(t) > .5f) { if (t.carrier) lamp(t.x, t.y, 60f, WARN, .7f * n) }
        }
        for (l in floods) lamp(l[0], l[1], l[2], WARM, l[3])
        lamp(g.bx + 32f, g.by + 32f, 170f, WARM, if (g.night || dawn in 0f..(.4f) && floods.isEmpty() && g.t > 90) .6f else 0f); for (s in g.shells) lamp(s.x, s.y, 74f, if (s.ours) HOT else WARN, .32f + .25f * n)
        for (s in g.sheds) if (s.full) lamp(s.x + 20, s.y - 20, 84f, WARM, .75f * n); for (m in g.mines) lamp(m.x, m.y, 26f, WARN, .8f * n); for (q in g.strikes) lamp(q.x, q.y, 90f, WARN, .5f)
        g.drop?.let { lamp(it.x, it.y, 90f, HOT, .6f * n + .1f) }; g.fortress?.let { lamp(it.x, it.y + 70, 200f, WARN, .6f * n) }
        for (b in bits) if (b.add) { val k = b.life / b.max; if (b.lamp > 0) lamp(b.x, b.y, b.lamp, HOT, min(1f, k * 1.4f) * (if (b.lamp > 200) .85f else .3f)) }
        batch.setColor(Color.WHITE); batch.end(); f.end()
    }
    private fun bind(s: ShaderProgram, name: String, t: Texture, unit: Int) { t.bind(unit); s.setUniformi(name, unit); Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0) }
    private fun compose(x: Int, y: Int, w: Int, h: Int) {
        val a = glowA!!; val b = glowB!!
        a.begin(); batch.projectionMatrix = flat.setToOrtho2D(0f, 0f, 1f, 1f); batch.shader = bright; batch.begin(); bind(bright, "u_light", light!!.colorBufferTexture, 1); batch.disableBlending(); whole(scene!!, 1f, 1f); batch.end(); batch.shader = null; a.end(); batch.enableBlending()
        blurInto(a, b, 1.3f, 0f); blurInto(b, a, 0f, 1.3f); blurInto(a, b, 2.4f, 0f); blurInto(b, a, 0f, 2.4f)
        val sx = if (shake > 0) rnd(-shake, shake) * w / W else 0f; val sy = if (shake > 0) rnd(-shake, shake) * w / W else 0f
        Gdx.gl.glViewport(x, y, w, h); Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST); Gdx.gl.glScissor(x, y, w, h)
        batch.projectionMatrix = flat.setToOrtho2D(-sx, -sy, w.toFloat(), h.toFloat()); batch.shader = last; batch.begin(); batch.disableBlending()
        bind(last, "u_light", light!!.colorBufferTexture, 1); bind(last, "u_glow", a.colorBufferTexture, 2); bind(last, "u_noise", art.tex("ripples"), 3)
        val g = world; val sand = if (g.weather == "sand" && g.storm > 0) min(1f, min(g.storm, 720 - g.storm) / 120f) else 0f; val ours = g.tanks.filter { it.ours }
        last.setUniformf("u_time", time % 1000); last.setUniformf("u_sand", sand); last.setUniformf("u_sepia", if (sepia) 1f else 0f); last.setUniformf("u_hurt", hurt); last.setUniformf("u_size", W, H)
        for (i in 0..1) { val t = ours.getOrNull(i); last.setUniformf("u_eye[$i]", t?.x ?: (g.bx + 32f), H - (t?.y ?: (g.by + 32f)), 290f) }
        val m = 16f; batch.draw(scene!!.colorBufferTexture, 0f, 0f, w.toFloat(), h.toFloat(), 0f, 0f, 1f, 1f); if (m < 0) return
        batch.end(); batch.shader = null; batch.enableBlending(); batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        labels(w); Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST); Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
    }
    /** Health bars, points and counters, drawn over the light so they always read. */
    private fun labels(pixels: Int) {
        val g = world; val u = W / (pixels / art.dp); batch.projectionMatrix = cam.combined; batch.begin(); val f = art.font("bold", 15, true)
        fun text(s: String, x: Float, y: Float, c: Color, a: Float = 1f) { f.data.setScale(u / art.dp); f.setColor(c.r, c.g, c.b, a); f.draw(batch, s, x - 150, H - y + 8 * u, 300f, Align.center, false) }
        fun bar(x: Float, y: Float, w: Float, n: Int, max: Int, c: Color) { batch.setColor(0f, 0f, 0f, .72f); rect(x - w / 2 - 2, y - 2, w + 4, 9f); val s = w / max; for (i in 0 until n) { ink(c, 1f); rect(x - w / 2 + i * s, y, s - 1.5f, 5f) } }
        for (t in g.tanks) if (t.arrive == 0) {
            if (t.kind == "heavy" && t.hp < 4) bar(t.x, t.y - 48, 46f, t.hp, 4, INK)
            if (g.big(t)) bar(t.x, t.y - 66, 72f, t.hp, if (t.max > 0) t.max else MONSTER_HP, if (t.hero) HOT else if (t.friend) GOLD else WARN)
            if (t.gun > 0) for (i in 0 until t.gun) { ink(GOLD, 1f); put("sym_arrow", t.x + (i - (t.gun - 1) / 2f) * 16, t.y - 48, 15f) }
            if (t.friend && t.life > 0) text("${(t.life + 59) / 60}s", t.x + 60, t.y - 58, GOLD)
            if (t.hero) { if (g.carry > 0) text(if (g.carry > 1) "Prisoners ${g.carry}" else "Prisoners", t.x, t.y + 58, INK); if (g.hover in 1..599) text("${(g.hover + 59) / 60}s", t.x + 52, t.y - 44, SHIELD) }
        }
        g.fortress?.let { v -> for (n in v.guns) if (n.hp > 0) bar(v.x + n.dx, v.y + n.dy - 40, 44f, n.hp, 16, WARN) }
        g.wreck?.let { w -> batch.setColor(0f, 0f, 0f, .7f); rect(w.x - 34, w.y - 66, 68f, 9f); ink(GOLD, 1f); rect(w.x - 32, w.y - 64, 64f * min(1f, w.hold / 180f), 5f) }
        if (g.titan > 0 && !g.demo && !g.extreme) text(clock(g.titan), g.bx + 32f, g.by - 48f, if (g.titan < 600 && g.titan % 40 < 20) WARN else INK)
        for (r in rises) text(r.text, r.x, r.y, GOLD, min(1f, r.life / 20f))
        f.data.setScale(1 / art.dp); batch.setColor(Color.WHITE); batch.end()
    }
    fun dispose() { disposeLayers(); batch.dispose(); for (s in listOf(water, blur, bright, last)) s.dispose() }

    private companion object {
        fun c(s: String): Color = Color.valueOf(s)
        val HOT = c("ffc46a"); val WARM = c("ffe2b0"); val WARN = c("ff5a3c"); val SHIELD = c("9fdcff"); val JAMC = c("7fb4ff"); val RAINC = c("cfe0f0"); val FOESHELL = c("ffb39a")
        val DUST = c("a8937c"); val MUDC = c("4a3220"); val SPRAY = c("d5eef2"); val PALE = c("e8ddcf"); val SMOKE = c("6b645e"); val SOOT = c("37322f"); val BANK = c("948878"); val BANKD = c("675d52"); val BEAM = c("38281a")
        val BRICKS = listOf("a4472a", "c86a40", "6f2f1d", "8d8072").map(::c); val STONES = listOf("a39d94", "6b665f").map(::c); val METALS = listOf("8a8f94", "565a5e").map(::c); val WRECKS = listOf("2a2522", "6b625a", "c9502a", "181513").map(::c)
    }
}
