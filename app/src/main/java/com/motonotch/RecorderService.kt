package com.motonotch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Records the screen (no audio) or the microphone. Files stay in this app's own folders. */
class RecorderService : Service() {

    companion object {
        const val START_SCREEN = "start_screen"
        const val START_VOICE = "start_voice"
        const val STOP = "stop"
        @Volatile var active: String? = null
    }

    private var recorder: MediaRecorder? = null
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var out: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START_SCREEN -> startScreen(intent)
            START_VOICE -> startVoice()
            else -> stopRec()
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun notif(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("rec", "Recording", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, RecorderService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "rec")
            .setContentTitle("Moto notch")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .addAction(Notification.Action.Builder(0, "Stop", stop).build())
            .setOngoing(true)
            .build()
    }

    private fun newFile(prefix: String, ext: String, dirType: String): File {
        val dir = getExternalFilesDir(dirType) ?: filesDir
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(dir, "${prefix}_$stamp.$ext")
    }

    @Suppress("DEPRECATION")
    private fun startScreen(i: Intent) {
        try {
            startForeground(1, notif("Recording screen"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            val code = i.getIntExtra("code", 0)
            val data = i.getParcelableExtra<Intent>("data")
            if (data == null) { stopRec(); return }
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val p = mpm.getMediaProjection(code, data)
            projection = p
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopRec() }
            }, Handler(Looper.getMainLooper()))

            val dm = resources.displayMetrics
            val w = dm.widthPixels and 1.inv()
            val h = dm.heightPixels and 1.inv()
            val f = newFile("screen", "mp4", Environment.DIRECTORY_MOVIES)
            val r = MediaRecorder(this)
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            r.setVideoSize(w, h)
            r.setVideoFrameRate(30)
            r.setVideoEncodingBitRate(8_000_000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            recorder = r
            display = p.createVirtualDisplay(
                "moto-notch", w, h, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
            )
            r.start()
            out = f
            active = "screen"
        } catch (e: Exception) {
            Toast.makeText(this, "Screen recording failed: ${e.message}", Toast.LENGTH_LONG).show()
            active = null
            stopRec()
        }
    }

    private fun startVoice() {
        try {
            startForeground(1, notif("Recording audio"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            val f = newFile("voice", "m4a", Environment.DIRECTORY_MUSIC)
            val r = MediaRecorder(this)
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            out = f
            active = "voice"
        } catch (e: Exception) {
            Toast.makeText(this, "Voice recording failed: ${e.message}", Toast.LENGTH_LONG).show()
            active = null
            stopRec()
        }
    }

    private fun stopRec() {
        val wasActive = active != null
        active = null
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        display?.release()
        display = null
        val p = projection
        projection = null
        p?.stop()
        if (wasActive) {
            Toast.makeText(this, "Saved: ${out?.name}", Toast.LENGTH_LONG).show()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (active != null) stopRec()
        super.onDestroy()
    }
}
