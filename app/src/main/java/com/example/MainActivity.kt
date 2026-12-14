package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.configureAppCheck
import com.example.data.preferences.UserPreferences
import com.example.ui.navigation.UpscAppShell
import com.example.ui.theme.MyUpscJourneyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val upscApp = application as UpscApplication
        setContent {
            val prefs by upscApp.repository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = UserPreferences())

            MyUpscJourneyTheme(
                themeStyle = prefs.darkThemeStyle,
                fontScale = prefs.fontScale
            ) {
                UpscAppShell(app = upscApp)
            }
        }
    }
}
