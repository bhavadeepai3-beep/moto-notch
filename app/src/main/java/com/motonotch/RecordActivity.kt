package com.motonotch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/** Invisible helper that asks Android for the permission, then starts the recorder service. */
class RecordActivity : ComponentActivity() {

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) startVoice()
            finish()
        }

    private val projection =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val data = r.data
            if (r.resultCode == RESULT_OK && data != null) {
                startForegroundService(
                    Intent(this, RecorderService::class.java)
                        .setAction(RecorderService.START_SCREEN)
                        .putExtra("code", r.resultCode)
                        .putExtra("data", data)
                )
            }
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getStringExtra("mode") == "voice") {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) {
                startVoice()
                finish()
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            projection.launch(mpm.createScreenCaptureIntent())
        }
    }

    private fun startVoice() {
        startForegroundService(Intent(this, RecorderService::class.java).setAction(RecorderService.START_VOICE))
    }
}
