package com.imtrinity94.rubbleguard

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import java.io.File

/**
 * Runs the game on a computer, for testing. Arguments: size (900x1040), pixels per unit (2), save folder, then an optional script:
 * steps like 300:shot=name, 320:tap=x,y (parts of the screen from the top left), 330:key=UP, 400:map=4, 500:quit. The number is the frame.
 */
fun main(a: Array<String>) {
    val (w, h) = (a.getOrNull(0) ?: "900x1040").split("x").map { it.toInt() }
    val dir = File(a.getOrNull(2) ?: "save").apply { mkdirs() }
    val game = RubbleGuard(object : Platform {
        override val refit = System.getenv("REFIT") == "1"
        private fun f(n: String) = File(dir, n)
        override fun loadProgress() = f("progress.json").takeIf { it.exists() }?.readText()
        override fun saveProgress(json: String) = f("progress.json").writeText(json)
        override fun loadBattle() = f("battle.json").takeIf { it.exists() }?.readText()
        override fun saveBattle(json: String?) { if (json == null) f("battle.json").delete() else f("battle.json").writeText(json) }
    }, (a.getOrNull(1) ?: "2").toFloat())
    val script = a.drop(3).map { val (n, c) = it.split(":", limit = 2); n.toInt() to c }
    var frame = 0
    val shell = object : ApplicationListener by game {
        override fun render() {
            game.render(); frame++
            for ((n, c) in script) if (n == frame) {
                val (k, v) = (c.split("=", limit = 2) + "").take(2); val input = Gdx.input.inputProcessor
                when (k) {
                    "shot" -> { val p = Pixmap.createFromFrameBuffer(0, 0, w, h); PixmapIO.writePNG(Gdx.files.absolute("/tmp/v/$v.png"), p, 1, true); p.dispose() }
                    "tap" -> { val (x, y) = v.split(",").map { it.toFloat() }; input.touchDown((x * w).toInt(), (y * h).toInt(), 0, 0); input.touchUp((x * w).toInt(), (y * h).toInt(), 0, 0) }
                    "down" -> { val (x, y, p) = v.split(","); input.touchDown((x.toFloat() * w).toInt(), (y.toFloat() * h).toInt(), p.toInt(), 0) }
                    "drag" -> { val (x, y, p) = v.split(","); input.touchDragged((x.toFloat() * w).toInt(), (y.toFloat() * h).toInt(), p.toInt()) }
                    "up" -> { val (x, y, p) = v.split(","); input.touchUp((x.toFloat() * w).toInt(), (y.toFloat() * h).toInt(), p.toInt(), 0) }
                    "key" -> { input.keyDown(Input.Keys.valueOf(v)); input.keyUp(Input.Keys.valueOf(v)) }
                    "hold" -> input.keyDown(Input.Keys.valueOf(v)); "let" -> input.keyUp(Input.Keys.valueOf(v))
                    "launch" -> { val (b, m) = v.split(","); game.launch(Battle.valueOf(b), m.toInt()) }
                    "day" -> game.world.night = false; "take" -> game.world.take(v); "win" -> { game.world.queue.clear(); game.world.tanks.removeAll { it.foe } }; "lose" -> { game.world.relay = false; game.world.endIn = 5; game.world.won = false }
                    "refit" -> game.prepareRefit(); "quit" -> Gdx.app.exit(); "say" -> println("$frame ${game.mode} t=${game.world.t} stage=${game.world.stage} tanks=${game.world.tanks.size} score=${game.world.score} size=${game.world.cols}x${game.world.rows} fps=${Gdx.graphics.framesPerSecond}")
                }
            }
        }
    }
    Lwjgl3Application(shell, Lwjgl3ApplicationConfiguration().apply { setTitle("Rubble Guard"); setWindowedMode(w, h); setForegroundFPS(60); useVsync(false) })
}
