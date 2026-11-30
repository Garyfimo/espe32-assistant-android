package com.garyfimo.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.garyfimo.assistant.ui.AssistantApp
import com.garyfimo.assistant.ui.theme.AssistantTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AssistantTheme {
                AssistantApp()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Swap the launcher-icon alias only once the activity is backgrounded; disabling the
        // currently-enabled alias while it's the foreground task's root would finish the task.
        LauncherIcon.applyPending(this)
    }
}
