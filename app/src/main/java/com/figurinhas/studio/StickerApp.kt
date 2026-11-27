package com.figurinhas.studio

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.ImageDecoderDecoder

class StickerApp : Application(), ImageLoaderFactory {
    // ImageDecoderDecoder anima WebP/GIF nas pré-visualizações.
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(ImageDecoderDecoder.Factory()) }
        .build()
}
