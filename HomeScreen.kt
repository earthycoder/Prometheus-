package com.sagar.prometheus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sagar.prometheus.core.AssistantCore
import com.sagar.prometheus.core.Orb

@Composable
fun HomeScreen(hasMic: Boolean, onMic: () -> Unit, onMemory: () -> Unit, onSettings: () -> Unit) {
    val orb by AssistantCore.orb.collectAsState()
    val level by AssistantCore.level.collectAsState()
    val lang by AssistantCore.lang.collectAsState()
    var input by remember { mutableStateOf("") }
    val rain = when (orb) { Orb.THINKING -> 0.6f; Orb.LISTENING -> 0.35f; else -> 0.2f }

    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Ink, Forest)))) {
        CodeRain(rain, Modifier.fillMaxSize())
        val wide = maxWidth > 720.dp
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("PROMETHEUS", color = Mint, fontSize = 18.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { AssistantCore.toggleLang() }) { Text(if (lang == "hi") "हिन्दी" else "EN") }
                TextButton(onClick = onMemory) { Text("MEMORY") }
                TextButton(onClick = onSettings) { Text("SETTINGS") }
            }
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    OrbPanel(orb, level, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        ReplyPanel(Modifier.weight(1f))
                        LogPanel()
                    }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    OrbPanel(orb, level, Modifier.weight(1.1f).fillMaxWidth())
                    ReplyPanel(Modifier.weight(1f))
                    LogPanel()
                }
            }
            if (!hasMic) {
                Text("Microphone permission is needed for voice. Tap TALK to grant it, or type below.", color = Emerald, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("Type to Prometheus…") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { AssistantCore.submit(input); input = "" })
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { AssistantCore.submit(input); input = "" }) { Text("SEND") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onMic) { Text(if (orb == Orb.LISTENING) "STOP" else "TALK") }
            }
        }
    }
}

@Composable
private fun OrbPanel(orb: Orb, level: Float, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            OrbView(orb, level, Modifier.fillMaxHeight(0.92f).aspectRatio(1f).clickable { AssistantCore.micTap() })
        }
        val (label, col) = when (orb) {
            Orb.STANDBY -> "STANDBY" to Mint
            Orb.LISTENING -> "● LISTENING · MIC ACTIVE" to Emerald
            Orb.THINKING -> "PROCESSING…" to Cyan
            Orb.SPEAKING -> "SPEAKING" to Emerald
            Orb.ERROR -> "ERROR" to Danger
        }
        Text(label, color = col, fontSize = 13.sp, letterSpacing = 3.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun ColumnScope.ReplyPanel(modifier: Modifier) {
    val heard by AssistantCore.heard.collectAsState()
    val reply by AssistantCore.reply.collectAsState()
    val isErr by AssistantCore.replyIsError.collectAsState()
    val sources by AssistantCore.sources.collectAsState()
    val pending by AssistantCore.pending.collectAsState()
    val uri = LocalUriHandler.current
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        if (heard.isNotBlank()) Text("You: $heard", color = Mint.copy(alpha = 0.6f), fontSize = 13.sp)
        if (reply.isNotBlank()) {
            Text(reply, color = if (isErr) Danger else Mint, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
        }
        sources.forEach { s ->
            Text(s.title, color = Cyan, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp).clickable {
                try { uri.openUri(s.url) } catch (_: Exception) { AssistantCore.log("Couldn't open ${s.url}") }
            })
        }
        pending?.let { p ->
            Column(
                Modifier.padding(top = 10.dp).fillMaxWidth()
                    .border(1.dp, Emerald.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(12.dp)
            ) {
                Text("Approval needed: ${p.description}", color = Mint, fontSize = 14.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { AssistantCore.confirm(true) }) { Text("YES") }
                    OutlinedButton(onClick = { AssistantCore.confirm(false) }) { Text("NO") }
                }
            }
        }
    }
}

@Composable
private fun LogPanel() {
    val log by AssistantCore.log.collectAsState()
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text("SYSTEM LOG", color = Emerald.copy(alpha = 0.6f), fontSize = 10.sp, letterSpacing = 2.sp)
        log.takeLast(5).forEach {
            Text(it, color = Emerald.copy(alpha = 0.75f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
    }
}
