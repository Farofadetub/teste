package com.figurinhas.studio.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** Regras do WhatsApp: 512x512, WebP; estática ≤100KB, animada ≤500KB; ícone 96x96 PNG ≤50KB. */
object StickerMaker {
    const val SIZE = 512
    const val STATIC_MAX_BYTES = 100 * 1024
    const val ANIMATED_MAX_BYTES = 500 * 1024
    const val TRAY_SIZE = 96
    const val TRAY_MAX_BYTES = 50 * 1024

    /** Desenha [src] centralizado num quadro 512x512 transparente, com legenda opcional. */
    fun compose(src: Bitmap, fill: Boolean, caption: String?): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val scale = if (fill) max(SIZE / sw, SIZE / sh) else min(SIZE / sw, SIZE / sh)
        val w = sw * scale
        val h = sh * scale
        val left = (SIZE - w) / 2f
        val top = (SIZE - h) / 2f
        canvas.drawBitmap(src, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
        if (!caption.isNullOrBlank()) drawCaption(canvas, caption.trim())
        return out
    }

    private fun drawCaption(canvas: Canvas, text: String) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = 72f
        }
        val maxWidth = SIZE - 40f
        while (fillPaint.measureText(text) > maxWidth && fillPaint.textSize > 24f) {
            fillPaint.textSize -= 2f
        }
        val strokePaint = Paint(fillPaint).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = fillPaint.textSize / 6f
            strokeJoin = Paint.Join.ROUND
        }
        val x = SIZE / 2f
        val y = SIZE - 28f - fillPaint.descent()
        canvas.drawText(text, x, y, strokePaint)
        canvas.drawText(text, x, y, fillPaint)
    }

    fun encodeWebp(bmp: Bitmap, quality: Int): ByteArray {
        val fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        return ByteArrayOutputStream().use { out ->
            bmp.compress(fmt, quality.coerceIn(1, 99), out)
            out.toByteArray()
        }
    }

    /** WebP estático, reduzindo a qualidade até caber em 100KB. */
    fun encodeStatic(bmp: Bitmap): ByteArray {
        for (q in intArrayOf(95, 88, 80, 70, 60, 50, 40, 30, 20, 10)) {
            val bytes = encodeWebp(bmp, q)
            if (bytes.size <= STATIC_MAX_BYTES) return bytes
        }
        error("Não foi possível reduzir a figurinha para 100KB.")
    }

    /**
     * WebP animado ≤500KB. Primeiro reduz a qualidade; se não bastar, descarta quadros
     * alternados (dobrando a duração de cada um).
     */
    fun encodeAnimated(frames: List<Bitmap>, frameMs: Int, onProgress: (String) -> Unit = {}): ByteArray {
        require(frames.isNotEmpty()) { "Nenhum quadro extraído." }
        var list = if (frames.size == 1) listOf(frames[0], frames[0]) else frames
        var duration = frameMs
        while (true) {
            for (q in intArrayOf(75, 60, 45, 32, 22, 14, 8)) {
                onProgress("Codificando ${list.size} quadros (qualidade $q)…")
                val encoded = list.map { AnimatedWebp.extractFrame(encodeWebp(it, q)) }
                val bytes = AnimatedWebp.mux(encoded, SIZE, SIZE, duration)
                if (bytes.size <= ANIMATED_MAX_BYTES) return bytes
            }
            if (list.size <= 2) error("Animação grande demais. Tente um trecho mais curto.")
            list = list.filterIndexed { i, _ -> i % 2 == 0 }
            duration *= 2
        }
    }

    fun makeTray(src: Bitmap): ByteArray {
        val tray = Bitmap.createBitmap(TRAY_SIZE, TRAY_SIZE, Bitmap.Config.ARGB_8888)
        Canvas(tray).drawBitmap(
            src, null, RectF(0f, 0f, TRAY_SIZE.toFloat(), TRAY_SIZE.toFloat()),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        val bytes = ByteArrayOutputStream().use { out ->
            tray.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        check(bytes.size <= TRAY_MAX_BYTES) { "Ícone do pacote maior que 50KB." }
        return bytes
    }

    /** Recorta as bordas transparentes (útil depois de remover o fundo). */
    fun trimTransparent(b: Bitmap, padding: Int = 8): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((px[row + x] ushr 24) > 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return b
        minX = max(0, minX - padding); minY = max(0, minY - padding)
        maxX = min(w - 1, maxX + padding); maxY = min(h - 1, maxY + padding)
        return Bitmap.createBitmap(b, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }
}
