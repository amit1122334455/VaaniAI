package com.vaani.assistant.accessibility

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Bundled offline OCR fallback using Google ML Kit Devanagari Text Recognition (recognizes both
 * Hindi/Devanagari AND English/Latin scripts with zero API cost and no Play Services wait).
 * Invoked only when the Accessibility tree is sparse (Compose/Flutter/Canvas/WebView screens).
 */
object OnDeviceOcrHelper {

    private val recognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    data class OcrElement(
        val text: String,
        val bounds: ActionSafetyNet.Bounds,
        val cxPct: Int,
        val cyPct: Int
    )

    suspend fun recognizeElements(
        bitmap: Bitmap,
        screenWidth: Int,
        screenHeight: Int,
        maxItems: Int = 40
    ): List<OcrElement> = runCatching {
        val sw = screenWidth.coerceAtLeast(1)
        val sh = screenHeight.coerceAtLeast(1)
        val scaleX = sw.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
        val scaleY = sh.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()

        val image = InputImage.fromBitmap(bitmap, 0)
        val result = suspendCancellableCoroutine<com.google.mlkit.vision.text.Text?> { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    if (cont.isActive) cont.resume(visionText)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        } ?: return emptyList()

        val items = mutableListOf<OcrElement>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val txt = line.text.trim()
                val box = line.boundingBox ?: continue
                if (txt.isEmpty() || box.width() < 8 || box.height() < 8) continue
                val mapped = ActionSafetyNet.Bounds(
                    left = (box.left * scaleX).toInt().coerceIn(0, sw),
                    top = (box.top * scaleY).toInt().coerceIn(0, sh),
                    right = (box.right * scaleX).toInt().coerceIn(0, sw),
                    bottom = (box.bottom * scaleY).toInt().coerceIn(0, sh)
                )
                if (!mapped.isValid()) continue
                val cxPct = ((mapped.centerX.toFloat() / sw) * 100f).toInt().coerceIn(1, 99)
                val cyPct = ((mapped.centerY.toFloat() / sh) * 100f).toInt().coerceIn(1, 99)
                items.add(OcrElement(txt.take(64), mapped, cxPct, cyPct))
                if (items.size >= maxItems) return@runCatching items
            }
        }
        items
    }.getOrDefault(emptyList())

    fun toJsonArray(elements: List<OcrElement>): JSONArray {
        val arr = JSONArray()
        for ((idx, el) in elements.withIndex()) {
            arr.put(
                JSONObject()
                    .put("ocr_id", idx + 1)
                    .put("text", el.text)
                    .put("cx_pct", el.cxPct)
                    .put("cy_pct", el.cyPct)
                    .put("bounds", el.bounds.toJsonArray())
                    .put("source", "ocr")
            )
        }
        return arr
    }
}
