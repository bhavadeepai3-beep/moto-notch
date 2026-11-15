package com.motonotch

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** A small floating card for the calculator, quick notes and clipboard history. */
class PopupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra("kind") ?: "calculator"
        val theme = Prefs(this).theme
        setContent {
            MotoTheme(theme) {
                Box(
                    Modifier.fillMaxSize().clickable(
                        indication = null, interactionSource = remember { MutableInteractionSource() }
                    ) { finish() },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                        tonalElevation = 6.dp,
                        modifier = Modifier.padding(20.dp).widthIn(max = 380.dp).clickable(
                            indication = null, interactionSource = remember { MutableInteractionSource() }
                        ) {}
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            when (kind) {
                                "notes" -> NotesCard { finish() }
                                "clipboard" -> ClipboardCard { finish() }
                                else -> CalculatorCard { finish() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalculatorCard(onClose: () -> Unit) {
    var expr by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val rows = listOf(
        listOf("7", "8", "9", "÷"),
        listOf("4", "5", "6", "×"),
        listOf("1", "2", "3", "-"),
        listOf("0", ".", "(", "+"),
        listOf(")", "C", "⌫", "=")
    )
    Text(expr.ifEmpty { "0" }, fontSize = 28.sp, modifier = Modifier.fillMaxWidth())
    Text(result, fontSize = 18.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
    rows.forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { k ->
                OutlinedButton(
                    onClick = {
                        when (k) {
                            "C" -> { expr = ""; result = "" }
                            "⌫" -> expr = expr.dropLast(1)
                            "=" -> result = try { Calc.format(Calc.eval(expr)) } catch (e: Exception) { "Error" }
                            else -> expr += k
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(k) }
            }
        }
    }
    OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Close") }
}

@Composable
private fun NotesCard(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val file = remember { File(ctx.filesDir, "notes.txt") }
    var text by remember { mutableStateOf(if (file.exists()) file.readText() else "") }
    Text("Quick notes", fontSize = 18.sp)
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; file.writeText(it) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(vertical = 8.dp)
    )
    Text("Saved on this phone as you type.", fontSize = 12.sp)
    Button(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Done") }
}

@Composable
private fun ClipboardCard(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(ClipStore.list(ctx)) }
    Text("Clipboard history (last ${ClipStore.MAX_ITEMS})", fontSize = 18.sp)
    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        if (items.isEmpty()) Text("Nothing saved yet.")
        items.forEach { item ->
            Card(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable {
                    val cm = ctx.getSystemService(ClipboardManager::class.java)
                    if (!item.image) cm.setPrimaryClip(ClipData.newPlainText("moto", String(item.data)))
                    onClose()
                }
            ) {
                Column(Modifier.padding(12.dp)) {
                    if (item.image) {
                        val bmp = remember(item) { BitmapFactory.decodeByteArray(item.data, 0, item.data.size) }
                        if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = "Copied image", modifier = Modifier.heightIn(max = 160.dp))
                        else Text("[image]")
                    } else {
                        Text(String(item.data).take(300))
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { ClipStore.clear(ctx); items = emptyList() }, modifier = Modifier.weight(1f)) { Text("Clear all") }
        Button(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Close") }
    }
}
