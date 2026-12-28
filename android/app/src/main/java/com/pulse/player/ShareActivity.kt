package com.pulse.player

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.theme.PulsePlayerTheme

class ShareActivity : RecognitionActivity() {
    override val viewModel: RecognitionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIncomingIntent(intent)
        if (isFinishing) return
        if (viewModel.recognition.value == null && savedInstanceState == null) {
            closePrompt()
            return
        }
        val language = AppLanguage.fromCode(
            getSharedPreferences("pulse_app_prefs", MODE_PRIVATE).getString("app_lang", "en")
        )
        setContent { PulsePlayerTheme { RecognitionPrompt(language) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun openSongSearch(query: String) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_SEARCH
            putExtra(android.app.SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        })
        closePrompt()
    }

    override fun acceptMusicLink(text: String) {
        // Strip chooser flags and forward links to the player.
        startActivity(Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        })
        closePrompt()
    }

    override fun closePrompt() {
        if (isTaskRoot) finishAndRemoveTask() else finish()
    }


}
