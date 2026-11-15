package com.motonotch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** AI chat. Conversations live only in memory and vanish when this screen closes. */
class ChatActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        setContent {
            MotoTheme(prefs.theme) {
                Surface(Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    val messages = remember { mutableStateListOf<Msg>() }
                    var provider by remember { mutableStateOf(prefs.aiProvider) }
                    var input by remember { mutableStateOf("") }
                    var busy by remember { mutableStateOf(false) }
                    var error by remember { mutableStateOf<String?>(null) }

                    Column(Modifier.safeDrawingPadding().padding(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiClient.PROVIDERS.forEachIndexed { i, name ->
                                FilterChip(
                                    selected = provider == i,
                                    onClick = { provider = i; prefs.aiProvider = i },
                                    label = { Text(name) }
                                )
                            }
                        }
                        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                            items(messages.toList()) { m ->
                                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(if (m.role == "user") "You" else AiClient.PROVIDERS[provider])
                                        Text(m.text)
                                    }
                                }
                            }
                        }
                        error?.let { Text(it, Modifier.padding(bottom = 8.dp)) }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Message") }
                        )
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !busy && input.isNotBlank(),
                                onClick = {
                                    val text = input.trim()
                                    input = ""
                                    error = null
                                    messages.add(Msg("user", text))
                                    busy = true
                                    scope.launch {
                                        try {
                                            val reply = AiClient.chat(this@ChatActivity, provider, messages.toList())
                                            messages.add(Msg("assistant", reply))
                                        } catch (e: Exception) {
                                            error = e.message ?: "Request failed"
                                        }
                                        busy = false
                                    }
                                }
                            ) { Text(if (busy) "Thinking..." else "Send") }
                            OutlinedButton(onClick = { finish() }) { Text("Close") }
                        }
                    }
                }
            }
        }
    }
}
