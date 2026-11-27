package com.figurinhas.studio.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.max

enum class MediaKind { IMAGE, GIF, VIDEO }

/** Carrega imagens e extrai quadros de vídeos/GIFs. */
object MediaLoader {

    fun kindOf(context: Context, uri: Uri): MediaKind {
        val type = context.contentResolver.getType(uri).orEmpty()
        return when {
            type.startsWith("video/") -> MediaKind.VIDEO
            type == "image/gif" -> MediaKind.GIF
            else -> MediaKind.IMAGE
        }
    }

    fun loadImage(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val s = max(w, h).toFloat() / maxDim
            if (s > 1f) decoder.setTargetSize((w / s).toInt().coerceAtLeast(1), (h / s).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
        }
    }

    fun durationMs(context: Context, uri: Uri, kind: MediaKind): Long = when (kind) {
        MediaKind.VIDEO -> withRetriever(context, uri) {
            it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }
        MediaKind.GIF -> decodeMovie(context, uri)?.duration()?.toLong()?.takeIf { it > 0 } ?: 1000L
        MediaKind.IMAGE -> 0L
    }

    /** Primeiro quadro (ou quadro em [timeMs]) para pré-visualização. */
    fun frameAt(context: Context, uri: Uri, kind: MediaKind, timeMs: Long): Bitmap? = when (kind) {
        MediaKind.IMAGE -> loadImage(context, uri)
        MediaKind.VIDEO -> withRetriever(context, uri) {
            it.getScaledFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 640, 640)
        }
        MediaKind.GIF -> decodeMovie(context, uri)?.let { movieFrame(it, timeMs) }
    }

    /** Extrai [count] quadros igualmente espaçados entre [startMs] e [startMs]+[lengthMs]. */
    fun extractFrames(
        context: Context, uri: Uri, kind: MediaKind,
        startMs: Long, lengthMs: Long, count: Int,
        onFrame: (index: Int, frame: Bitmap) -> Unit,
    ) {
        val step = lengthMs.toDouble() / count
        when (kind) {
            MediaKind.VIDEO -> withRetriever(context, uri) { r ->
                for (i in 0 until count) {
                    val t = startMs + (i * step).toLong()
                    r.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 640, 640)
                        ?.let { onFrame(i, it) }
                }
            }
            MediaKind.GIF -> {
                val movie = decodeMovie(context, uri) ?: error("GIF inválido")
                for (i in 0 until count) onFrame(i, movieFrame(movie, startMs + (i * step).toLong()))
            }
            MediaKind.IMAGE -> onFrame(0, loadImage(context, uri))
        }
    }

    private fun <T> withRetriever(context: Context, uri: Uri, block: (MediaMetadataRetriever) -> T): T {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            return block(r)
        } finally {
            r.release()
        }
    }

    @Suppress("DEPRECATION")
    private fun decodeMovie(context: Context, uri: Uri): Movie? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return Movie.decodeByteArray(bytes, 0, bytes.size)
    }

    @Suppress("DEPRECATION")
    private fun movieFrame(movie: Movie, timeMs: Long): Bitmap {
        val w = movie.width().coerceAtLeast(1)
        val h = movie.height().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val duration = movie.duration().takeIf { it > 0 } ?: 1000
        movie.setTime((timeMs % duration).toInt())
        movie.draw(Canvas(bmp), 0f, 0f)
        return bmp
    }
}
