package com.imtrinity94.rubbleguard

import android.app.Activity
import android.content.Intent
import android.util.Log
import com.google.android.gms.games.PlayGames
import com.google.android.gms.tasks.Task

/**
 * Google Play Games: achievements and leaderboards.
 * The game decides what is earned; this only passes it on. Does nothing until games-ids.xml is filled in.
 */
class PlayGamesLink(private val activity: Activity, private val onSignedIn: (Boolean) -> Unit) {
    val ready = activity.getString(R.string.app_id).isNotBlank()
    private var signedIn = false

    fun refresh() {
        if (ready) PlayGames.getGamesSignInClient(activity).isAuthenticated.addOnCompleteListener { report(it.isSuccessful && it.result.isAuthenticated) }
    }

    fun signIn() {
        if (ready) PlayGames.getGamesSignInClient(activity).signIn().addOnCompleteListener { report(it.isSuccessful && it.result.isAuthenticated) }
    }

    private fun report(on: Boolean) {
        if (on == signedIn) return
        signedIn = on
        onSignedIn(on)
    }

    fun unlock(key: String) = withId("achievement_$key") { PlayGames.getAchievementsClient(activity).unlock(it) }

    fun steps(key: String, steps: Int) = withId("achievement_$key") { PlayGames.getAchievementsClient(activity).setSteps(it, steps) }

    fun score(board: String, score: Long) {
        val name = when (board) {
            "best" -> "leaderboard_maps"
            "hordeBest" -> "leaderboard_last_stand"
            "godBest" -> "leaderboard_god_mode"
            "angelBest" -> "leaderboard_angel_mode"
            else -> return
        }
        withId(name) { PlayGames.getLeaderboardsClient(activity).submitScore(it, score) }
    }

    fun showAchievements() { if (signedIn) open(PlayGames.getAchievementsClient(activity).achievementsIntent) }

    fun showLeaderboards() { if (signedIn) open(PlayGames.getLeaderboardsClient(activity).allLeaderboardsIntent) }

    // startActivityForResult is what tells Play Games which game is asking
    @Suppress("DEPRECATION")
    private fun open(intent: Task<Intent>) {
        intent.addOnSuccessListener { activity.startActivityForResult(it, 1) }
            .addOnFailureListener { Log.w("RubbleGuard", "Play Games screen did not open", it) }
    }

    // IDs are looked up by name, so the file from Play Console can be pasted in as it is
    private fun withId(name: String, use: (String) -> Unit) {
        if (!ready || !signedIn) return
        val res = activity.resources.getIdentifier(name, "string", activity.packageName)
        if (res == 0) Log.w("RubbleGuard", "No Play Games ID for $name") else use(activity.getString(res))
    }
}
