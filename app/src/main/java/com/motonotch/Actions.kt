package com.motonotch

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent
import androidx.core.content.ContextCompat

enum class Gesture(val label: String) {
    SINGLE("Single tap"),
    DOUBLE("Double tap"),
    TRIPLE("Triple tap"),
    LONG("Long press"),
    SWIPE_LEFT("Swipe left"),
    SWIPE_RIGHT("Swipe right")
}

enum class ActionType(val label: String, val needsParam: Boolean = false) {
    NONE("Unassigned"),
    MEDIA_PLAY_PAUSE("Media: play / pause"),
    MEDIA_NEXT("Media: next"),
    MEDIA_PREV("Media: previous"),
    MUSIC_PILL("Show music controls"),
    OPEN_APP("Open app", true),
    CALL_CONTACT("Call contact", true),
    MESSAGE_CONTACT("Message contact", true),
    CALCULATOR("Calculator"),
    NOTES("Quick notes"),
    QR_SCAN("QR scanner"),
    CLIPBOARD("Clipboard history"),
    SCREEN_RECORD("Screen recorder (start / stop)"),
    VOICE_RECORD("Voice recorder (start / stop)"),
    TIMER_TILES("Timer tiles"),
    BATTERY("Show battery"),
    AI_CHAT("AI chat")
}

data class Action(val type: ActionType, val param: String = "", val name: String = "") {
    fun encode(): String = listOf(type.name, param, name).joinToString("\u001F")
    fun describe(): String = if (name.isNotBlank()) "${type.label}: $name" else type.label

    companion object {
        fun decode(s: String?): Action {
            if (s == null) return Action(ActionType.NONE)
            val p = s.split("\u001F")
            val t = ActionType.values().firstOrNull { it.name == p[0] } ?: ActionType.NONE
            return Action(t, p.getOrElse(1) { "" }, p.getOrElse(2) { "" })
        }
    }
}

object ActionRunner {
    fun run(s: NotchService, a: Action) {
        when (a.type) {
            ActionType.NONE -> Unit
            ActionType.MEDIA_PLAY_PAUSE -> mediaKey(s, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            ActionType.MEDIA_NEXT -> mediaKey(s, KeyEvent.KEYCODE_MEDIA_NEXT)
            ActionType.MEDIA_PREV -> mediaKey(s, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            ActionType.MUSIC_PILL -> s.showMusic()
            ActionType.OPEN_APP -> {
                val i = s.packageManager.getLaunchIntentForPackage(a.param)
                if (i != null) s.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            ActionType.CALL_CONTACT -> {
                val granted = ContextCompat.checkSelfPermission(s, Manifest.permission.CALL_PHONE) ==
                    PackageManager.PERMISSION_GRANTED
                val act = if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL
                s.startActivity(
                    Intent(act, Uri.parse("tel:" + Uri.encode(a.param))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            ActionType.MESSAGE_CONTACT ->
                s.startActivity(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(a.param)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            ActionType.CALCULATOR -> popup(s, "calculator")
            ActionType.NOTES -> popup(s, "notes")
            ActionType.CLIPBOARD -> popup(s, "clipboard")
            ActionType.QR_SCAN -> s.startActivity(
                Intent(s, QrActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            ActionType.SCREEN_RECORD -> toggleRecord(s, "screen")
            ActionType.VOICE_RECORD -> toggleRecord(s, "voice")
            ActionType.TIMER_TILES -> s.showTimerTiles()
            ActionType.BATTERY -> s.showBattery()
            ActionType.AI_CHAT -> s.startActivity(
                Intent(s, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun mediaKey(c: Context, code: Int) {
        val am = c.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun popup(c: Context, kind: String) {
        c.startActivity(
            Intent(c, PopupActivity::class.java).putExtra("kind", kind).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun toggleRecord(c: Context, mode: String) {
        if (RecorderService.active != null) {
            c.startService(Intent(c, RecorderService::class.java).setAction(RecorderService.STOP))
        } else {
            c.startActivity(
                Intent(c, RecordActivity::class.java).putExtra("mode", mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
