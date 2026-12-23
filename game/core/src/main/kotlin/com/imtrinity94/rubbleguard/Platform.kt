package com.imtrinity94.rubbleguard

/** What the game needs from the device it runs on. */
interface Platform {
    /** True when the app has just restarted itself because the screen changed size. */
    val refit: Boolean
    fun loadProgress(): String?
    fun saveProgress(json: String)
    fun loadBattle(): String?
    fun saveBattle(json: String?)
    fun rumble(ms: Int) {}
    fun awake(on: Boolean) {}
    /** Leaves the game to the home screen. */
    fun leave() {}
    val playReady get() = false
    val playSignedIn get() = false
    fun playSignIn() {}
    fun unlock(key: String) {}
    fun steps(key: String, n: Int) {}
    fun score(board: String, score: Int) {}
    fun showTrophies() {}
    fun showBoards() {}
}
