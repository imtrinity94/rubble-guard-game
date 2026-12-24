package com.imtrinity94.rubbleguard

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.viewport.ScreenViewport
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class Mode { LOADING, INTRO, TITLE, PLAY, PAUSE, CLEAR, OVER }
enum class Battle(val title: String, val text: String, val picture: String) {
    MAPS("Campaign", "50 maps in five acts, from the yard to the Iron Capital. Three stars on each.", "hero"),
    HORDE("Last stand", "Endless waves of up to 12 tanks. You start with the level 4 gun and stone walls.", "hero3"),
    GOD("God mode", "Drive a triple-gun monster tank. An enemy monster closes every wave.", "monster"),
    EXTREME("Extreme mode", "Four guns and a platinum base, against monsters, artillery and the Fortress.", "extreme"),
    ANGEL("Angel mode", "The campaign with an angel tank at your side, for double points.", "angel"),
    DAILY("Daily challenge", "One map a day, the same for everyone. Clear it for 2 medals.", "ghost")
}

/** The app itself: startup, screens, controls, music, saving. */
class RubbleGuard(val platform: Platform, private val dpOverride: Float = 0f) : ApplicationAdapter(), Show {
    var mode = Mode.LOADING; private set
    lateinit var art: Art; lateinit var ui: Ui; lateinit var stage: Stage; lateinit var view: BattleView; private lateinit var screens: Screens
    private lateinit var batch: SpriteBatch; private lateinit var shapes: ShapeRenderer
    var store = Store(); var world = World(); private var intro: Intro? = null
    private var dp = 1f; private var acc = 0f; private var clockT = 0f; private var ready = false
    /** A battle waiting to be continued. */
    var battle: World? = null
    private var stars: List<Mission>? = null; var freshStars = 0; private set; var wolf = false; private set; var dailyMedals = 0; private set
    val missions get() = stars

    /* ---- layout, in interface units from the lower left ---- */
    val sw get() = Gdx.graphics.width / dp
    val sh get() = Gdx.graphics.height / dp
    var top = 0f; private set; var side = 0f; private set
    private var fx = 0f; private var fy = 0f; private var fw = 0f; private var fh = 0f; var strip = 0f; private set
    val tallScreen get() = sh / sw > 1.12f
    private fun wantSize(): Pair<Int, Int> {
        measure(true); val a = sw - 2 * side; val b = sh - top - HUD - strip; val r: Int; var c = 13
        if (a <= b * 1.02f) r = (b / (a / 13)).roundToInt().coerceIn(11, 23) else { r = if (b < 520) 11 else 13; c = (2 * ((a / (b / r) - 1) / 2).roundToInt() + 1).coerceIn(13, 27) }
        return c to r
    }
    /** On tall screens the buttons have a panel below the field. On the others they lie over its lower corners. Those are closed to tanks, all but the outermost tile, so a tank can be partly under a button but never lost there. */
    private fun wantCorner(size: Pair<Int, Int>): Pair<Int, Int> {
        measure(true); if (strip > 0) return 0 to 0; val (c, r) = size; val tile = min((sw - 2 * side) / c, (sh - top - HUD) / r); val n = ceil(150 / tile).toInt() - 1
        return n.coerceIn(1, (c shr 1) - 3) to n.coerceIn(1, (r * .4f).toInt())
    }
    /** The field that suits this screen. Also closes the corners under the buttons, for the map about to start. */
    private fun World.fit() = wantSize().also { val (c, r) = wantCorner(it); cornerC = c; cornerR = r }
    private fun World.fits() = wantSize().let { it == cols to rows && wantCorner(it) == cornerC to cornerR && (cornerC == 0 || wayOut == 1) }
    /** With a controller connected there are no buttons, so the field can use the whole screen. [buttons] measures as if they were there. */
    private fun measure(buttons: Boolean = !padOn) {
        top = Gdx.graphics.safeInsetTop / dp; side = max(Gdx.graphics.safeInsetLeft, Gdx.graphics.safeInsetRight) / dp
        strip = if (buttons && sh > sw * 1.2f) (sh * .22f).coerceIn(172f, 216f) else 0f
    }
    private fun place() {
        measure(); val a = sw - 2 * side; val b = if (mode == Mode.TITLE || mode == Mode.INTRO) sh else sh - top - HUD - strip
        if (mode == Mode.TITLE || mode == Mode.INTRO) { val k = max(sw / world.w, sh / world.h); fw = world.w * k; fh = world.h * k; fx = (sw - fw) / 2; fy = (sh - fh) / 2; return }
        val k = min(a / world.w, b / world.h); fw = world.w * k; fh = world.h * k; fx = (sw - fw) / 2; fy = strip + (b - fh)
    }

    /* ---- starting up ---- */
    override fun create() {
        dp = if (dpOverride > 0) dpOverride else Gdx.graphics.density.coerceAtLeast(.75f)
        // very small or very large windows: scale the interface so it always fits
        val narrow = min(Gdx.graphics.width, Gdx.graphics.height) / dp; if (narrow < 330) dp *= narrow / 330 else if (narrow > 900) dp *= narrow / 900
        store = Store.read(platform.loadProgress()); battle = World.read(platform.loadBattle())
        art = Art(dp); batch = SpriteBatch(); shapes = ShapeRenderer(); stage = Stage(ScreenViewport().apply { unitsPerPixel = 1 / dp })
        Gdx.input.setCatchKey(Input.Keys.BACK, true); Gdx.input.inputProcessor = InputMultiplexer(back, stage, touch, keys)
    }
    private fun loaded() {
        ready = true; ui = Ui(art) { play("click") }; view = BattleView(art); screens = Screens(this); look()
        val d = Calendar.getInstance(); val m = d.get(Calendar.MONTH); val day = d.get(Calendar.DAY_OF_MONTH); view.holiday = m == 11 && day >= 24 || m == 0 && day <= 1
        if (platform.refit) {
            val b = battle
            if (refitPlaying() && b != null) { val again = !b.fits() && !b.won; carryOn(quiet = true); screens.openDoors("Screen changed", if (again) (if (b.horde) "This wave starts again" else "The map starts again") else "Your battle continues"); return }
            toTitle(); screens.openDoors("Rubble Guard", ""); return
        }
        mode = Mode.INTRO; opening()
    }
    /** The menu goes below the name where there is height for it, and beside it on low, wide screens. */
    val menuBeside get() = sh < 620 && sw > sh
    /** Sets up the opening scene, with the name in the part of the screen the menu leaves free. */
    private fun opening() {
        val rows: Int; val cols: Int
        if (sw > sh) { rows = 11; cols = (2 * ((sw / (sh / 11) - 1) / 2).roundToInt() + 1).coerceIn(13, 27) } else { cols = 13; rows = (13 * sh / sw).roundToInt().coerceIn(11, 26) }
        val cell = max(sw / cols, sh / rows) / 4; val cutX = (cols * 4 - sw / cell) / 2; val cutY = (rows * 4 - sh / cell) / 2; val free = if (menuBeside) sh else sh - MENU
        val mid = if (menuBeside) cutX + (sw - min(360f, sw * .42f) - side - 20) / cell / 2 else cols * 2f
        val high = if (menuBeside) 21 else 25; val top = cutY + max((top / cell) + 1.5f, (free / cell - high) / 2)
        intro = Intro(view, cols, rows, Spot(mid.roundToInt(), top.roundToInt())) { play(it) }; world = intro!!.world; view.dawn = 0f; place()
    }
    private fun refitPlaying() = Gdx.app.getPreferences("refit").let { p -> val on = p.getBoolean("playing", false); p.putBoolean("playing", false); p.flush(); on }
    /** Called just before the app restarts for a new screen size. */
    fun prepareRefit() { val on = mode == Mode.PLAY || mode == Mode.PAUSE; keepBattle(); save(); Gdx.app.getPreferences("refit").apply { putBoolean("playing", on); flush() } }
    /** One line on what the game is doing, for the tests. */
    fun state() = "$mode ${world.cols}x${world.rows} score=${world.score} t=${world.t} map=${world.stage} pad=$padOn doors=${ready && screens.busy} screen=${Gdx.graphics.width}x${Gdx.graphics.height}"
    fun look() { view.paint = PAINTS[store.paint].sprite; view.sepia = store.newsreel; view.repaint() }
    fun save() = platform.saveProgress(store.toJson())

    /* ---- battles ---- */
    private fun begin(w: World) { world = w; w.show = this; w.ups = store.ups; view.attach(w); w.dir = -1; w.fire = false; intro = null; view.floods.clear(); place(); screens.hudShown = -1; view.dawn = -1f }
    fun toTitle() { mode = Mode.TITLE; stopLoops(); if (intro == null) opening() else place(); intro?.finish(); platform.awake(false); screens.title() }
    private fun start(name: String, line: String, go: () -> Unit) = screens.doors(name, line) { mode = Mode.PLAY; go(); platform.awake(true); screens.battle(); keepBattle() }
    fun launch(kind: Battle, map: Int) {
        logAbandoned(); val w = World(); w.diffKey = store.diff; w.ups = store.ups; w.angelMode = kind == Battle.ANGEL; w.extreme = kind == Battle.EXTREME; w.god = kind == Battle.GOD || w.extreme; w.horde = kind == Battle.HORDE || w.god
        val s = STORY[(map - 1) % STORY.size]; val (a, b) = if (kind == Battle.MAPS || kind == Battle.ANGEL) "Map $map: ${s.first}" to s.second else kind.title to if (kind == Battle.DAILY) "The same battle for everyone today." else if (kind == Battle.EXTREME) "Everything they have is coming." else if (kind == Battle.GOD) "Drive it like you stole it." else "Hold as long as you can."
        start(a, b) { mode = Mode.PLAY; if (kind == Battle.DAILY) w.startDaily(w.fit()) else w.fresh(if (w.horde) 1 else map, w.fit()); begin(w) }
    }
    private fun logAbandoned() { battle?.let { if (it.score > 0) store.log(LogEntry(System.currentTimeMillis(), it.modeName, it.stage, it.score, 0, if (it.daily != 0) "medium" else it.diffKey, if (it.cheated) 1 else 0)) }; dropBattle() }
    fun dropBattle() { battle = null; platform.saveBattle(null) }
    fun nextMap() { val w = world; val n = w.stage + 1; val s = STORY[(n - 1) % STORY.size]; start("Map $n: ${s.first}", s.second) { w.startStage(n, w.fit()); begin(w) } }
    fun again() { val w = world; if (w.daily != 0) launch(Battle.DAILY, 1) else launch(if (w.extreme) Battle.EXTREME else if (w.god) Battle.GOD else if (w.horde) Battle.HORDE else if (w.angelMode) Battle.ANGEL else Battle.MAPS, w.stage) }
    /** Goes on with the saved battle. If the screen has another shape now, its map starts again in the new layout. */
    fun carryOn(quiet: Boolean = false) {
        val w = battle ?: return; val go = {
            mode = Mode.PLAY; w.show = this; if (w.endIn > 0 && w.won) w.startStage(w.stage + 1, w.fit()) else if (!w.fits()) w.restart(w.fit())
            begin(w); platform.awake(true); screens.battle(); screens.countdown()
        }
        if (quiet) go() else screens.doors(if (w.horde || w.daily != 0) w.modeName else "Map ${w.stage}", "Back to the fight", go)
    }
    fun pauseGame() { if (mode != Mode.PLAY) return; mode = Mode.PAUSE; world.dir = -1; world.fire = false; thumb = -1; trigger = -1; stopLoops(); keepBattle(); platform.awake(false); screens.pause() }
    fun unpause() { mode = Mode.PLAY; platform.awake(true); screens.battle(); screens.countdown() }
    fun cheat(extreme: Boolean) { world.cheated = true; if (extreme) world.goExtreme() else world.fullPower(); unpause() }
    /** Saves the battle exactly as it stands. */
    private fun keepBattle() { if (world.demo || mode != Mode.PLAY && mode != Mode.PAUSE || world.endIn > 0 && !world.won) return; battle = world; platform.saveBattle(world.toJson()) }

    /** The battle is over: scores, stars and medals. */
    override fun finished() {
        val w = world; if (w.demo) { w.level = 0; w.startStage((1..3).random(), w.cols to w.rows); return }
        val s = store; val board = if (w.angelMode) "angelBest" else if (w.extreme) "extremeBest" else if (w.god) "godBest" else if (w.horde) "hordeBest" else "best"
        if (!w.cheated && w.daily == 0) { when (board) { "best" -> s.best = max(s.best, w.score); "hordeBest" -> s.hordeBest = max(s.hordeBest, w.score); "extremeBest" -> s.extremeBest = max(s.extremeBest, w.score); "godBest" -> s.godBest = max(s.godBest, w.score); else -> s.angelBest = max(s.angelBest, w.score) }; platform.score(board, w.score) }
        tally("time", w.t / 60); if (!w.won || w.daily != 0) s.log(LogEntry(System.currentTimeMillis(), w.modeName, w.stage, w.score, if (w.won) 1 else 0, if (w.daily != 0) "medium" else w.diffKey, if (w.cheated) 1 else 0))
        stars = null; freshStars = 0; dailyMedals = 0; wolf = false
        if (w.daily != 0) { val d = s.dailyFor(w.daily); if (!w.cheated) { d.best = max(d.best, w.score); if (w.won && !d.done) { d.done = true; s.medals += 2; dailyMedals = 2; tally("dailies") } } }
        else if (w.won && !w.horde && !w.cheated) {
            val ms = w.missions(false); val key = "m${(w.stage - 1) % MAPS.size + 1}"; val had = s.stars[key] ?: 0; var got = 0; ms.forEachIndexed { i, m -> if (m.done) got = got or (1 shl i) }
            freshStars = Integer.bitCount(got and had.inv()); s.stars = s.stars + (key to (had or got)); s.medals += freshStars; stars = ms
            wolf = w.lives == 1 && w.startLives > 1; if (wolf) { s.medals++; feat("lone_wolf") }; if (w.diffKey == "hard") feat("hard_target")
        }
        val first = s.veteran == 0; s.veteran = 1; stopLoops(); platform.awake(false)
        if (w.won) { mode = Mode.CLEAR; if (w.daily == 0) { s.open = max(s.open, min(MAPS.size, w.stage + 1)); battle = w; w.endIn = 1; platform.saveBattle(w.toJson()) } else dropBattle(); play("win") } else { mode = Mode.OVER; dropBattle(); play("lose") }
        checkTrophies(); save(); screens.result(first)
    }

    /* ---- what the rules tell the app ---- */
    override fun sound(name: String) = play(name)
    override fun puff(kind: String, x: Float, y: Float, n: Int, r: Float) = view.puff(kind, x, y, n, r)
    override fun chips(kind: String, x: Float, y: Float, n: Int) = view.chips(kind, x, y, n)
    override fun boom(x: Float, y: Float, big: Boolean) = view.boom(x, y, big)
    override fun muzzle(x: Float, y: Float, dir: Int, big: Boolean) = view.muzzle(x, y, dir, big)
    override fun spark(x: Float, y: Float) = view.spark(x, y)
    override fun points(n: Int, x: Float, y: Float) = view.points(n, x, y)
    override fun tracks(t: Tank) = view.tracks(t)
    override fun shake(n: Float) { if (mode == Mode.PLAY) view.shakeBy(n) }
    override fun rumble(ms: Int) { if (store.haptics && !world.demo && !padOn) platform.rumble(ms); if (ms >= 100) view.hurt() }
    override fun rubble(x: Float, y: Float) = view.rubble(x, y)
    override fun changed() = view.changed()
    override fun tally(k: String, n: Int) { store.stats = store.stats + (k to store.stat(k) + n); checkTrophies() }
    override fun feat(k: String) { if (store.feats.containsKey(k)) return; store.feats = store.feats + (k to 1); checkTrophies() }
    override fun medal(egg: Boolean) { if (egg && store.eggRelay == 0) { store.eggRelay = 1; store.medals++; save() } }
    fun checkTrophies() {
        val got = TROPHIES.filter { it.key !in store.trophies && it.value(store) >= it.steps }; if (got.isEmpty()) return
        store.trophies = store.trophies + got.associate { it.key to System.currentTimeMillis() }; save()
        for (t in got) { if (t.steps > 1) platform.steps(t.key, t.steps) else platform.unlock(t.key); if (!platform.playSignedIn) screens.trophy(t) }
    }
    /** Sends everything earned so far, so trophies won offline or before signing in still count. */
    fun syncPlay() {
        for (t in TROPHIES) { val n = if (t.key in store.trophies) t.steps else min(t.steps, t.value(store)); if (t.steps > 1) { if (n > 0) platform.steps(t.key, n) } else if (n > 0) platform.unlock(t.key) }
        for ((k, v) in listOf("best" to store.best, "hordeBest" to store.hordeBest, "godBest" to store.godBest, "angelBest" to store.angelBest)) if (v > 0) platform.score(k, v)
    }

    /* ---- sound ---- */
    private var tune: Music? = null; private var tuneName = ""; private var engine = -1L; private val lastPlayed = HashMap<String, Float>()
    fun play(name: String) {
        if (!store.sound || !ready) return; if (clockT - (lastPlayed[name] ?: -1f) < .035f) return; lastPlayed[name] = clockT
        art.sound(name).play(when (name) { "shot" -> .34f; "shotfoe" -> .16f; "shotbig" -> .4f; "brick" -> .3f; "steel" -> .22f; "boom" -> .6f; "big" -> .85f; "fall" -> .25f; "alarm" -> .35f; "click" -> .45f; "count" -> .4f; else -> .6f }, if (name in PITCHED) rnd(.92f, 1.08f) else 1f, 0f)
    }
    private fun music(dt: Float) {
        val big = mode == Mode.PLAY && (world.fortress != null || world.xt > 0 || world.tanks.any { it.kind == "boss" })
        val want = if (!store.music) "" else if (mode == Mode.TITLE || mode == Mode.INTRO && (intro?.t ?: 0) > 150 || big) "banner" else if (mode == Mode.PLAY || mode == Mode.PAUSE) "yard" else ""
        val level = if (mode == Mode.PAUSE) .06f else if (want == "yard") .15f else if (big) .6f else .38f
        val now = tune
        if (want != tuneName) { if (now != null && now.volume > .02f) { now.volume = max(0f, now.volume - dt * .9f); return }; now?.stop(); tuneName = want; tune = if (want.isEmpty()) null else art.music(want).apply { isLooping = true; volume = 0.03f; play() } }
        else if (now != null) { val v = now.volume; now.volume = if (v < level) min(level, v + dt * .4f) else max(level, v - dt * .6f); if (!now.isPlaying) now.play() }
        val h = world.hero; val on = mode == Mode.PLAY && store.sound && h != null && screens.count <= 0
        if (on && engine < 0) engine = art.sound("engine").loop(.05f)
        if (on && engine >= 0) { val go = h!!.moving; art.sound("engine").setVolume(engine, if (go) .11f else .05f); art.sound("engine").setPitch(engine, if (go) (if (world.fast) 1.6f else 1.35f) else .85f) } else if (!on) stopLoops()
    }
    private fun stopLoops() { if (engine >= 0) { art.sound("engine").stop(engine); engine = -1 } }

    /* ---- controls ---- */
    private var thumb = -1; private var trigger = -1; private var padX = 0f; private var padY = 0f; private var knobX = 0f; private var knobY = 0f; var padOn = false; private set
    private val typed = ArrayList<Int>(); private var typedAt = 0
    private fun swapSides() = store.swap
    private val tile get() = fw / world.w * T
    private val closed get() = strip == 0f && world.cornerC > 0
    private val padR get() = if (strip > 0) min(86f, strip * .43f) else if (closed) min(78f, (min(world.cornerC, world.cornerR) + 1) * tile / 2 - 3) else 78f
    private fun home(): FloatArray { val m = 24f + side; val cx = min(90f, (world.cornerC + 1) * tile / 2); val y = if (strip > 0) strip / 2 else if (closed) fy + min(90f, (world.cornerR + 1) * tile / 2) else m + padR; val near = if (closed) fx + cx else m + padR; val far = if (closed) fx + fw - cx else sw - m - 60; return if (swapSides()) floatArrayOf(sw - near, y, m + 60, y) else floatArrayOf(near, y, far, y) }
    private val touch = object : InputAdapter() {
        override fun touchDown(x: Int, y: Int, p: Int, b: Int): Boolean {
            if (mode == Mode.INTRO) { skipIntro(); return true }
            if (mode != Mode.PLAY) return false
            if (padOn) { padOn = false; place() }
            val u = x / dp; val v = sh - y / dp; val left = (u < sw / 2) != swapSides()
            if (left) { if (thumb < 0) { thumb = p; val h = home(); padX = h[0]; padY = h[1]; if (hypot(u - padX, v - padY) > padR * 1.15f) { padX = u; padY = v.coerceAtLeast(padR * .6f) }; steer(u, v) } } else if (trigger < 0) { trigger = p; world.fire = true; typedKey(9) }
            return true
        }
        override fun touchDragged(x: Int, y: Int, p: Int): Boolean { if (p == thumb && mode == Mode.PLAY) steer(x / dp, sh - y / dp); return p == thumb }
        override fun touchUp(x: Int, y: Int, p: Int, b: Int): Boolean { if (p == thumb) { thumb = -1; world.dir = -1; knobX = 0f; knobY = 0f }; if (p == trigger) { trigger = -1; world.fire = false }; return false }
        override fun touchCancelled(x: Int, y: Int, p: Int, b: Int) = touchUp(x, y, p, b)
    }
    /** Where the pad is drawn: under the thumb, but never on the battlefield. */
    private fun shownPad(): FloatArray {
        val h = home(); if (thumb < 0) return h
        return if (strip > 0) floatArrayOf(padX.coerceIn(padR, sw - padR), h[1]) else if (closed) h else floatArrayOf(padX, padY)
    }
    private fun steer(u: Float, v: Float) {
        var dx = u - padX; var dy = v - padY; val r = hypot(dx, dy); val m = padR * .55f
        if (r > padR * 1.5f) { padX += dx * (1 - padR * 1.5f / r); padY += dy * (1 - padR * 1.5f / r); dx = u - padX; dy = v - padY }
        if (r > m) { knobX = dx / r * m; knobY = dy / r * m } else { knobX = dx; knobY = dy }
        if (r < 12) return
        // keep going the same way near the diagonals, so the tank doesn't twitch
        val now = world.dir; val bias = if (now == 1 || now == 3) 1.25f else if (now >= 0) .8f else 1f; val d = if (abs(dx) * bias > abs(dy)) (if (dx > 0) 1 else 3) else (if (dy > 0) 0 else 2); go(d)
    }
    private fun go(d: Int) { if (d == world.dir) return; world.dir = d; if (d >= 0) { typedKey(d); if (store.haptics && !padOn) platform.rumble(8) } }
    /** The cheat code: Up, Up, Down, Down, Left, Right, Fire. */
    private fun typedKey(k: Int) {
        if (world.t - typedAt > 300) typed.clear(); typedAt = world.t; typed += k; while (typed.size > 7) typed.removeAt(0)
        if (typed.takeLast(4) == listOf(0, 0, 2, 2)) world.say("Now Left, Right, Fire"); if (typed == listOf(0, 0, 2, 2, 3, 1, 9)) { typed.clear(); world.fullPower() }
    }
    private val held = ArrayList<Int>()
    private val back = object : InputAdapter() { override fun keyDown(k: Int): Boolean { if (k == Input.Keys.BACK || k == Input.Keys.ESCAPE) { goBack(); return true }; return false } }
    /** Back or Start was pressed while the steel doors were moving: pause as soon as they are open. */
    private var pauseSoon = false
    fun goBack() { if (!ready) return; if (mode == Mode.INTRO) skipIntro() else if (screens.busy) pauseSoon = mode == Mode.PLAY else if (mode == Mode.PLAY) pauseGame() else if (screens.back()) play("click") else if (mode == Mode.TITLE) platform.leave() else toTitle() }
    private val keys = object : InputAdapter() {
        private fun way(k: Int) = when (k) { Input.Keys.UP, Input.Keys.W -> 0; Input.Keys.RIGHT, Input.Keys.D -> 1; Input.Keys.DOWN, Input.Keys.S -> 2; Input.Keys.LEFT, Input.Keys.A -> 3; else -> -1 }
        override fun keyDown(k: Int): Boolean {
            if (mode == Mode.INTRO) { skipIntro(); return true }; val d = way(k)
            if (mode != Mode.PLAY) { if (d >= 0) screens.move(d) else if (k == Input.Keys.ENTER || k == Input.Keys.SPACE) screens.press(); return true }
            if (d >= 0) { held.remove(d); held += d; go(d) } else if (k == Input.Keys.SPACE) { world.fire = true; typedKey(9) } else if (k == Input.Keys.P || k == Input.Keys.ENTER) pauseGame() else return false
            return true
        }
        override fun keyUp(k: Int): Boolean { val d = way(k); if (d >= 0) { held.remove(d); if (mode == Mode.PLAY) world.dir = held.lastOrNull() ?: -1 } else if (k == Input.Keys.SPACE) world.fire = false; return false }
    }
    private var padDir = -1; private var padFire = false; private var padStart = false
    /** The state of a game controller, sent by the platform. [d] is a direction or -1. */
    fun controller(connected: Boolean, d: Int, fire: Boolean, start: Boolean) {
        if (!ready) return
        if (!connected) { if (padOn) { padOn = false; place(); if (mode == Mode.PLAY) world.say("Controller disconnected") }; padDir = -1; padFire = false; padStart = false; world.dir = -1; world.fire = false; return }
        if (!padOn && (d >= 0 || fire || start)) { padOn = true; thumb = -1; trigger = -1; place(); if (mode == Mode.PLAY) world.say("Controller connected") }
        val newFire = fire && !padFire; val newStart = start && !padStart
        if (mode == Mode.INTRO) { if (newFire || newStart) skipIntro() }
        else if (mode == Mode.PLAY) { if (d != padDir) go(d); if (fire != padFire) { world.fire = fire; if (fire) typedKey(9) }; if (newStart) { if (screens.busy) pauseSoon = true else pauseGame() } }
        else { if (d != padDir && d >= 0) screens.move(d); if (newFire) screens.press() else if (newStart) screens.main() }
        padDir = d; padFire = fire; padStart = start
    }
    private fun skipIntro() = toTitle()

    /* ---- every frame ---- */
    override fun render() {
        val dt = min(.1f, Gdx.graphics.deltaTime); clockT += dt
        Gdx.gl.glClearColor(NIGHT.r, NIGHT.g, NIGHT.b, 1f); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        if (!ready) { val done = art.load(); loading(art.progress); if (done && clockT > .5f) loaded(); return }
        if (pauseSoon && !screens.busy) { pauseSoon = false; pauseGame() }
        acc += dt; var n = 0
        while (acc >= 1 / 60f) { acc -= 1 / 60f; if (n++ > 5) { acc = 0f; break }; tick() }
        val s = Gdx.graphics.backBufferScale; val x = (fx * dp * s).roundToInt(); val y = (fy * dp * s).roundToInt()
        val pic = view; if (mode != Mode.TITLE && mode != Mode.INTRO) console(); pic.draw(x, y, max(16, (fw * dp * s).roundToInt()), max(16, (fh * dp * s).roundToInt()), dt)
        if (mode != Mode.TITLE && mode != Mode.INTRO) { screens.hud(); if (!padOn) controls() }
        music(dt); stage.viewport.apply(); stage.act(dt); stage.draw(); screens.over(dt)
    }
    private fun tick() {
        when (mode) {
            Mode.INTRO -> { val i = intro ?: return; i.step(); if (i.done) skipIntro() }
            Mode.TITLE -> intro?.step()
            Mode.PLAY -> if (screens.count <= 0 && !screens.closed) { world.step(); view.step(); if (world.t % 900 == 1) keepBattle() }
            Mode.CLEAR, Mode.OVER -> view.step()
            else -> Unit
        }
    }
    private fun loading(p: Float) {
        shapes.projectionMatrix.setToOrtho2D(0f, 0f, sw, sh); shapes.begin(ShapeRenderer.ShapeType.Filled); val w = min(220f, sw * .6f); val x = (sw - w) / 2; val y = sh * .3f
        // a tank track that fills up link by link
        for (i in 0 until 14) { val on = p * 14 > i; shapes.color = if (on) BRICK_RED else Color(.2f, .185f, .17f, 1f); shapes.rect(x + i * w / 14 + 1.5f, y + if (on) sin(clockT * 8 - i * .5f) * 1.2f else 0f, w / 14 - 3, 13f) }
        shapes.end()
    }
    /** The steel console round the battlefield. */
    private fun console() {
        batch.projectionMatrix.setToOrtho2D(0f, 0f, sw, sh); batch.begin(); batch.setColor(.82f, .8f, .78f, 1f); val t = art.tex("plate_dark"); batch.draw(t, 0f, 0f, sw, sh, 0f, 0f, sw / 128, sh / 128)
        val w = art["white"]; batch.setColor(0f, 0f, 0f, .75f); batch.draw(w, fx - 4, fy - 4, fw + 8, fh + 8); batch.color = Color.WHITE; batch.end()
    }
    private val fade = floatArrayOf(1f, 1f)
    /** Fades the pad (0) or the fire button (1) while your tank is close to it, when the buttons lie over the field. */
    private fun faded(i: Int, x: Float, y: Float, r: Float): Float {
        val t = world.hero; val near = strip == 0f && mode == Mode.PLAY && t != null && hypot(fx + t.x * fw / world.w - x, fy + fh - t.y * fh / world.h - y) < r + tile * 1.1f
        fade[i] += ((if (near) .45f else 1f) - fade[i]) * min(1f, Gdx.graphics.deltaTime * 9); return fade[i]
    }
    private fun controls() {
        val h = home(); val live = mode == Mode.PLAY; val full = if (strip > 0) 1f else .72f; val r = padR; val (x, y) = shownPad(); var a = full * faded(0, x, y, r); val fire = min(1f, (if (closed) padR * 2 - 4 else 130f) / 130f)
        batch.projectionMatrix.setToOrtho2D(0f, 0f, sw, sh); batch.begin(); batch.setColor(1f, 1f, 1f, a); batch.pic(art["pad_base"], x, y, r * 2)
        for (d in 0..3) { val on = live && world.dir == d; val c = if (on) INK else DIM; batch.setColor(c.r, c.g, c.b, (if (on) 1f else .5f) * a); batch.pic(art["sym_arrow"], x + DX[d] * r * .74f, y - DY[d] * r * .74f, r * .27f, -90f * d) }
        batch.setColor(1f, 1f, 1f, a); batch.pic(art["pad_knob"], x + knobX, y + knobY, r * .92f)
        a = full * faded(1, h[2], h[3], 65f * fire); val on = world.fire; val z = (if (on) 112f else 120f) * fire; batch.setColor(.08f, .07f, .06f, .8f * a); batch.pic(art["disc"], h[2], h[3] - 3, 130f * fire); val v = if (on) .78f else 1f; batch.setColor(v, v, v, a); batch.pic(art["fire_btn"], h[2], h[3] + if (on) -2 else 2, z)
        val f = art.font("stencil", 25); f.setColor(1f, .95f, .88f, a); f.draw(batch, "FIRE", h[2] - 60, h[3] + 11, 120f, Align.center, false); batch.color = Color.WHITE; batch.end()
    }

    override fun resize(width: Int, height: Int) { stage.viewport.update(width, height, true); if (ready) { place(); view.repaint(); screens.resized() } }
    override fun pause() { if (ready) { pauseGame(); save(); stopLoops() } }
    override fun resume() { if (ready) view.repaint() }
    override fun dispose() { if (ready) { stopLoops(); view.dispose() }; stage.dispose(); batch.dispose(); shapes.dispose(); art.dispose() }
    companion object { const val HUD = 52f; /** Height the main menu takes at the bottom. */ private const val MENU = 320f; private val PITCHED = setOf("shot", "shotfoe", "brick", "steel", "boom") }
}
