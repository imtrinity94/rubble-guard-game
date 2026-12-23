package com.imtrinity94.rubbleguard

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.util.AtomicFile
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.webkit.WebViewAssetLoader
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

private const val HOST = WebViewAssetLoader.DEFAULT_DOMAIN

/** Shows the game full screen and gives it what a web page can't do alone: fold position, controllers, safe storage and Google Play Games. */
class MainActivity : ComponentActivity(), InputManager.InputDeviceListener {
    private lateinit var web: WebView
    private lateinit var play: PlayGamesLink
    private val inputs by lazy { getSystemService(Context.INPUT_SERVICE) as InputManager }
    private val progress by lazy { getSharedPreferences("progress", Context.MODE_PRIVATE) }
    private val battle by lazy { AtomicFile(File(filesDir, "battle.json")) }
    private var loaded = false
    private var fold = -1

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        play = PlayGamesLink(this) { js("rubblePlay($it)") }

        val assets = WebViewAssetLoader.Builder().addPathHandler("/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this).apply {
            setBackgroundColor(Color.rgb(0x1D, 0x1B, 0x1A))
            isVerticalScrollBarEnabled = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.textZoom = 100 // the layout is sized for the screen already
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            addJavascriptInterface(Bridge(), "RubbleApp")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    Log.println(if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) Log.ERROR else Log.INFO, "RubbleGuard", "${m.message()} (line ${m.lineNumber()})")
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = assets.shouldInterceptRequest(request.url)

                // only the game's own page ever opens here
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.host != HOST

                override fun onPageFinished(view: WebView, url: String) {
                    loaded = true
                    sendFold()
                    play.refresh()
                }

                // Android can stop the page to free memory: start again, the battle is saved
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    loaded = false
                    recreate()
                    return true
                }
            }
        }
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(0x1D, 0x1B, 0x1A)); addView(web) }
        setContentView(root)
        // stay clear of the camera hole, and of the system bars while they show
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }

        onBackPressedDispatcher.addCallback(this) {
            if (loaded) web.evaluateJavascript("rubbleBack()") { if (it != "true") moveTaskToBack(true) } else finish()
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@MainActivity).windowLayoutInfo(this@MainActivity).collect { info ->
                    // half-folded like a laptop: the battle goes on the upper half, the controls on the lower one
                    val hinge = info.displayFeatures.filterIsInstance<FoldingFeature>()
                        .find { it.state == FoldingFeature.State.HALF_OPENED && it.orientation == FoldingFeature.Orientation.HORIZONTAL }
                    fold = hinge?.bounds?.top ?: -1
                    sendFold()
                }
            }
        }
        inputs.registerInputDeviceListener(this, null)
        web.loadUrl("https://$HOST/index.html")
    }

    private fun js(code: String) {
        runOnUiThread { if (loaded) web.evaluateJavascript(code, null) }
    }

    private fun sendFold() {
        val at = IntArray(2).also { web.getLocationInWindow(it) }
        js("rubbleFold(${if (fold < 0) 0f else (fold - at[1]) / resources.displayMetrics.density})")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        if (loaded) play.refresh()
    }

    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        inputs.unregisterInputDeviceListener(this)
        web.destroy()
        super.onDestroy()
    }

    /* ---- controllers: the page is told which buttons are down, numbered as in the web's standard gamepad ---- */
    private var buttons = 0
    private var hat = 0
    private var stickX = 0f
    private var stickY = 0f

    private fun isPad(source: Int) = source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD || source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK

    private fun sendPad() = js("rubblePad(${buttons or hat},$stickX,$stickY)")

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val bit = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> 0
            KeyEvent.KEYCODE_BUTTON_B -> 1
            KeyEvent.KEYCODE_BUTTON_X -> 2
            KeyEvent.KEYCODE_BUTTON_Y -> 3
            KeyEvent.KEYCODE_BUTTON_R2 -> 7
            KeyEvent.KEYCODE_BUTTON_START -> 9
            KeyEvent.KEYCODE_DPAD_UP -> 12
            KeyEvent.KEYCODE_DPAD_DOWN -> 13
            KeyEvent.KEYCODE_DPAD_LEFT -> 14
            KeyEvent.KEYCODE_DPAD_RIGHT -> 15
            else -> return super.dispatchKeyEvent(event)
        }
        // arrow keys on a normal keyboard go to the page as they are
        if (bit >= 12 && !isPad(event.source) && !isPad(event.device?.sources ?: 0)) return super.dispatchKeyEvent(event)
        buttons = if (event.action == KeyEvent.ACTION_DOWN) buttons or (1 shl bit) else buttons and (1 shl bit).inv()
        if (event.repeatCount == 0) sendPad()
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK || event.action != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(event)
        val hx = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        hat = (if (hy < -.5f) 1 shl 12 else 0) or (if (hy > .5f) 1 shl 13 else 0) or (if (hx < -.5f) 1 shl 14 else 0) or (if (hx > .5f) 1 shl 15 else 0)
        if (maxOf(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS)) > .4f) hat = hat or (1 shl 7)
        stickX = event.getAxisValue(MotionEvent.AXIS_X)
        stickY = event.getAxisValue(MotionEvent.AXIS_Y)
        sendPad()
        return true
    }

    override fun onInputDeviceAdded(id: Int) {}
    override fun onInputDeviceChanged(id: Int) {}
    override fun onInputDeviceRemoved(id: Int) {
        if (InputDevice.getDeviceIds().any { isPad(InputDevice.getDevice(it)?.sources ?: 0) }) return
        buttons = 0; hat = 0; stickX = 0f; stickY = 0f
        js("rubblePad(-1,0,0)")
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        play.refresh()
    }

    /** What the page can call, as window.RubbleApp. Only the game's own page is ever loaded. Calls arrive on a background thread. */
    private inner class Bridge {
        // a second copy of the progress, outside the browser's storage, so Android's backup can carry it to a new phone
        @JavascriptInterface fun keep(json: String) = progress.edit { putString("store", json) }
        @JavascriptInterface fun kept(): String = progress.getString("store", null) ?: ""

        @JavascriptInterface fun keepBattle(json: String) {
            if (json.isEmpty()) { battle.delete(); return }
            try {
                val out = battle.startWrite()
                try { out.write(json.toByteArray()); battle.finishWrite(out) } catch (e: IOException) { battle.failWrite(out); throw e }
            } catch (e: IOException) { Log.w("RubbleGuard", "Battle not saved", e) }
        }
        @JavascriptInterface fun keptBattle(): String = try { String(battle.readFully()) } catch (e: IOException) { "" }

        @JavascriptInterface fun awake(on: Boolean) = runOnUiThread { web.keepScreenOn = on }

        @JavascriptInterface fun playReady(): Boolean = play.ready
        @JavascriptInterface fun signIn() = runOnUiThread { play.signIn() }
        @JavascriptInterface fun unlock(key: String) = runOnUiThread { play.unlock(key) }
        @JavascriptInterface fun steps(key: String, n: Int) = runOnUiThread { play.steps(key, n) }
        @JavascriptInterface fun score(board: String, score: String) = runOnUiThread { score.toLongOrNull()?.let { play.score(board, it) } }
        @JavascriptInterface fun showTrophies() = runOnUiThread { play.showAchievements() }
        @JavascriptInterface fun showBoards() = runOnUiThread { play.showLeaderboards() }
    }
}
