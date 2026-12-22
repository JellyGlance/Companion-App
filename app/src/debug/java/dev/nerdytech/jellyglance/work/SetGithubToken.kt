package dev.nerdytech.jellyglance.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Debug builds only: hands the app a GitHub token for testing, so repeated update checks don't hit
 * GitHub's 60-an-hour anonymous limit. Kept in the app's private storage on the test device, never
 * in the APK. Only adb can send it (the receiver needs the DUMP permission). An empty token clears it.
 *
 *   adb shell am broadcast -a dev.nerdytech.jellyglance.SET_GITHUB_TOKEN -p <package> --es token "$(gh auth token)"
 */
class SetGithubToken : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra("token").orEmpty().trim()
        val prefs = context.getSharedPreferences("debug-github", Context.MODE_PRIVATE).edit()
        if (Regex("^[A-Za-z0-9_]+$").matches(token)) prefs.putString("token", token) else prefs.remove("token")
        prefs.apply()
        resultData = if (token.isEmpty()) "cleared" else "saved"
    }
}
