package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.app.configureAppCheck
import com.example.ui.VoicePilotApp
import com.example.ui.theme.VoicePilotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge and render VoicePilot UI.
        enableEdgeToEdge()
        setContent {
            VoicePilotTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    VoicePilotApp()
                }
            }
        }
    }
}
