package com.imtrinity94.rubbleguard

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.AtomicFile
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** Runs the game full screen and gives it what only Android can: storage, vibration, controllers, Google Play Games, and a restart when the screen changes. */
class MainActivity : AndroidApplication(), InputManager.InputDeviceListener, Platform {
    private lateinit var game: RubbleGuard
    private lateinit var play: PlayGamesLink
    private val inputs by lazy { getSystemService(Context.INPUT_SERVICE) as InputManager }
    private val progress by lazy { getSharedPreferences("progress", Context.MODE_PRIVATE) }
    private val battle by lazy { AtomicFile(File(filesDir, "battle.json")) }
    @Suppress("DEPRECATION")
    private val vibrator by lazy { getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refit = intent.getBooleanExtra(REFIT, false)
        intent.removeExtra(REFIT)
        play = PlayGamesLink(this) { on -> playSignedIn = on; if (on) postRunnable { game.syncPlay() } }
        game = RubbleGuard(this)
        initialize(game, AndroidApplicationConfiguration().apply {
            useImmersiveMode = true
            renderUnderCutout = true
            useAccelerometer = false
            useCompass = false
            useGyroscope = false
            maxSimultaneousSounds = 16
        })
        size = windowSize()
        inputs.registerInputDeviceListener(this, null)
        if (BuildConfig.DEBUG) main.post(tell)
    }

    override fun onResume() {
        super.onResume()
        shown = true
        play.refresh()
        checkSize()
    }

    override fun onPause() {
        shown = false
        main.removeCallbacks(restart)
        super.onPause()
    }

    override fun onDestroy() {
        inputs.unregisterInputDeviceListener(this)
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /* ---- full screen ---- */
    override fun useImmersiveMode(use: Boolean) {
        super.useImmersiveMode(use)
        if (use && Build.VERSION.SDK_INT >= 30) window.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    /* ---- a new screen size: the app restarts in the layout for that size, and the map being played starts again ---- */
    private var size = 0 to 0
    private var shown = false

    /** The size of the whole window, bars included, so that bars sliding in and out don't count as a change. */
    private fun windowSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) windowManager.currentWindowMetrics.bounds.let { it.width() to it.height() }
        else resources.configuration.let { it.screenWidthDp to it.screenHeightDp }

    override fun onConfigurationChanged(config: android.content.res.Configuration) {
        super.onConfigurationChanged(config)
        checkSize()
    }

    /** Folding reports a few sizes on the way, so this waits until the last one has settled. Out of sight, it waits for the player to come back. */
    private fun checkSize() {
        main.removeCallbacks(restart)
        if (shown && windowSize() != size) main.postDelayed(restart, 350)
    }

    private val restart = Runnable {
        if (isFinishing || windowSize() == size) return@Runnable
        postRunnable {
            game.prepareRefit()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                Log.i(TAG, "Restarting for a new screen size: $size to ${windowSize()}")
                finish()
                startActivity(Intent(this, MainActivity::class.java).putExtra(REFIT, true).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
        }
    }

    /* ---- what the game asks for; called from the game's own thread ---- */
    override var refit = false
        private set

    override fun loadProgress(): String? = progress.getString("store", null)
    override fun saveProgress(json: String) = progress.edit().putString("store", json).apply()

    override fun loadBattle(): String? = try { String(battle.readFully()) } catch (e: IOException) { null }
    override fun saveBattle(json: String?) {
        if (json == null) { battle.delete(); return }
        try {
            val out = battle.startWrite()
            try { out.write(json.toByteArray()); battle.finishWrite(out) } catch (e: IOException) { battle.failWrite(out); throw e }
        } catch (e: IOException) { Log.w(TAG, "Battle not saved", e) }
    }

    override fun rumble(ms: Int) {
        if (!vibrator.hasVibrator()) return
        val strength = if (vibrator.hasAmplitudeControl()) (60 + ms).coerceAtMost(255) else VibrationEffect.DEFAULT_AMPLITUDE
        vibrator.vibrate(VibrationEffect.createOneShot(ms.toLong().coerceAtLeast(1), strength))
    }

    override fun awake(on: Boolean) = runOnUiThread {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun leave() { runOnUiThread { moveTaskToBack(true) } }

    /* ---- Google Play Games ---- */
    override val playReady get() = play.ready
    @Volatile override var playSignedIn = false
        private set
    override fun playSignIn() = runOnUiThread { play.signIn() }
    override fun unlock(key: String) = runOnUiThread { play.unlock(key) }
    override fun steps(key: String, n: Int) = runOnUiThread { play.steps(key, n) }
    override fun score(board: String, score: Int) = runOnUiThread { play.score(board, score.toLong()) }
    override fun showTrophies() = runOnUiThread { play.showAchievements() }
    override fun showBoards() = runOnUiThread { play.showLeaderboards() }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        play.refresh()
    }

    /* ---- controllers ---- */
    private var buttons = 0
    private var hat = -1
    private var stick = -1
    private var trigger = false

    private fun isPad(source: Int) = source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD || source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK

    private fun sendPad(connected: Boolean = true) {
        val d = if (stick >= 0) stick else if (hat >= 0) hat else (0..3).firstOrNull { buttons and (1 shl it) != 0 } ?: -1
        val fire = trigger || buttons and FIRE != 0
        val start = buttons and START != 0
        postRunnable { game.controller(connected, d, fire, start) }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val bit = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> 1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 2
            KeyEvent.KEYCODE_DPAD_DOWN -> 4
            KeyEvent.KEYCODE_DPAD_LEFT -> 8
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_R2 -> FIRE
            KeyEvent.KEYCODE_BUTTON_START -> START
            // B goes back, like the phone's own back button
            KeyEvent.KEYCODE_BUTTON_B -> { if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) postRunnable { game.goBack() }; return true }
            else -> return super.dispatchKeyEvent(event)
        }
        // arrow keys on a normal keyboard go to the game as they are
        if (bit <= 8 && !isPad(event.source) && !isPad(event.device?.sources ?: 0)) return super.dispatchKeyEvent(event)
        buttons = if (event.action == KeyEvent.ACTION_DOWN) buttons or bit else buttons and bit.inv()
        if (event.repeatCount == 0) sendPad()
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK || event.action != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(event)
        hat = way(event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y), .5f)
        stick = way(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y), .35f)
        trigger = maxOf(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS)) > .4f
        sendPad()
        return true
    }

    private fun way(x: Float, y: Float, least: Float) =
        if (maxOf(abs(x), abs(y)) < least) -1 else if (abs(x) > abs(y)) (if (x > 0) 1 else 3) else (if (y > 0) 2 else 0)

    override fun onInputDeviceAdded(id: Int) {}
    override fun onInputDeviceChanged(id: Int) {}
    override fun onInputDeviceRemoved(id: Int) {
        if (InputDevice.getDeviceIds().any { isPad(InputDevice.getDevice(it)?.sources ?: 0) }) return
        buttons = 0; hat = -1; stick = -1; trigger = false
        sendPad(connected = false)
    }

    /* ---- for the emulator test, in debug builds only: it reads the game's state from the log and can start a battle ---- */
    private val tell = object : Runnable {
        override fun run() {
            postRunnable { Log.i(TAG, "state ${game.state()} fps=${graphics.framesPerSecond}") }
            main.postDelayed(this, 1000)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!BuildConfig.DEBUG) return
        val map = intent.getIntExtra("map", 0)
        val score = intent.getIntExtra("score", 0)
        val go = intent.getBooleanExtra("go", false)
        postRunnable {
            if (map > 0) game.launch(Battle.MAPS, map)
            if (score > 0) game.world.score = score
            if (go) if (game.mode == Mode.PAUSE) game.unpause() else game.carryOn()
        }
    }

    private companion object {
        const val TAG = "RubbleGuard"
        const val REFIT = "refit"
        const val FIRE = 16
        const val START = 32
    }
}
