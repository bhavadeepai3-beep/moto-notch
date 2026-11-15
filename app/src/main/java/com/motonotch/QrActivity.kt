package com.motonotch

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/** Scans QR codes and barcodes on the phone. Nothing is sent anywhere. */
class QrActivity : ComponentActivity() {
    private var granted by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) permission.launch(Manifest.permission.CAMERA)
        val theme = Prefs(this).theme
        setContent {
            MotoTheme(theme) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                        var result by remember { mutableStateOf<String?>(null) }
                        val ctx = LocalContext.current
                        if (!granted) {
                            Text("Camera permission is needed to scan.")
                        } else if (result == null) {
                            Text("Point the camera at a QR code or barcode.", Modifier.padding(bottom = 8.dp))
                            CameraPreview(Modifier.weight(1f).fillMaxWidth()) { result = it }
                        } else {
                            Text(result ?: "", Modifier.weight(1f))
                            val isUrl = (result ?: "").startsWith("http://") || (result ?: "").startsWith("https://")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    ctx.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("qr", result))
                                }) { Text("Copy") }
                                if (isUrl) {
                                    OutlinedButton(onClick = {
                                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result)))
                                    }) { Text("Open link") }
                                }
                                OutlinedButton(onClick = { result = null }) { Text("Scan again") }
                            }
                        }
                        Button(onClick = { finish() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Close") }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun CameraPreview(modifier: Modifier, onResult: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    AndroidView(
        modifier = modifier,
        factory = { c ->
            val view = PreviewView(c)
            val future = ProcessCameraProvider.getInstance(c)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val scanner = BarcodeScanning.getClient()
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    val img = proxy.image
                    if (img == null) {
                        proxy.close()
                    } else {
                        val input = InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees)
                        scanner.process(input)
                            .addOnSuccessListener { codes ->
                                codes.firstOrNull()?.rawValue?.let { onResult(it) }
                            }
                            .addOnCompleteListener { proxy.close() }
                    }
                }
                provider.unbindAll()
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }, ContextCompat.getMainExecutor(ctx))
            view
        }
    )
}
