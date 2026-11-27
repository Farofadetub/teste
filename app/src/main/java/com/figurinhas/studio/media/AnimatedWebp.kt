package com.figurinhas.studio.media

import java.io.ByteArrayOutputStream

/**
 * Monta um WebP animado (RIFF/VP8X/ANIM/ANMF) a partir de quadros WebP estáticos
 * gerados pelo próprio Android (Bitmap.compress). Não depende de bibliotecas nativas.
 */
object AnimatedWebp {

    /** Chunks de imagem (ALPH + VP8, ou VP8L) já serializados, prontos para ir dentro de um ANMF. */
    class Frame(val data: ByteArray, val hasAlpha: Boolean)

    fun extractFrame(webp: ByteArray): Frame {
        require(webp.size >= 20 && ascii(webp, 0) == "RIFF" && ascii(webp, 8) == "WEBP") { "WebP inválido" }
        val out = ByteArrayOutputStream()
        var alpha = false
        var pos = 12
        while (pos + 8 <= webp.size) {
            val fourcc = ascii(webp, pos)
            val size = le32(webp, pos + 4)
            val payloadEnd = minOf(pos + 8 + size, webp.size)
            when (fourcc) {
                "ALPH", "VP8 ", "VP8L" -> {
                    if (fourcc != "VP8 ") alpha = true
                    writeChunk(out, fourcc, webp, pos + 8, payloadEnd - (pos + 8))
                }
            }
            pos += 8 + size + (size and 1)
        }
        return Frame(out.toByteArray(), alpha)
    }

    fun mux(frames: List<Frame>, width: Int, height: Int, frameMs: Int, loopCount: Int = 0): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("WEBP".toByteArray(Charsets.US_ASCII))

        val hasAlpha = frames.any { it.hasAlpha }
        val vp8x = ByteArray(10)
        vp8x[0] = (0x02 or (if (hasAlpha) 0x10 else 0)).toByte() // animação + alfa
        put24(vp8x, 4, width - 1)
        put24(vp8x, 7, height - 1)
        writeChunk(body, "VP8X", vp8x, 0, vp8x.size)

        val anim = ByteArray(6) // cor de fundo transparente (4 bytes) + loop (2 bytes)
        anim[4] = (loopCount and 0xFF).toByte()
        anim[5] = ((loopCount shr 8) and 0xFF).toByte()
        writeChunk(body, "ANIM", anim, 0, anim.size)

        val duration = frameMs.coerceIn(8, 0xFFFFFF)
        for (f in frames) {
            val payload = ByteArray(16 + f.data.size)
            put24(payload, 0, 0)          // X / 2
            put24(payload, 3, 0)          // Y / 2
            put24(payload, 6, width - 1)
            put24(payload, 9, height - 1)
            put24(payload, 12, duration)
            payload[15] = 0x02            // sem blending, sem dispose: cada quadro substitui o anterior
            System.arraycopy(f.data, 0, payload, 16, f.data.size)
            writeChunk(body, "ANMF", payload, 0, payload.size)
        }

        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream(bodyBytes.size + 8)
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(le32Bytes(bodyBytes.size))
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, fourcc: String, src: ByteArray, off: Int, len: Int) {
        out.write(fourcc.toByteArray(Charsets.US_ASCII))
        out.write(le32Bytes(len))
        out.write(src, off, len)
        if (len and 1 == 1) out.write(0)
    }

    private fun ascii(b: ByteArray, off: Int) = String(b, off, 4, Charsets.US_ASCII)

    private fun le32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun le32Bytes(v: Int) = byteArrayOf(
        (v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte(),
    )

    private fun put24(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v shr 8) and 0xFF).toByte()
        b[off + 2] = ((v shr 16) and 0xFF).toByte()
    }
}
