package com.sagar.prometheus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.sagar.prometheus.core.AssistantCore
import com.sagar.prometheus.ui.HomeScreen
import com.sagar.prometheus.ui.Ink
import com.sagar.prometheus.ui.MemoryScreen
import com.sagar.prometheus.ui.PrometheusTheme
import com.sagar.prometheus.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PrometheusTheme { App() } }
    }

    override fun onStart() { super.onStart(); AssistantCore.appVisible = true }
    override fun onStop() { super.onStop(); AssistantCore.appVisible = false }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf("home") }
    var hasMic by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasMic = ok
        if (ok) AssistantCore.startListening() else AssistantCore.log("Microphone permission denied")
    }
    BackHandler(screen != "home") { screen = "home" }
    Surface(Modifier.fillMaxSize(), color = Ink) {
        when (screen) {
            "memory" -> MemoryScreen { screen = "home" }
            "settings" -> SettingsScreen { screen = "home" }
            else -> HomeScreen(
                hasMic = hasMic,
                onMic = { if (hasMic) AssistantCore.micTap() else micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onMemory = { screen = "memory" },
                onSettings = { screen = "settings" }
            )
        }
    }
}
