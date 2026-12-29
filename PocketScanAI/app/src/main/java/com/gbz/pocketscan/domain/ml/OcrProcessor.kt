package com.gbz.pocketscan.domain.ml

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * On-device OCR using the bundled ML Kit Latin text recognition model (works fully offline,
 * no model download required).
 */
class OcrProcessor {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /**
     * Returns the recognised text. Blocks are separated by a blank line (paragraph preservation)
     * and the original line breaks inside each block are kept.
     */
    suspend fun recognize(bitmap: Bitmap): String {
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        return result.textBlocks
            .map { block -> block.lines.joinToString("\n") { it.text } }
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
            .trim()
    }

    fun close() {
        recognizer.close()
    }
}
