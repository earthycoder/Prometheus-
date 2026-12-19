package com.sagar.prometheus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sagar.prometheus.data.AppDb
import com.sagar.prometheus.data.MemoryItem
import kotlinx.coroutines.launch

private val CATS = listOf("important", "preference", "project", "task", "knowledge")

@Composable
fun MemoryScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val memFlow = remember { dao.memoryFlow() }
    val chatFlow = remember { dao.chatFlow() }
    val mem by memFlow.collectAsState(initial = emptyList())
    val chats by chatFlow.collectAsState(initial = emptyList())
    var filter by remember { mutableStateOf("all") }
    var note by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("important") }
    var confirm by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ BACK") }
            Text("MEMORY  (stored only on this device)", color = Mint, fontSize = 14.sp, letterSpacing = 2.sp)
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            (listOf("all") + CATS + "conversations").forEach { f ->
                TextButton(onClick = { filter = f }) {
                    Text(f.uppercase() + if (f == filter) " •" else "", fontSize = 12.sp)
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (filter == "conversations") {
                items(chats, key = { "c${it.id}" }) { c ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.role.uppercase(), color = Emerald, fontSize = 10.sp)
                            Text(c.text, fontSize = 14.sp)
                        }
                        TextButton(onClick = { scope.launch { dao.deleteChat(c.id) } }) { Text("DELETE") }
                    }
                }
            } else {
                val shown = if (filter == "all") mem else mem.filter { it.category == filter }
                items(shown, key = { "m${it.id}" }) { m ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.category.uppercase(), color = Emerald, fontSize = 10.sp)
                            Text(m.content, fontSize = 14.sp)
                        }
                        TextButton(onClick = { scope.launch { dao.deleteMemory(m.id) } }) { Text("DELETE") }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            CATS.forEach { c -> TextButton(onClick = { cat = c }) { Text(c.uppercase() + if (c == cat) " •" else "", fontSize = 11.sp) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(note, { note = it }, Modifier.weight(1f), placeholder = { Text("Add a note manually") }, singleLine = true)
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                if (note.isNotBlank()) { scope.launch { dao.addMemory(MemoryItem(category = cat, content = note.trim())) }; note = "" }
            }) { Text("SAVE") }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { confirm = "mem" }) { Text("CLEAR ALL MEMORY") }
            OutlinedButton(onClick = { confirm = "chat" }) { Text("CLEAR CONVERSATIONS") }
        }
    }

    confirm?.let { which ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Are you sure?") },
            text = { Text(if (which == "mem") "This permanently deletes all stored memory." else "This permanently deletes all stored conversations.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { if (which == "mem") dao.clearMemory() else dao.clearChat() }
                    confirm = null
                }) { Text("DELETE") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("CANCEL") } }
        )
    }
}
