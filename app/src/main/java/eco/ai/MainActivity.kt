package eco.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eco.ai.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: EcoViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val theme = remember(state.revision) { vm.setting("theme", "system") }
            val dark = theme == "dark" || (theme == "system" && isSystemInDarkTheme())
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = if (dark) darkColorScheme(onPrimary = Color(0xFF00391F), primary = Color(0xFF86D9A8), secondary = Color(0xFFB6CEBC), primaryContainer = Color(0xFF164D35), secondaryContainer = Color(0xFF293E30), surface = Color(0xFF111A14), background = Color(0xFF111A14), surfaceContainer = Color(0xFF1B271E), surfaceContainerHighest = Color(0xFF29362D), onSecondaryContainer = Color(0xFFD5EBDD)) else lightColorScheme(onPrimary = Color.White, primary = Color(0xFF216B49), secondary = Color(0xFF527662), primaryContainer = Color(0xFFC8EBD5), secondaryContainer = Color(0xFFE0EDDF), background = Color(0xFFF6F9F5), surface = Color(0xFFF6F9F5), surfaceContainer = Color(0xFFEDF3EC), surfaceContainerHighest = Color(0xFFE5EEE6), onSecondaryContainer = Color(0xFF183C28))) {
                EcoApp(vm, state)
            }
        }
    }
}

