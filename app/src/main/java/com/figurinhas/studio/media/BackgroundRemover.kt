package com.figurinhas.studio.media

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.tasks.await

/** Remove o fundo no próprio aparelho (ML Kit Subject Segmentation). */
object BackgroundRemover {
    suspend fun remove(bitmap: Bitmap): Bitmap {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            val result = segmenter.process(InputImage.fromBitmap(bitmap, 0)).await()
            val fg = result.foregroundBitmap ?: error("Nenhum objeto/pessoa encontrado na imagem.")
            return StickerMaker.trimTransparent(fg)
        } finally {
            segmenter.close()
        }
    }
}
