package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.firebase.configureAppCheck
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.AetheronTheme
import com.example.voice.AetheronWakeService
import com.example.voice.BubbleActivity

class MainActivity : ComponentActivity() {
    private var incomingQuickPrompt by mutableStateOf<String?>(null)
    private var incomingStartVoice by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        extractLaunchExtras(intent)
        enableEdgeToEdge()

        setContent {
            AetheronTheme {
                AppNavigation(
                    incomingQuickPrompt = incomingQuickPrompt,
                    incomingStartVoice = incomingStartVoice,
                    onConsumeIncomingExtras = {
                        incomingQuickPrompt = null
                        incomingStartVoice = false
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractLaunchExtras(intent)
    }

    private fun extractLaunchExtras(intent: Intent?) {
        val quick = intent?.getStringExtra(BubbleActivity.EXTRA_QUICK_PROMPT)
        if (!quick.isNullOrBlank()) {
            incomingQuickPrompt = quick
        }
        if (intent?.getBooleanExtra(AetheronWakeService.EXTRA_START_VOICE, false) == true) {
            incomingStartVoice = true
        }
    }
}
