package com.motonotch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class Screen { HOME, GESTURES, CALIBRATION, PRIVACY, APPEARANCE }

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        setContent {
            var themeMode by remember { mutableIntStateOf(prefs.theme) }
            var screen by remember { mutableStateOf(Screen.HOME) }
            BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
            MotoTheme(themeMode) {
                Surface(Modifier.fillMaxSize()) {
                    val m = Modifier.safeDrawingPadding().padding(16.dp)
                    when (screen) {
                        Screen.HOME -> HomeScreen(m, resumeTick) { screen = it }
                        Screen.GESTURES -> GesturesScreen(m, prefs) { screen = Screen.HOME }
                        Screen.CALIBRATION -> CalibrationScreen(m, prefs) { screen = Screen.HOME }
                        Screen.PRIVACY -> PrivacyScreen(m, prefs, resumeTick) { screen = Screen.HOME }
                        Screen.APPEARANCE -> AppearanceScreen(m, prefs, { themeMode = it }) { screen = Screen.HOME }
                    }
                }
            }
        }
    }
}
