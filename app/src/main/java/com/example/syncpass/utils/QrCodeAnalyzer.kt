package com.example.syncpass.utils

import android.annotation.SuppressLint
import android.util.Log
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage

class QrCodeAnalyzer(
    private val onQrDetected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val scanner = BarcodeScanning.getClient()

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    for (barcode in barcodes) {
                        barcode.rawValue?.let { qrValue ->
                            Log.d("QR_RESULT", "¡QR Detectado!: $qrValue")
                            onQrDetected(qrValue)
                        }
                    }
                }
                .addOnFailureListener { e ->
                    Log.e("QR_RESULT", "Error al leer QR: ${e.message}")
                }
                .addOnCompleteListener {
                    // ESTO ES VITAL: Cerrar la imagen para que CameraX envíe la siguiente
                    imageProxy.close()
                }
        } else {
            Log.d("QR_RESULT", "La imagen de la cámara está vacía (mediaImage == null)")
            imageProxy.close()
        }
    }
}