package com.figurinhas.studio.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Regras do WhatsApp: 512x512, WebP; estática ≤100KB, animada ≤500KB; ícone 96x96 PNG ≤50KB. */
object StickerMaker {
    const val SIZE = 512
    const val STATIC_MAX_BYTES = 100 * 1024
    const val ANIMATED_MAX_BYTES = 500 * 1024
    const val TRAY_SIZE = 96
    const val TRAY_MAX_BYTES = 50 * 1024

    /** Gera o quadro 512x512 final (mesmo desenho usado na pré-visualização). */
    fun compose(src: Bitmap, transform: ImageTransform, text: TextLayer?): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        render(Canvas(out), src, transform, text)
        return out
    }

    /** Desenha imagem + texto num canvas no espaço 512x512. */
    fun render(canvas: Canvas, src: Bitmap, t: ImageTransform, text: TextLayer?) {
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val s = min(SIZE / sw, SIZE / sh) * t.scale
        canvas.save()
        canvas.translate(SIZE / 2f + t.offsetX, SIZE / 2f + t.offsetY)
        canvas.rotate(t.rotation)
        canvas.scale(s, s)
        canvas.drawBitmap(src, -sw / 2f, -sh / 2f, bitmapPaint)
        canvas.restore()
        if (text != null && text.text.isNotBlank()) drawText(canvas, text)
    }

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    private fun fillPaint(layer: TextLayer) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = layer.color
        typeface = StickerFonts.get(layer.font)
        textAlign = Paint.Align.CENTER
        textSize = layer.size
    }

    private fun lines(layer: TextLayer) = layer.text.trimEnd().split('\n')

    /** Largura e altura do bloco de texto (sem rotação). */
    fun textSize(layer: TextLayer): Pair<Float, Float> {
        val p = fillPaint(layer)
        val ls = lines(layer)
        return (ls.maxOfOrNull { p.measureText(it) } ?: 0f) to ls.size * layer.size * 1.15f
    }

    /** O ponto (x, y) no espaço 512 toca o texto? */
    fun hitText(layer: TextLayer, x: Float, y: Float, slop: Float = 28f): Boolean {
        if (layer.text.isBlank()) return false
        val (w, h) = textSize(layer)
        val dx = x - layer.x
        val dy = y - layer.y
        val r = Math.toRadians(layer.rotation.toDouble())
        val lx = dx * cos(r) + dy * sin(r)
        val ly = -dx * sin(r) + dy * cos(r)
        return abs(lx) <= w / 2 + slop && abs(ly) <= h / 2 + slop
    }

    private fun drawText(canvas: Canvas, layer: TextLayer) {
        val fill = fillPaint(layer)
        val stroke = layer.outline?.let {
            Paint(fill).apply {
                color = it
                style = Paint.Style.STROKE
                strokeWidth = layer.size / 6f
                strokeJoin = Paint.Join.ROUND
            }
        }
        val ls = lines(layer)
        val lineH = layer.size * 1.15f
        val top = -ls.size * lineH / 2f
        canvas.save()
        canvas.translate(layer.x, layer.y)
        canvas.rotate(layer.rotation)
        ls.forEachIndexed { i, line ->
            // linha de base: centraliza verticalmente cada linha na sua faixa
            val base = top + i * lineH + lineH / 2f - (fill.ascent() + fill.descent()) / 2f
            stroke?.let { canvas.drawText(line, 0f, base, it) }
            canvas.drawText(line, 0f, base, fill)
        }
        canvas.restore()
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
