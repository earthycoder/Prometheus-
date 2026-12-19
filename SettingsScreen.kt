package com.sagar.prometheus.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sagar.prometheus.core.AssistantCore
import com.sagar.prometheus.data.Prefs
import com.sagar.prometheus.service.ListenService

private fun granted(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

@Composable
private fun Section(title: String) {
    Text(title, color = Emerald, fontSize = 12.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var base by remember { mutableStateOf(Prefs.apiBase) }
    var model by remember { mutableStateOf(Prefs.apiModel) }
    var key by remember { mutableStateOf(Prefs.apiKey) }
    var share by remember { mutableStateOf(Prefs.shareMemory) }
    var humor by remember { mutableStateOf(Prefs.humor) }
    var pitch by remember { mutableStateOf(Prefs.pitch) }
    var rate by remember { mutableStateOf(Prefs.rate) }
    var bg by remember { mutableStateOf(ListenService.running) }
    var vlang by remember { mutableStateOf("en") }
    var voiceSel by remember { mutableStateOf(Prefs.voiceFor("en")) }

    fun startBg() {
        Prefs.background = true
        ContextCompat.startForegroundService(ctx, Intent(ctx, ListenService::class.java))
        bg = true
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted(ctx, Manifest.permission.RECORD_AUDIO)) startBg() else bg = false
    }

    Column(Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ BACK") }
            Text("SETTINGS", color = Mint, letterSpacing = 3.sp)
        }

        Section("AI PROVIDER (cloud — your typed messages are sent here)")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { base = "https://api.groq.com/openai/v1"; model = "llama-3.3-70b-versatile"; Prefs.apiBase = base; Prefs.apiModel = model }) { Text("Groq", fontSize = 12.sp) }
            OutlinedButton(onClick = { base = "https://generativelanguage.googleapis.com/v1beta/openai"; model = "gemini-2.0-flash"; Prefs.apiBase = base; Prefs.apiModel = model }) { Text("Gemini", fontSize = 12.sp) }
            OutlinedButton(onClick = { base = "https://openrouter.ai/api/v1"; model = "meta-llama/llama-3.3-70b-instruct:free"; Prefs.apiBase = base; Prefs.apiModel = model }) { Text("OpenRouter", fontSize = 12.sp) }
        }
        Text("Free tiers have rate limits and model names change. If a preset fails, check the provider's site and edit the model name.", fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        OutlinedTextField(base, { base = it; Prefs.apiBase = it }, Modifier.fillMaxWidth(), label = { Text("API base URL") }, singleLine = true)
        OutlinedTextField(model, { model = it; Prefs.apiModel = it }, Modifier.fillMaxWidth(), label = { Text("Model") }, singleLine = true)
        OutlinedTextField(
            key, { key = it; Prefs.apiKey = it }, Modifier.fillMaxWidth(), label = { Text("API key (stored encrypted on device)") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(share, { share = it; Prefs.shareMemory = it })
            Text("  Let the AI provider see my stored memory (off = memory never leaves this device)", fontSize = 12.sp)
        }

        Section("PERSONALITY — HUMOUR")
        Row {
            listOf("low", "medium", "high").forEach { h ->
                TextButton(onClick = { humor = h; Prefs.humor = h }) { Text(h.uppercase() + if (humor == h) " •" else "") }
            }
        }

        Section("VOICE")
        Text("Pitch (lower = deeper)", fontSize = 12.sp)
        Slider(pitch, { pitch = it; Prefs.pitch = it }, valueRange = 0.6f..1.3f)
        Text("Speed", fontSize = 12.sp)
        Slider(rate, { rate = it; Prefs.rate = it }, valueRange = 0.6f..1.5f)
        Row {
            TextButton(onClick = { vlang = "en"; voiceSel = Prefs.voiceFor("en") }) { Text("ENGLISH VOICES" + if (vlang == "en") " •" else "", fontSize = 12.sp) }
            TextButton(onClick = { vlang = "hi"; voiceSel = Prefs.voiceFor("hi") }) { Text("HINDI VOICES" + if (vlang == "hi") " •" else "", fontSize = 12.sp) }
        }
        val voices = remember(vlang) { AssistantCore.speaker.voiceList(vlang) }
        if (voices.isEmpty()) {
            Text("No voices reported. Install Google Speech Services and download voice data (button below).", fontSize = 12.sp)
        }
        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
            voices.forEach { v ->
                val sel = voiceSel == v.name
                Text(
                    (if (sel) "● " else "○ ") + v.name + "  (" + (if (v.isNetworkConnectionRequired) "online" else "offline") + ")",
                    fontSize = 12.sp, color = if (sel) Emerald else Mint,
                    modifier = Modifier.fillMaxWidth().clickable {
                        Prefs.setVoiceFor(vlang, v.name); voiceSel = v.name
                        AssistantCore.speaker.speak(if (vlang == "hi") "नमस्ते सागर, यह मेरी आवाज़ है।" else "Hello Sagar. This is my voice. Shall I use it?", vlang == "hi")
                    }.padding(vertical = 6.dp)
                )
            }
        }
        Text("Tap a voice to hear it and select it. Android doesn't label gender reliably, so audition a few and pick the male one you like.", fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = { Prefs.setVoiceFor(vlang, null); voiceSel = null }) { Text("AUTO", fontSize = 12.sp) }
            OutlinedButton(onClick = {
                try { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (e: Exception) { AssistantCore.log("Couldn't open TTS settings") }
            }) { Text("INSTALL MORE VOICES", fontSize = 12.sp) }
        }

        Section("BACKGROUND WAKE WORD")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(bg, { on ->
                if (on) {
                    val need = buildList {
                        if (!granted(ctx, Manifest.permission.RECORD_AUDIO)) add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= 33 && !granted(ctx, Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (need.isEmpty()) startBg() else permLauncher.launch(need.toTypedArray())
                } else {
                    ctx.stopService(Intent(ctx, ListenService::class.java))
                    Prefs.background = false
                    bg = false
                }
            })
            Text("  Listen for \"Prometheus\" (shows a notification while the mic is active)", fontSize = 12.sp)
        }
        Text("Honest limits: this uses Android's speech recogniser in a loop, which may use Google's servers and can drain battery. It stops after reboot, force-stop, or when Android restricts battery. Device actions still need the app open on screen.", fontSize = 11.sp)

        Section("PRIVACY")
        Text("Local on this device: memory, conversation history, settings, the API key (encrypted).\nSent to the cloud: your messages to the AI provider; web searches to DuckDuckGo/Wikipedia and pages you ask me to research; speech to Google's recogniser (depending on your device). No analytics, no ads, no hidden recording.", fontSize = 12.sp)
    }
}
