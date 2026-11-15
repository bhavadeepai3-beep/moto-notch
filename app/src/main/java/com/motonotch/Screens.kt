package com.motonotch

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

// ---------- helpers ----------

data class AppInfo(val label: String, val pkg: String)

fun launchableApps(c: Context): List<AppInfo> {
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val pm = c.packageManager
    return pm.queryIntentActivities(i, 0)
        .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

fun isA11yEnabled(c: Context): Boolean {
    val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val cn = ComponentName(c, NotchService::class.java)
    return s.contains(cn.flattenToString()) || s.contains(cn.flattenToShortString())
}

fun isListenerEnabled(c: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

fun hasPermission(c: Context, p: String): Boolean =
    ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

@Composable
private fun Header(title: String, onBack: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
        if (onBack != null) TextButton(onClick = onBack) { Text("< Back") }
        Text(title, fontSize = 22.sp)
    }
}

// ---------- Home ----------

@Composable
fun HomeScreen(modifier: Modifier, tick: Int, go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val a11y = remember(tick) { isA11yEnabled(ctx) }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("Moto notch", null)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (a11y) "Notch zone: ON" else "Notch zone: OFF (accessibility service not enabled)")
                Text(if (prefs.internetEnabled) "Internet: ON (AI chat can connect)" else "Internet: OFF (nothing leaves this phone)")
                if (!a11y) {
                    Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Enable in accessibility settings")
                    }
                }
            }
        }
        listOf(
            Screen.GESTURES to "Gestures and actions",
            Screen.CALIBRATION to "Notch zone calibration",
            Screen.PRIVACY to "Permissions and privacy",
            Screen.APPEARANCE to "Appearance and theme"
        ).forEach { (s, label) ->
            Button(onClick = { go(s) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        }
    }
}

// ---------- Gestures ----------

@Composable
fun GesturesScreen(modifier: Modifier, prefs: Prefs, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf<Gesture?>(null) }
    var appPick by remember { mutableStateOf<Gesture?>(null) }
    var pendingContact by remember { mutableStateOf<Pair<Gesture, ActionType>?>(null) }

    val contactLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val p = pendingContact
        val uri = res.data?.data
        if (p != null && uri != null && res.resultCode == Activity.RESULT_OK) {
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                ),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val number = c.getString(0) ?: ""
                    val name = c.getString(1) ?: number
                    prefs.setAction(p.first, Action(p.second, number, name))
                }
            }
            refresh++
        }
        pendingContact = null
    }

    val current = remember(refresh) { Gesture.values().map { it to prefs.action(it) } }

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header("Gestures and actions", onBack)
        Text("Each gesture does one action. All start unassigned.", fontSize = 13.sp)
        current.forEach { (g, a) ->
            Card(Modifier.fillMaxWidth().clickable { choosing = g }) {
                Column(Modifier.padding(16.dp)) {
                    Text(g.label, fontSize = 16.sp)
                    Text(a.describe(), fontSize = 13.sp)
                }
            }
        }
    }

    choosing?.let { g ->
        AlertDialog(
            onDismissRequest = { choosing = null },
            title = { Text(g.label) },
            text = {
                LazyColumn {
                    items(ActionType.values().toList()) { t ->
                        Text(
                            t.label,
                            modifier = Modifier.fillMaxWidth().clickable {
                                choosing = null
                                when (t) {
                                    ActionType.OPEN_APP -> appPick = g
                                    ActionType.CALL_CONTACT, ActionType.MESSAGE_CONTACT -> {
                                        pendingContact = g to t
                                        contactLauncher.launch(
                                            Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                                        )
                                    }
                                    else -> {
                                        prefs.setAction(g, Action(t))
                                        refresh++
                                    }
                                }
                            }.padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = null }) { Text("Cancel") } }
        )
    }

    appPick?.let { g ->
        val apps = remember { launchableApps(ctx) }
        AlertDialog(
            onDismissRequest = { appPick = null },
            title = { Text("Open which app?") },
            text = {
                LazyColumn {
                    items(apps) { app ->
                        Text(
                            app.label,
                            modifier = Modifier.fillMaxWidth().clickable {
                                prefs.setAction(g, Action(ActionType.OPEN_APP, app.pkg, app.label))
                                appPick = null
                                refresh++
                            }.padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { appPick = null }) { Text("Cancel") } }
        )
    }
}

// ---------- Calibration ----------

@Composable
fun CalibrationScreen(modifier: Modifier, prefs: Prefs, onBack: () -> Unit) {
    var w by remember { mutableIntStateOf(prefs.widthAdj) }
    var h by remember { mutableIntStateOf(prefs.heightAdj) }
    var x by remember { mutableIntStateOf(prefs.xOff) }
    var y by remember { mutableIntStateOf(prefs.yOff) }
    var outline by remember { mutableStateOf(prefs.showOutline) }

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header("Notch zone calibration", onBack)
        Text("The app finds your camera cutout automatically. Turn on the red outline, then adjust.", fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = outline, onCheckedChange = { outline = it; prefs.showOutline = it })
            Text("  Show red outline", fontSize = 15.sp)
        }
        Text("Width adjust: $w dp")
        Slider(value = w.toFloat(), onValueChange = { w = it.toInt(); prefs.widthAdj = w }, valueRange = -40f..200f)
        Text("Height adjust: $h dp")
        Slider(value = h.toFloat(), onValueChange = { h = it.toInt(); prefs.heightAdj = h }, valueRange = -20f..80f)
        Text("Move left / right: $x dp")
        Slider(value = x.toFloat(), onValueChange = { x = it.toInt(); prefs.xOff = x }, valueRange = -200f..200f)
        Text("Move up / down: $y dp")
        Slider(value = y.toFloat(), onValueChange = { y = it.toInt(); prefs.yOff = y }, valueRange = -20f..60f)
        OutlinedButton(onClick = {
            prefs.resetZone(); w = 0; h = 0; x = 0; y = 0
        }) { Text("Reset to auto-detected") }
    }
}

// ---------- Privacy ----------

@Composable
fun PrivacyScreen(modifier: Modifier, prefs: Prefs, tick: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var internet by remember { mutableStateOf(prefs.internetEnabled) }
    val a11y = remember(tick) { isA11yEnabled(ctx) }
    val listener = remember(tick) { isListenerEnabled(ctx) }
    var camera by remember(tick) { mutableStateOf(hasPermission(ctx, Manifest.permission.CAMERA)) }
    var mic by remember(tick) { mutableStateOf(hasPermission(ctx, Manifest.permission.RECORD_AUDIO)) }
    var call by remember(tick) { mutableStateOf(hasPermission(ctx, Manifest.permission.CALL_PHONE)) }
    var provider by remember { mutableStateOf(prefs.aiProvider) }
    var showBlock by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(prefs.blocked) }

    val camL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camera = it }
    val micL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = it }
    val callL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { call = it }

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Header("Permissions and privacy", onBack)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = internet, onCheckedChange = { internet = it; prefs.internetEnabled = it })
                    Text("  Internet for AI chat", fontSize = 16.sp)
                }
                Text(
                    if (internet) "ON: AI chat sends your messages to the provider you pick."
                    else "OFF: the app makes no network calls at all.",
                    fontSize = 13.sp
                )
                Text(
                    "This is a switch inside the app. Android still lists the internet permission; for a hard block also use your phone's per-app data setting or a firewall.",
                    fontSize = 12.sp
                )
            }
        }

        PermRow("Accessibility service (notch zone)", a11y, "Open") {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        PermRow("Notification access (music pill)", listener, "Open") {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        PermRow("Camera (QR scanner)", camera, "Grant") { camL.launch(Manifest.permission.CAMERA) }
        PermRow("Microphone (voice recorder)", mic, "Grant") { micL.launch(Manifest.permission.RECORD_AUDIO) }
        PermRow("Phone calls (call contact)", call, "Grant") { callL.launch(Manifest.permission.CALL_PHONE) }
        PermRow("All-apps visibility (open any app, block list)", true, "") {}

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("AI keys", fontSize = 16.sp)
                Text("Keys are encrypted on this phone. No chat history is saved.", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiClient.PROVIDERS.forEachIndexed { i, n ->
                        FilterChip(selected = provider == i, onClick = { provider = i; prefs.aiProvider = i }, label = { Text(n) })
                    }
                }
                var keyText by remember(provider) { mutableStateOf("") }
                var model by remember(provider) { mutableStateOf(prefs.model(provider)) }
                Text(if (prefs.hasKey(provider)) "A key is saved for ${AiClient.PROVIDERS[provider]}." else "No key saved.", fontSize = 13.sp)
                OutlinedTextField(
                    value = keyText, onValueChange = { keyText = it },
                    label = { Text("API key") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = model, onValueChange = { model = it },
                    label = { Text("Model name") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (keyText.isNotBlank()) prefs.setKey(provider, keyText)
                        prefs.setModel(provider, model)
                        keyText = ""
                    }) { Text("Save") }
                    OutlinedButton(onClick = { prefs.setKey(provider, ""); keyText = "" }) { Text("Delete key") }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Disabled apps: ${blocked.size}", fontSize = 16.sp)
                Text("The notch zone is switched off while these apps are on screen.", fontSize = 12.sp)
                OutlinedButton(onClick = { showBlock = true }) { Text("Choose apps") }
                OutlinedButton(onClick = { ClipStore.clear(ctx) }) { Text("Delete clipboard history") }
            }
        }
    }

    if (showBlock) {
        val apps = remember { launchableApps(ctx) }
        AlertDialog(
            onDismissRequest = { showBlock = false },
            title = { Text("Disable notch zone in") },
            text = {
                LazyColumn {
                    items(apps) { app ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                blocked = if (app.pkg in blocked) blocked - app.pkg else blocked + app.pkg
                                prefs.blocked = blocked
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = app.pkg in blocked, onCheckedChange = null)
                            Text(app.label, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBlock = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun PermRow(label: String, ok: Boolean, action: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 15.sp)
                Text(if (ok) "Allowed" else "Not allowed", fontSize = 12.sp)
            }
            if (!ok && action.isNotEmpty()) TextButton(onClick = onClick) { Text(action) }
        }
    }
}

// ---------- Appearance ----------

@Composable
fun AppearanceScreen(modifier: Modifier, prefs: Prefs, onTheme: (Int) -> Unit, onBack: () -> Unit) {
    var mode by remember { mutableIntStateOf(prefs.theme) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header("Appearance and theme", onBack)
        listOf(0 to "Follow system", 1 to "Light", 2 to "Dark").forEach { (v, label) ->
            Row(
                Modifier.fillMaxWidth().clickable { mode = v; prefs.theme = v; onTheme(v) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = mode == v, onClick = { mode = v; prefs.theme = v; onTheme(v) })
                Text(label)
            }
        }
    }
}
