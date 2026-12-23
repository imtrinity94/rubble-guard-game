package com.imtrinity94.rubbleguard

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.actions.Actions
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Stack
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Scaling
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Every menu, page, banner and transition. */
class Screens(private val g: RubbleGuard) {
    private val ui = g.ui; private val art = g.art; private val batch = SpriteBatch(); private val glyphs = GlyphLayout()
    private val s get() = g.store
    private var redo: () -> Unit = {}
    private val pages = ArrayList<Table>() // the pages open on top of the menu, last one in front
    private var pickedMap = 0; private var picked = Battle.MAPS
    private val sw get() = g.sw
    private val sh get() = g.sh
    private val wide get() = !g.tallScreen

    /* ---- pages ---- */
    private fun base(build: Table.() -> Unit) { closePages(); g.stage.clear(); chosen = null; g.stage.addActor(Table().apply { setFillParent(true); touchable = Touchable.childrenOnly; pad(g.top + 14, g.side + 20, 20f, g.side + 20); build() }) }
    private fun closePages() { pages.forEach { it.remove() }; pages.clear() }
    /** A page over the menu, with a heading, a back button and a scrolling body. */
    private fun page(heading: String, extra: Actor? = null, foot: Actor? = null, build: Table.() -> Unit) {
        val t = Table().apply { setFillParent(true); touchable = Touchable.enabled; background = art.pic("white").tint(Color(.078f, .067f, .06f, .955f)); top(); pad(g.top + 10, g.side, 0f, g.side) }
        val head = Table().apply { add(ui.iconButton("sym_back") { back() }).size(50f); add(ui.title(heading, 29).apply { setEllipsis(true) }).padLeft(12f).expandX().fillX().minWidth(0f); extra?.let { add(it).right() } }
        val body = Table().apply { top().pad(6f, 2f, 26f, 2f); defaults().growX(); build() }; val w = min(sw - 2 * g.side - 32, 640f)
        t.add(head).width(w).row(); t.add(ui.scroll(body)).width(w).grow().padTop(8f).row(); foot?.let { t.add(it).width(w).padBottom(18f).padTop(8f) }
        chosen = null; pages += t; g.stage.addActor(t); t.color.a = 0f; t.addAction(Actions.alpha(1f, .16f)); body.addAction(Actions.sequence(Actions.moveBy(0f, -26f), Actions.moveBy(0f, 26f, .28f, Interpolation.pow3Out)))
    }
    private fun swapPage(open: () -> Unit) { val old = pages.removeLastOrNull(); val y = (old?.children?.find { it is ScrollPane } as? ScrollPane)?.scrollY ?: 0f; old?.remove(); open(); pages.lastOrNull()?.let { p -> p.clearActions(); p.color.a = 1f; (p.children.find { it is ScrollPane } as? ScrollPane)?.apply { validate(); scrollY = y; updateVisualScroll() } } }
    /** Closes the page in front. False when there was none. */
    fun back(): Boolean { val p = pages.removeLastOrNull() ?: return false; chosen = null; p.touchable = Touchable.disabled; p.addAction(Actions.sequence(Actions.alpha(0f, .12f), Actions.removeActor())); if (pages.isEmpty()) redo(); return true }
    private fun card(heading: String, text: String, button: String, no: String? = null, then: () -> Unit = {}) {
        val shade = Table().apply { setFillParent(true); touchable = Touchable.enabled; background = art.pic("white").tint(Color(0f, 0f, 0f, .7f)) }; pages += shade; chosen = null
        val c = ui.panel().apply { add(ui.title(heading, 28).apply { wrap = true }).growX().row(); add(ui.text(text, 17, SOFT, wrap = true)).growX().padTop(10f).padBottom(16f).row(); add(ui.button(button, "main") { pages.remove(shade); shade.remove(); then() }).growX().height(56f).row(); no?.let { add(ui.button(it) { back() }).growX().height(50f).padTop(8f) } }
        shade.add(c).width(min(sw - 40, 430f)); g.stage.addActor(shade); ui.enter(c)
    }

    /** A panel with what happened and what to do next: one above the other, or side by side when the screen is low. */
    private fun Table.split(width: Float, info: Table.() -> Unit, choices: Table.() -> Unit) {
        val low = wide && sh < 620; val p = ui.panel(); val a = Table().apply(info); val b = Table().apply(choices)
        if (low) { p.add(a).growX().uniformX(); p.add(b).growX().uniformX().padLeft(24f) } else { p.add(a).growX().row(); p.add(b).growX().padTop(8f) }
        val full = if (low) min(sw - 2 * g.side - 36, width * 1.9f) else min(sw - 36, width); add(p).width(full); ui.enter(p)
        // a very small window: shrink the panel until it fits
        p.width = full; p.validate(); val k = (sh - 16) / p.prefHeight; if (k < 1) { p.isTransform = true; p.pack(); p.setOrigin(p.width / 2, p.height / 2); p.setScale(k) }
    }

    /* ---- the title ---- */
    private fun tankPic(name: String) = when { name.startsWith("hero") -> "t_hero_${PAINTS[s.paint].sprite}${name.drop(4).ifEmpty { "1" }}_1"; name.startsWith("drop_") || name.startsWith("shed") || name in setOf("goat", "relay", "fortress") -> name; name == "miner" || name == "bomb" -> "t_${name}_1"; name == "arty" -> "arty_gun"; else -> "t_${name}_1" }
    /** A tank with its tracks, facing right. */
    private fun tankImage(name: String): Actor { val p = tankPic(name); val bare = !p.startsWith("t_") || name == "miner" || name == "bomb"; return Stack().apply { touchable = Touchable.disabled; if (!bare) add(ui.image("track${when (name) { "scout", "ghost", "hero", "hero0", "hero1" -> "a"; "heavy" -> "c"; else -> "b" }}0_1")); add(ui.image(p)) } }
    private fun medals() = Table().apply { add(ui.image("sym_medal")).size(26f); add(ui.text("${s.medals}", 19, GOLD, "bold")).padLeft(4f) }

    fun title() {
        redo = ::title
        base {
            val logo = Table().apply { val big = if (wide) 66 else min(84, (sw / 5.1f).toInt()); add(ui.title("RUBBLE", big)).left().row(); add(ui.title("GUARD", big, BRICK_RED)).left().padTop(-big * .3f).row(); add(ui.text("Hold the yard. Protect the relay.", 17, SOFT, shadow = true)).left().padTop(2f) }
            val b = g.battle
            val menu = Table().apply {
                defaults().growX().padTop(9f)
                if (b != null) add(ui.button("CONTINUE", "main", 25, "sym_play") { g.carryOn() }.apply { row(); add(ui.text(where(b), 14, Color.valueOf("ffe0cf"))).colspan(2) }).height(80f).row()
                add(ui.button(if (b != null) "NEW BATTLE" else "PLAY", if (b != null) "btn" else "main", if (b != null) 21 else 28, "sym_tank") { if (!s.storySeen) story { battles() } else battles() }).height(if (b != null) 56f else 74f).row()
                add(Table().apply { defaults().growX().uniformX().height(52f); add(ui.button("Garage", icon = "sym_medal") { garage() }).padRight(9f); add(ui.button("Record", icon = "sym_star") { record() }) }).row()
                add(Table().apply { defaults().growX().uniformX().height(52f); add(ui.button("Guide", icon = "sym_info") { guide() }).padRight(9f); add(ui.button("Settings") { settings() }) })
            }
            if (wide) { add(logo).expand().bottom().left().padBottom(10f); add(menu).width(min(360f, sw * .42f)).expandY().bottom() }
            else { add(logo).expand().top().let { if (sw > 520) it.center().top() else it.left() }.padTop(sh * .05f).row(); add(menu).width(min(sw - 2 * g.side - 40, 460f)).bottom() }
            ui.enter(logo, from = 24f); ui.enter(*menu.children.toArray(Actor::class.java), wait = .08f)
        }
    }
    private fun where(b: World): String { val n = if (b.endIn > 0 && b.won) b.stage + 1 else b.stage; return when { b.daily != 0 -> "Daily challenge"; b.horde -> "${b.modeName}, wave $n"; b.angelMode -> "Angel mode, map $n"; else -> "Map $n: ${STORY[(n - 1) % STORY.size].first}" } + "  ·  ${"%,d".format(b.score)}" }

    private fun story(then: (() -> Unit)?) {
        s.storySeen = true; g.save(); val go = ui.button(if (then != null) "Roll out" else "Back", "main", 22) { closePages(); redo(); then?.invoke() }
        var taps = 0
        page("The Last Relay", foot = Table().apply { add(go).growX().height(60f) }) {
            add(ui.text("7TH RUBBLE GUARD", 15, BRICK_RED, "bold").apply { touchable = Touchable.enabled; addListener(object : ClickListener() { override fun clicked(e: InputEvent?, x: Float, y: Float) { if (++taps == 7) { taps = 0; s.newsreel = !s.newsreel; g.save(); g.look(); toast(if (s.newsreel) "Newsreel mode on" else "Newsreel mode off") } } }) }).row()
            for (p in listOf("The Iron Pact, an alliance of three foreign armies, has crossed the border. Its tanks are rolling through the industrial yards of the valley.", "Only one radio relay is still calling for help. The soldiers they captured are held in sheds along the way.", "You are the last tank crew of the 7th Rubble Guard. Hold the relay until reinforcements arrive, and bring every prisoner home.")) add(ui.text(p, 19, SOFT, wrap = true)).padTop(14f).row()
            add(Table().apply { add(ui.image("relay")).size(120f).padRight(22f); add(tankImage("hero2")).size(130f) }).padTop(24f)
        }
    }

    /* ---- choosing a battle ---- */
    private fun battles() = page("Choose a battle") {
        for (b in Battle.entries) {
            val shut = b != Battle.MAPS && s.veteran == 0
            add(Plate(ui, "btn") { picked = b; if (b == Battle.MAPS || b == Battle.ANGEL) { pickedMap = min(s.open, MAPS.size); maps() } else if (b == Battle.DAILY) launch() else maps() }.apply {
                pad(8f, 10f, 12f, 14f); add(tankImage(b.picture)).size(74f); val t = Table().apply { add(ui.text(b.title, 21, face = "stencil")).growX().row(); add(ui.text(if (shut) "Finish your first battle to open this." else b.text, 15, SOFT, wrap = true)).growX(); best(b)?.let { row(); add(ui.text(it, 14, GOLD, "bold")).growX() } }
                add(t).growX().padLeft(10f); add(ui.image(if (shut) "sym_lock" else "sym_play", DIM)).size(20f).padLeft(8f); off = shut
            }).padBottom(9f).row()
        }
    }
    private fun best(b: Battle): String? { val n = when (b) { Battle.MAPS -> s.best; Battle.HORDE -> s.hordeBest; Battle.GOD -> s.godBest; Battle.EXTREME -> s.extremeBest; Battle.ANGEL -> s.angelBest; else -> s.daily?.takeIf { it.date == today() }?.best ?: 0 }; return if (n > 0) (if (b == Battle.DAILY) "Today's best " else "Best ") + "%,d".format(n) else null }
    private fun launch() { val b = g.battle; val go = { closePages(); g.launch(picked, pickedMap.coerceAtLeast(1)) }; if (b != null) card("Leave the saved battle?", "${where(b)}. Starting a new battle ends that one.", "Start new battle", "Keep it", go) else go() }
    private fun maps(): Unit = page(picked.title, foot = Table().apply { add(ui.button(if (picked == Battle.MAPS || picked == Battle.ANGEL) "Start map $pickedMap" else "Start", "main", 24) { launch() }).growX().height(64f) }) {
        if (picked == Battle.MAPS || picked == Battle.ANGEL) {
            val per = if (sw > 560) 8 else 4
            add(Table().apply { defaults().growX().uniformX().height(70f).pad(3f); for (n in 1..MAPS.size) { val open = n <= s.open; val on = n == pickedMap
                add(Plate(ui, if (on) "on" else "btn") { pickedMap = n; swapPage(::maps) }.apply { pad(4f, 2f, 9f, 2f); if (open) add(ui.text("$n", 23, if (on) NIGHT else INK, "stencil")).row() else add(ui.image("sym_lock")).size(20f).padBottom(4f).row(); add(starRow(s.starsOf(n), 14f, on)); off = !open }); if (n % per == 0) row() } }).row()
            val (a, b) = STORY[(pickedMap.coerceAtLeast(1) - 1) % STORY.size]
            add(ui.panel("slot").apply { add(ui.text(a, 22, face = "stencil")).growX().row(); add(ui.text(b, 16, SOFT, wrap = true)).growX().row(); add(ui.text(conditions(pickedMap), 15, GOLD, wrap = true)).growX().padTop(4f) }).padTop(10f).row()
        } else add(ui.panel("slot").apply { add(tankImage(picked.picture)).size(110f); add(ui.text(picked.text, 17, SOFT, wrap = true)).growX().padLeft(12f) }).row()
        add(ui.text("Difficulty", 17, DIM, "bold")).padTop(16f).row()
        add(Table().apply { defaults().growX().uniformX().height(54f).pad(3f); for ((k, d) in DIFFICULTY) add(ui.button(d.name, if (s.diff == k) "on" else "btn") { s.diff = k; g.save(); swapPage(::maps) }) }).padTop(4f).row()
        val d = DIFFICULTY.getValue(s.diff); add(ui.text("${d.lives + (s.ups["spare"] ?: 0)} tanks, a supply drop from every ${d.drop}${if (d.drop == 3) "rd" else "th"} enemy, ${(d.points * 100).toInt()}% points.", 15, SOFT, wrap = true)).padTop(6f)
    }
    private fun conditions(n: Int) = listOfNotNull(when (n % 4) { 0 -> "Night"; 2 -> "Rain"; 3 -> "Sandstorms"; else -> "Clear skies" }, when (n) { 9 -> "Angel crew helps at the start"; 11 -> "Five prisoner sheds"; 12 -> "The dam will burst"; 13 -> "Mines on the road"; 14 -> "The lights will fail"; 15 -> "Artillery"; 16 -> "The Iron Colossus"; else -> null }).joinToString("  ·  ")
    private fun starRow(bits: Int, size: Float, onLight: Boolean = false) = Table().apply { for (i in 0..2) add(ui.image("sym_star", if (i < Integer.bitCount(bits)) (if (onLight) Color.valueOf("b9770c") else GOLD) else Color(.5f, .46f, .42f, .4f))).size(size).pad(1f) }

    /* ---- garage ---- */
    private fun garage(): Unit = page("Garage", medals()) {
        add(ui.text("Earn a medal for every new mission star, and two for clearing the daily challenge.", 16, SOFT, wrap = true)).row()
        add(ui.panel("slot").apply { add(tankImage("hero0")).size(82f); add(tankImage("hero2")).size(92f); add(tankImage("hero3")).size(100f) }).padTop(12f).row()
        add(ui.text("Paint", 21, face = "stencil")).padTop(18f).row()
        add(Table().apply { defaults().growX().uniformX().pad(3f); val per = if (sw > 560) 6 else 3; var n = 0
            PAINTS.forEachIndexed { i, p -> if (p.secret && s.eggGold == 0 && s.paint != i) return@forEachIndexed; val have = i in s.paints || p.secret; val on = s.paint == i
                add(Plate(ui, if (on) "on" else "btn") { if (!have) { s.medals -= p.price; s.paints = s.paints + i; g.play("get") }; s.paint = i; g.save(); g.look(); swapPage(::garage) }.apply { pad(6f, 4f, 11f, 4f); add(Stack().apply { add(ui.image("trackb0_0")); add(ui.image("t_hero_${p.sprite}1_0")) }).size(78f).row(); add(ui.text(p.name, 16, if (on) NIGHT else INK, "bold")).row(); add(ui.text(if (on) "In use" else if (have) "Owned" else "${p.price} medals", 14, if (on) NIGHT else DIM)); off = !have && s.medals < p.price })
                if (++n % per == 0) row() } }).row()
        add(ui.text("Upgrades", 21, face = "stencil")).padTop(18f).row()
        for (u in UPGRADES) { val lv = s.ups[u.key] ?: 0; val price = u.prices.getOrNull(lv)
            add(ui.panel("slot").apply { pad(10f, 14f, 12f, 12f); add(Table().apply { add(Table().apply { add(ui.text(u.name, 18, face = "bold")); for (i in u.prices.indices) add(ui.image("disc", if (i < lv) GOLD else Color(.4f, .37f, .34f, 1f))).size(9f).padLeft(5f); add().growX() }).growX().row(); add(ui.text(u.text, 15, SOFT, wrap = true)).growX() }).growX(); add(ui.button(if (price == null) "Maxed" else "$price medals", if (price != null && s.medals >= price) "main" else "btn", 16) { s.medals -= price!!; s.ups = s.ups + (u.key to lv + 1); g.play("get"); g.save(); swapPage(::garage) }.apply { off = price == null || s.medals < price }).width(124f).height(50f).padLeft(10f) }).padTop(7f).row() }
    }

    /* ---- service record ---- */
    private fun trophyPic(t: Trophy, got: Boolean) = Stack().apply { add(ui.image("disc", if (got) GOLD else Color(.27f, .25f, .23f, 1f))); add(Table().apply { add(ui.image("disc", if (got) TROPHY_BACKS[TROPHIES.indexOf(t) % 5] else Color(.16f, .15f, .14f, 1f))).grow().pad(4f) }); add(Table().apply { val hide = t.hidden && !got; add(if (hide) ui.image("sym_lock", DIM) else tankImage(t.picture).also { if (!got) it.color.set(.55f, .55f, .55f, .8f) }).grow().pad(if (t.picture.startsWith("drop_") || hide) 13f else 7f) }) }
    private fun record(): Unit = page("Service record") {
        val time = s.stat("time"); val nums = listOf("Tanks destroyed" to "%,d".format(s.stat("kills")), "Prisoners home" to "%,d".format(s.stat("rescued")), "Mission stars" to "${s.starTotal()} of ${MAPS.size * 3}", "Games played" to "%,d".format(s.stat("games")), "Time in battle" to if (time >= 3600) "${time / 3600} h ${time / 60 % 60} min" else "${time / 60} min", "Best score" to "%,d".format(s.best))
        add(Table().apply { defaults().growX().uniformX().pad(3f); val per = if (sw > 560) 3 else 2; nums.forEachIndexed { i, (a, b) -> add(ui.panel("slot").apply { pad(9f, 13f, 11f, 10f); add(ui.text(b, 23, face = "bold")).growX().row(); add(ui.text(a, 14, DIM)).growX() }); if ((i + 1) % per == 0) row() } }).row()
        if (g.platform.playReady) add(Table().apply { defaults().growX().height(52f).pad(3f); if (g.platform.playSignedIn) { add(ui.button("Achievements", icon = "sym_star") { g.platform.showTrophies() }); add(ui.button("Leaderboards") { g.platform.showBoards() }) } else add(ui.button("Connect Google Play Games") { g.platform.playSignIn() }) }).padTop(8f).row()
        add(ui.text("Trophies  ${s.trophies.size} of ${TROPHIES.size}", 21, face = "stencil")).padTop(18f).row()
        val two = sw > 620; val list = Table().apply { defaults().growX().uniformX().pad(3f) }
        TROPHIES.forEachIndexed { i, t -> val got = t.key in s.trophies; val hide = t.hidden && !got; val n = min(t.steps, t.value(s))
            list.add(ui.panel("slot").apply { pad(8f, 10f, 10f, 10f); add(trophyPic(t, got)).size(60f); add(Table().apply { add(ui.text(if (hide) "Hidden trophy" else t.name, 17, if (got) GOLD else INK, "bold")).growX().row(); add(ui.text(if (hide) "Keep playing to find it." else t.how, 14, SOFT, wrap = true)).growX(); if (!got && t.steps > 1) { row(); add(ui.text("%,d of %,d".format(n, t.steps), 13, DIM)).growX() } }).growX().padLeft(12f) }); if (!two || i % 2 == 1) list.row() }
        add(list).row()
        add(ui.text("Recent games", 21, face = "stencil")).padTop(18f).row(); val day = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
        if (s.log.isEmpty()) add(ui.text("Your last 50 games will show here.", 16, SOFT)).row()
        for (e in s.log.take(50)) add(Table().apply { pad(8f, 4f, 8f, 4f); add(Table().apply { add(ui.text(e.m + if (e.m == "Daily challenge") "" else if (e.m == "Maps" || e.m == "Angel mode") ", map ${e.n}" else ", wave ${e.n}", 16, face = "bold")).growX().row(); add(ui.text(day.format(Date(e.t)) + "  ·  " + (DIFFICULTY[e.f]?.name ?: "") + if (e.c == 1) "  ·  cheats" else "", 14, DIM)).growX() }).growX(); add(ui.text("%,d".format(e.p), 18, if (e.w == 1) GOLD else INK, "bold")) }).row()
        add(ui.text("Move your progress", 21, face = "stencil")).padTop(18f).row(); add(ui.text("Copy a code here and paste it on another phone. A code copied from the Rubble Guard website works here too.", 15, SOFT, wrap = true)).row()
        add(Table().apply { defaults().growX().uniformX().height(52f).pad(3f); add(ui.button("Copy my code") { Gdx.app.clipboard.contents = s.toCode(); toast("Progress code copied") })
            add(ui.button("Paste a code") { val n = Gdx.app.clipboard.contents?.let { Store.fromCode(it) }; if (n == null) card("No code found", "Copy a Rubble Guard progress code first, then try again.", "OK") { } else card("Replace your progress?", "The code has ${n.medals} medals and ${n.starTotal()} stars. It replaces what's on this phone, which has ${s.medals} medals and ${s.starTotal()} stars.", "Replace", "Cancel") { g.store = n; g.save(); g.look(); g.checkTrophies(); swapPage(::record); toast("Progress loaded") } }) }).padTop(6f)
    }

    /* ---- settings ---- */
    private fun settings(): Unit = page("Settings") {
        fun row(a: String, b: String, on: Boolean, flip: () -> Unit) = add(ui.panel("slot").apply { pad(8f, 14f, 10f, 10f); add(Table().apply { add(ui.text(a, 18, face = "bold")).growX().row(); add(ui.text(b, 14, SOFT, wrap = true)).growX() }).growX(); add(ui.button(if (on) "On" else "Off", if (on) "on" else "btn") { flip(); g.save(); swapPage(::settings) }).width(82f).height(48f).padLeft(10f) }).padBottom(7f).row()
        row("Sound", "Guns, engines and explosions.", s.sound) { s.sound = !s.sound }; row("Music", "Quiet in battle, louder for the big moments.", s.music) { s.music = !s.music }
        row("Vibration", "When you fire, turn and get hit.", s.haptics) { s.haptics = !s.haptics }; row("Left-handed controls", "Puts the Fire button on the left.", s.swap) { s.swap = !s.swap }
        if (s.eggGold > 0 || s.newsreel) row("Newsreel mode", "Old film look.", s.newsreel) { s.newsreel = !s.newsreel; g.look() }
        add(ui.button("Read the story again") { story(null) }).height(52f).padTop(8f).row()
        var taps = 0; add(ui.text("Rubble Guard for Android, by imtrinity94", 14, DIM, align = Align.center).apply { touchable = Touchable.enabled; addListener(object : ClickListener() { override fun clicked(e: InputEvent?, x: Float, y: Float) { if (++taps == 5) { taps = 0; if (s.eggGold == 0) { s.eggGold = 1; g.save(); toast("Golden paint unlocked in the Garage") } else toast("You already found this one") } } }) }).padTop(18f).height(40f)
    }

    /* ---- guide ---- */
    private fun guide() = page("Guide") {
        fun head(t: String, p: String = "") { add(ui.text(t, 22, face = "stencil", wrap = true)).padTop(18f).row(); if (p.isNotEmpty()) add(ui.text(p, 16, SOFT, wrap = true)).padTop(2f).row() }
        fun item(pic: String, name: String, text: String) = add(Table().apply { pad(7f, 0f, 7f, 0f); add(tankImage(pic)).size(76f); add(Table().apply { add(ui.text(name, 18, face = "bold")).growX().row(); add(ui.text(text, 15, SOFT, wrap = true)).growX() }).growX().padLeft(10f) }).row()
        head("How to play", "Destroy every enemy tank before they reach the radio relay at the bottom. Slide your left thumb to drive and hold the right button to fire. A controller works too, and hides the buttons while you use it.")
        head("Your tank", "Each Gun upgrade adds a level. Losing a tank sends you back to level 1. Two more upgrades after level 4 turn you into a monster tank.")
        item("hero0", "Level 1", "One shell at a time."); item("hero1", "Level 2", "Shells fly a third faster."); item("hero2", "Level 3", "Two shells in the air at once."); item("hero3", "Level 4", "Two shells side by side with double damage. Breaks steel."); item("monster", "Monster tank", "Three heavy shells at once, drives through brick and takes six hits.")
        head("Enemy tanks", "An enemy with a red light leaves a supply drop when destroyed."); item("line", "Standard", "Slow, one hit. 100 points."); item("scout", "Scout", "The fastest, one hit. 200 points."); item("gunner", "Gunner", "Fast shells, one hit. 300 points."); item("heavy", "Heavy", "Slow, but takes four hits. 400 points."); item("ghost", "Ghost", "Invisible until it fires or you get close. 350 points.")
        item("boss", "Enemy monster", "Three heavy shells, and it hunts your supply drops. 2,500 points."); item("miner", "Minelayer", "Fast and unarmed. Shoot its mines from a distance."); item("bomb", "Bomb truck", "Drives to your base and explodes. Stop it early."); item("arty", "Artillery", "Fires a missile over the walls. Leave the red circle within 2 seconds."); item("fortress", "Fortress", "Three turrets with 16 hits each. 10,000 points.")
        head("Supply drops", "Drive over one within 15 seconds to use it.")
        for ((k, n, t) in listOf(Triple("upgrade", "Gun upgrade", "Raises your gun one level."), Triple("strike", "Air strike", "Destroys every enemy on the field."), Triple("armour", "Armour", "Blocks all hits for 10 seconds."), Triple("fortify", "Reinforce", "Rebuilds the relay walls in steel for 17 seconds."), Triple("jam", "Jam", "Freezes all enemies for 8 seconds."), Triple("tank", "Extra tank", "One more spare tank."), Triple("speed", "Speed boost", "45% faster until your tank is destroyed."), Triple("angel", "Angel tank", "A friendly monster tank fights beside you for 30 seconds."), Triple("hover", "Hover tank", "Glide over water for 30 seconds."), Triple("extreme", "Extreme god mode", "Ultra-rare. Four guns, a platinum base, and monsters on their way."))) item("drop_$k", n, t)
        head("The battlefield", "Ice makes you slide. Mud slows you down. Explosions break bridges. At night only lights and gunfire show the enemy, and in a sandstorm you see little beyond your own tank.")
        head("Prisoners", "Drive into a shed to pick them up and bring them to the relay: 1,000 points a shed, and an extra tank for every two."); item("shed_full", "Prisoner shed", "Two on most maps.")
        head("Missions", "Every map has three: clear it, keep your base walls whole, and one more. Each new star earns a medal for the Garage.")
    }

    /* ---- in battle ---- */
    var hudShown = -1; private var score = 0f; private var noteSeen = -1; private var noteAge = 0f
    fun battle() {
        redo = ::battle; score = g.world.score.toFloat()
        base { pad(g.top + 2, g.side + 6, 0f, g.side + 6); top().right(); add(ui.iconButton("sym_pause", 46f) { g.pauseGame() }).size(48f) }
    }
    /** The strip along the top: map, tanks, enemies left, gun and score. */
    fun hud() {
        val w = g.world; val f = art.font("bold", 19); val small = art.font("medium", 13); val y = sh - g.top - RubbleGuard.HUD / 2; var x = g.side + 12
        batch.projectionMatrix.setToOrtho2D(0f, 0f, sw, sh); batch.begin(); val white = art["white"]; batch.setColor(0f, 0f, 0f, .45f); batch.draw(white, 0f, sh - g.top - RubbleGuard.HUD, sw, g.top + RubbleGuard.HUD); batch.setColor(BRICK_RED.r, BRICK_RED.g, BRICK_RED.b, 1f); batch.draw(white, 0f, sh - g.top - RubbleGuard.HUD, sw, 2f)
        fun put(icon: String, t: String, c: Color = INK) { batch.color = c; batch.pic(art[icon], x + 9, y, 19f); f.color = c; f.draw(batch, t, x + 23, y + 7); glyphs.setText(f, t); x += 23 + glyphs.width + 13 }
        small.color = DIM; small.draw(batch, if (w.horde) "WAVE" else "MAP", x, y + 17); f.color = INK; f.draw(batch, "${w.stage}", x, y + 3); x += 40
        put("sym_tank", "${w.lives}", if (w.lives <= 1 && w.t % 60 < 30) WARN else INK); put("sym_skull", "${w.left}")
        if (w.xt > 0 && !w.extreme) put("sym_clock", if (w.fortress != null) "Hold" else clock(w.xt), if (w.xt < 600) WARN else GOLD) else { batch.color = INK; batch.pic(art["sym_gun"], x + 9, y, 19f); for (i in 0..3) { val on = w.monster || i <= w.level; batch.setColor(if (on) GOLD.r else .35f, if (on) GOLD.g else .32f, if (on) GOLD.b else .29f, 1f); batch.draw(white, x + 24 + i * 7, y - 7, 5f, 14f) }; x += 58 }
        score += (w.score - score) * .18f; if (abs(w.score - score) < 1) score = w.score.toFloat(); f.color = if (w.score > score) GOLD else INK; f.draw(batch, "%,d".format(ceil(score).toInt()), 0f, y + 7, sw - g.side - 64, Align.right, false)
        if (w.jam > 0 || w.frozen > 0 || w.fort > 0) { val (n, m, c) = if (w.frozen > 0) Triple(w.frozen, 240, WARN) else if (w.jam > 0) Triple(w.jam, 480, Color.SKY) else Triple(w.fort, 1000, Color.LIGHT_GRAY); batch.color = c; batch.draw(white, 0f, sh - g.top - RubbleGuard.HUD, sw * n / m, 3f) }
        note(w); batch.color = Color.WHITE; batch.end()
    }
    /** Short messages: slam in, hold, fade. */
    private fun note(w: World) {
        if (w.noteT <= 0 || g.mode != Mode.PLAY || closed || count > 0) return
        if (w.noteId != noteSeen) { noteSeen = w.noteId; noteAge = 0f }; noteAge += Gdx.graphics.deltaTime
        val k = min(1f, noteAge / .16f); val a = min(k, w.noteT / 18f).coerceIn(0f, 1f); val two = w.sub.isNotEmpty(); val y = sh * (if (g.strip > 0) .66f else .70f); val f = art.font("stencil", if (two) 30 else 27, true); val grow = 1 + (1 - k) * .5f; val fit = min(1f, (sw - 30) / width(f, w.note))
        batch.setColor(.05f, .045f, .04f, .62f * a); val h = if (two) 78f else 46f; batch.draw(art["white"], 0f, y - h + 26, sw, h); batch.setColor(BRICK_RED.r, BRICK_RED.g, BRICK_RED.b, a); batch.draw(art["white"], sw / 2 - sw / 2 * k, y + 26, sw * k, 2f); batch.draw(art["white"], sw / 2 - sw / 2 * k, y - h + 24, sw * k, 2f)
        f.data.setScale(grow * fit / dp(f)); f.setColor(1f, .96f, .9f, a); f.draw(batch, w.note, 0f, y + 12 * grow, sw, Align.center, false); f.data.setScale(1 / dp(f))
        if (two) { val u = art.font("medium", 17, true); u.data.setScale(min(1f, (sw - 30) / width(u, w.sub)) / dp(u)); u.setColor(.9f, .85f, .78f, a); u.draw(batch, w.sub, 0f, y - 22, sw, Align.center, false); u.data.setScale(1 / dp(u)) }
    }
    private fun dp(@Suppress("UNUSED_PARAMETER") f: Any) = art.dp
    private fun width(f: com.badlogic.gdx.graphics.g2d.BitmapFont, t: String): Float { glyphs.setText(f, t); return max(1f, glyphs.width) }

    fun pause() {
        redo = ::pause; val w = g.world
        base {
            touchable = Touchable.enabled; background = art.pic("white").tint(Color(.05f, .045f, .04f, .72f))
            split(400f, {
                add(ui.title("PAUSED", 38)).left().row(); add(ui.text(if (w.daily != 0 || w.horde) w.modeName else "Map ${w.stage}: ${STORY[(w.stage - 1) % STORY.size].first}", 17, SOFT)).left().row()
                if (w.special > 0) for (m in w.missions(true)) add(Table().apply { add(ui.image(if (m.done) "sym_check" else "sym_star", if (m.done) GOLD else Color(.5f, .46f, .42f, .6f))).size(18f); add(ui.text(m.text, 16, if (m.done) INK else SOFT)).padLeft(8f).growX() }).growX().padTop(5f).row()
            }, {
                defaults().growX().padTop(9f); add(ui.button("RESUME", "main", 25, "sym_play") { g.unpause() }).height(66f).row()
                add(Table().apply { defaults().growX().uniformX().height(50f); add(ui.button("Guide") { guide() }).padRight(9f); add(ui.button("Settings") { settings() }) }).row()
                add(Table().apply { defaults().growX().uniformX().height(50f); add(ui.button("Full power", size = 16) { g.cheat(false) }).padRight(9f); add(ui.button("Extreme", size = 16) { g.cheat(true) }) }).row()
                add(ui.text("Those two are cheats: the score won't count.", 13, DIM, wrap = true, align = Align.center)).padTop(3f).row(); add(ui.button("Save and leave") { g.toTitle() }).height(50f)
            })
        }
    }

    /** After a battle: stars land one by one, the score counts up. */
    fun result(first: Boolean) {
        redo = { result(false) }; val w = g.world; val won = w.won; val end = w.special == 16 && won; val half = w.special == 8 && won
        base {
            touchable = Touchable.enabled; background = art.pic("white").tint(Color(.05f, .045f, .04f, .7f))
            split(420f, {
                add(ui.title(if (end) "VICTORY" else if (half) "THE VALLEY HOLDS" else if (won) (if (w.daily != 0) "DAILY CLEARED" else "MAP CLEARED") else if (w.relay) "OUT OF TANKS" else "RELAY LOST", 35, if (won) GOLD else WARN).apply { wrap = true }).growX().row()
                if (won && g.missions != null) {
                    val ms = g.missions!!; add(Table().apply { for ((i, m) in ms.withIndex()) { val st = Image(art.pic("sym_star"), Scaling.fit); st.setColor(if (m.done) GOLD else Color(.4f, .37f, .34f, .5f)); add(st).size(if (i == 1) 78f else 62f).pad(4f); if (m.done) { val to = st.color.cpy(); st.color.a = 0f; st.setOrigin(Align.center); st.addAction(Actions.sequence(Actions.delay(.45f + i * .32f), Actions.run { st.setOrigin(st.width / 2, st.height / 2); st.setScale(2.6f); g.play("clang") }, Actions.parallel(Actions.color(to, .1f), Actions.scaleTo(1f, 1f, .2f, Interpolation.pow3In)))) } } }).padTop(8f).row()
                    for (m in ms) add(Table().apply { add(ui.image(if (m.done) "sym_check" else "sym_star", if (m.done) GOLD else Color(.5f, .46f, .42f, .5f))).size(17f); add(ui.text(m.text, 16, if (m.done) INK else DIM)).padLeft(8f).growX() }).growX().padTop(4f).row()
                }
                if (end) add(ui.text("The Iron Colossus has fallen and the Iron Pact has surrendered. Prisoners brought home: ${w.homeTotal}. The 7th Rubble Guard will be remembered.", 16, SOFT, wrap = true)).growX().padTop(8f).row()
                if (half) add(ui.text("Reinforcements have reached the relay. Prisoners brought home: ${w.homeTotal}. Now we take the fight to them.", 16, SOFT, wrap = true)).growX().padTop(8f).row()
                val n = ui.text("0", 44, INK, "bold", align = Align.center); n.addAction(object : com.badlogic.gdx.scenes.scene2d.Action() { var t = 0f; override fun act(d: Float): Boolean { t += d; n.setText("%,d".format((w.score * Interpolation.pow2Out.apply(min(1f, t / .9f))).toInt())); return t > .9f } })
                add(ui.text("SCORE", 14, DIM, "bold", align = Align.center)).growX().padTop(12f).row(); add(n).growX().padTop(-6f).row()
                val best = if (w.daily != 0) s.daily?.best ?: 0 else if (w.extreme) s.extremeBest else if (w.god) s.godBest else if (w.horde) s.hordeBest else if (w.angelMode) s.angelBest else s.best
                add(ui.text(if (w.cheated) "Cheats were used, so it doesn't count." else if (w.score >= best && w.score > 0) "New best score" else "Best ${"%,d".format(best)}", 16, if (w.score >= best && !w.cheated) GOLD else SOFT, align = Align.center)).growX().row()
                val m = g.freshStars + g.dailyMedals + if (g.wolf) 1 else 0; if (m > 0) add(Table().apply { add(ui.image("sym_medal")).size(30f); add(ui.text("+$m medal${if (m > 1) "s" else ""}" + if (g.wolf) "  ·  Lone wolf" else "", 18, GOLD, "bold")).padLeft(6f) }).padTop(6f).row()
            }, {
                defaults().growX().padTop(9f); add(if (won && w.daily == 0) ui.button("NEXT MAP", "main", 25, "sym_play") { g.nextMap() } else ui.button("TRY AGAIN", "main", 25, "sym_play") { g.again() }).height(66f).row(); add(ui.button("Main menu") { g.toTitle() }).height(50f)
            })
        }
        if (first) g.stage.addAction(Actions.sequence(Actions.delay(1.8f), Actions.run { card("New orders from command", "You held the line, Sergeant. Last stand, God mode, Angel mode and the Daily challenge are now open. Spend your medals in the Garage.", "Report for duty") }))
    }

    /* ---- moving through menus with a controller or keys ---- */
    private var chosen: Plate? = null
    private fun plates(): List<Plate> { val out = ArrayList<Plate>(); fun go(a: Actor) { if (!a.isVisible) return; if (a is Plate) { if (!a.off) out += a } else if (a is Group) a.children.forEach(::go) }; go(pages.lastOrNull() ?: g.stage.root); return out }
    private fun spot(p: Plate) = p.localToStageCoordinates(Vector2(p.width / 2, p.height / 2))
    fun move(d: Int) {
        val all = plates(); val now = chosen?.takeIf { it in all }; val next = if (now == null) all.firstOrNull() else { val a = spot(now); all.filter { it !== now }.map { it to spot(it).sub(a) }.filter { (_, v) -> v.x * DX[d] - v.y * DY[d] > 8 }.minByOrNull { (_, v) -> val on = abs(v.x * DX[d] - v.y * DY[d]); val off = abs(v.x * DY[d]) + abs(v.y * DX[d]); on + off * 2.2f }?.first } ?: return
        chosen?.chosen = false; chosen = next; next.chosen = true; g.play("click"); var p: Group? = next.parent; while (p != null) { if (p is ScrollPane) { val v = next.localToAscendantCoordinates(p.actor, Vector2(0f, 0f)); p.scrollTo(v.x, v.y - 30, next.width, next.height + 60) }; p = p.parent }
    }
    fun press() { val p = chosen?.takeIf { it in plates() } ?: return main(); g.play("click"); p.act() }
    fun main() { val p = plates().firstOrNull { it.background === ui.back("main") } ?: return; g.play("click"); p.act() }

    /* ---- steel doors between screens ---- */
    private var doorT = -1f; private var doorA = ""; private var doorB = ""; private var doorGo: (() -> Unit)? = null; private var opening = false; private var openT = 0f
    val busy get() = doorT >= 0 || opening
    val closed get() = doorT >= SHUT
    fun doors(a: String, b: String, go: () -> Unit) { if (busy) return; doorT = 0f; doorA = a; doorB = b; doorGo = go; g.stage.root.touchable = Touchable.disabled; g.play("jet") }
    /** Starts with the doors shut, for the moment after a restart. */
    fun openDoors(a: String, b: String) { doorT = SHUT; doorA = a; doorB = b; doorGo = {}; g.stage.root.touchable = Touchable.disabled }
    var count = 0f; private set; private var counted = 0
    fun countdown() { count = 3f; counted = 4 }

    private class Banner(val t: Trophy?, val text: String, var age: Float = 0f)
    private val banners = ArrayList<Banner>()
    fun trophy(t: Trophy) { banners += Banner(t, t.name) }
    fun toast(s: String) { banners += Banner(null, s) }

    fun over(dt: Float) {
        batch.projectionMatrix.setToOrtho2D(0f, 0f, sw, sh); batch.begin()
        if (g.mode == Mode.INTRO) { val f = art.font("medium", 15, true); f.setColor(.8f, .76f, .7f, .8f); f.draw(batch, "Tap to skip", 0f, 34f, sw, Align.center, false) }
        if (count > 0 && !busy && g.mode == Mode.PLAY) {
            count -= dt / .55f; val n = ceil(count).toInt(); if (n != counted) { counted = n; g.play(if (n > 0) "count" else "go") }
            if (count > 0) { val k = 1 - (n - count); val f = art.font("stencil", 110, true); val z = .55f + .45f * Interpolation.pow3Out.apply(min(1f, (1 - k) * 3)); f.data.setScale(z / art.dp); f.setColor(1f, .95f, .88f, min(1f, k * 2.4f)); f.draw(batch, "$n", 0f, sh * .6f + 45 * z, sw, Align.center, false); f.data.setScale(1 / art.dp) }
        }
        door(min(dt, .04f)); banner(dt); batch.color = Color.WHITE; batch.end()
    }
    private fun door(dt: Float) {
        if (!busy) return
        if (doorT >= 0) { val was = doorT; doorT += dt; if (was < SHUT && doorT >= SHUT) g.play("clang"); if (doorT >= SHUT + .12f) doorGo?.let { doorGo = null; it() }; if (doorT > HOLD) { doorT = -1f; opening = true; openT = 0f; g.play("jet") } }
        else { openT += dt; if (openT > .42f) { opening = false; g.stage.root.touchable = Touchable.childrenOnly; return } }
        val k = if (opening) 1 - Interpolation.pow2In.apply(min(1f, openT / .42f)) else Interpolation.pow3In.apply(min(1f, doorT / SHUT)); val h = sh / 2 * k; val t = art.tex("plate_dark"); val white = art["white"]
        for (up in 0..1) {
            val y = if (up == 1) sh - h else h - sh / 2; batch.setColor(1.25f, 1.2f, 1.15f, 1f); batch.setColor(1f, 1f, 1f, 1f); batch.draw(t, 0f, y, sw, sh / 2, 0f, 0f, sw / 128, sh / 256)
            val e = if (up == 1) y else y + sh / 2 - 16; batch.setColor(.1f, .09f, .08f, 1f); batch.draw(white, 0f, e, sw, 16f); batch.setColor(GOLD.r, GOLD.g, GOLD.b, .9f); var x = -20f; while (x < sw + 20) { batch.draw(white, x, e, 6f, 0f, 12f, 16f, 1f, 1f, 0f); x += 26f }
            batch.setColor(0f, 0f, 0f, .5f); batch.draw(white, 0f, if (up == 1) e - 5 else e + 16, sw, 5f)
        }
        val a = if (opening) 1 - min(1f, openT * 5) else ((doorT - SHUT) * 5).coerceIn(0f, 1f)
        if (a > 0) {
            val f = art.font("stencil", 38, true); val fit = min(1f, (sw - 40) / width(f, doorA)); batch.setColor(.05f, .045f, .04f, .86f * a); batch.draw(white, 0f, sh / 2 - 48, sw, 100f); batch.setColor(BRICK_RED.r, BRICK_RED.g, BRICK_RED.b, a); batch.draw(white, 0f, sh / 2 + 52, sw, 2f); batch.draw(white, 0f, sh / 2 - 50, sw, 2f)
            f.data.setScale(fit / art.dp); f.setColor(1f, .95f, .88f, a); f.draw(batch, doorA, 0f, sh / 2 + 33, sw, Align.center, false); f.data.setScale(1 / art.dp); val u = art.font("medium", 18, true); u.data.setScale(min(1f, (sw - 30) / width(u, doorB)) / art.dp); u.setColor(.87f, .82f, .75f, a); u.draw(batch, doorB, 0f, sh / 2 - 14, sw, Align.center, false); u.data.setScale(1 / art.dp)
        }
    }
    private fun banner(dt: Float) {
        val b = banners.firstOrNull() ?: return; if (closed) return; if (b.age == 0f && b.t != null) g.play("get"); b.age += dt; if (b.age > 3f) { banners.removeAt(0); return }
        val k = Interpolation.pow3Out.apply(min(1f, b.age / .3f)) * min(1f, (3 - b.age) / .25f); val w = min(sw - 24, if (b.t != null) 330f else 300f); val h = if (b.t != null) 66f else 46f; val x = (sw - w) / 2; val y = sh - g.top - (h + 12) * k + if (g.mode == Mode.PLAY) -RubbleGuard.HUD * k else 0f
        batch.color = Color.WHITE; ui.back("panel").draw(batch, x, y, w, h)
        if (b.t != null) { batch.color = GOLD; batch.pic(art["disc"], x + 36, y + h / 2, 48f); batch.color = TROPHY_BACKS[TROPHIES.indexOf(b.t) % 5]; batch.pic(art["disc"], x + 36, y + h / 2, 41f); batch.color = Color.WHITE; batch.pic(art[tankPic(b.t.picture)], x + 36, y + h / 2, if (b.t.picture.startsWith("drop_")) 30f else 40f); val s = art.font("medium", 14); s.color = DIM; s.draw(batch, "Trophy earned", x + 72, y + h - 14); val f = art.font("bold", 19); f.color = GOLD; f.draw(batch, b.text, x + 72, y + h - 33) }
        else { val f = art.font("bold", 16); f.color = INK; f.draw(batch, b.text, x, y + h / 2 + 7, w, Align.center, false) }
    }
    fun resized() { if (pages.isEmpty()) redo() }

    private companion object {
        const val SHUT = .3f; const val HOLD = 1.75f; val SOFT: Color = Color.valueOf("ddd2c7"); val WARN: Color = Color.valueOf("ff6a4a")
        val TROPHY_BACKS = listOf("7d8b5a", "4f6f9c", "b5463c", "6e5530", "56606a").map { Color.valueOf(it) }
    }
}
