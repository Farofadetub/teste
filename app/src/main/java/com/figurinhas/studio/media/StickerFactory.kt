package com.figurinhas.studio.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlin.math.min
import kotlin.math.roundToInt

data class StickerRequest(
    val uri: Uri,
    val kind: MediaKind,
    val animated: Boolean,
    /** Imagem já processada (ex.: com fundo removido) para figurinha a partir de foto. */
    val image: Bitmap?,
    val transform: ImageTransform,
    val text: TextLayer?,
    val emojis: List<String>,
    val startMs: Long,
    val lengthMs: Long,
)

class StickerResult(val bytes: ByteArray, val preview: Bitmap)

object StickerFactory {
    const val MAX_FRAMES = 50
    const val MAX_FPS = 10
    const val MAX_LENGTH_MS = 8_000L

    fun build(context: Context, req: StickerRequest, onProgress: (String) -> Unit): StickerResult {
        if (!req.animated || req.kind == MediaKind.IMAGE) {
            val src = req.image ?: MediaLoader.loadImage(context, req.uri)
            val composed = StickerMaker.compose(src, req.transform, req.text)
            onProgress("Gerando figurinha…")
            val bytes = if (req.animated) {
                // Foto em pacote animado: animação de 2 quadros iguais.
                StickerMaker.encodeAnimated(listOf(composed), 1000, onProgress)
            } else {
                StickerMaker.encodeStatic(composed)
            }
            return StickerResult(bytes, composed)
        }

        val length = req.lengthMs.coerceIn(500L, MAX_LENGTH_MS)
        val count = min(MAX_FRAMES, ((length / 1000.0) * MAX_FPS).roundToInt()).coerceAtLeast(2)
        val frameMs = (length / count).toInt()
        val frames = ArrayList<Bitmap>(count)
        MediaLoader.extractFrames(context, req.uri, req.kind, req.startMs, length, count) { i, raw ->
            onProgress("Extraindo quadros ${i + 1}/$count…")
            frames += StickerMaker.compose(raw, req.transform, req.text)
            raw.recycle()
        }
        val bytes = StickerMaker.encodeAnimated(frames, frameMs, onProgress)
        val preview = frames.first()
        frames.drop(1).forEach { it.recycle() }
        return StickerResult(bytes, preview)
    }
}
