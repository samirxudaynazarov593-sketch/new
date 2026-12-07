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

        // Install App Check before Compose creates any Firebase AI-dependent UI.
        configureAppCheck(applicationContext)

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
