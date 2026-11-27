package com.figurinhas.studio.media

import android.graphics.Color
import android.graphics.Typeface

/** Posição da imagem no quadro 512x512 (escala relativa ao "caber inteiro"). */
data class ImageTransform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val rotation: Float = 0f,
)

/** Texto sobre a figurinha. Coordenadas no espaço 512x512 (centro do texto). */
data class TextLayer(
    val text: String = "",
    val font: Int = 0,
    val color: Int = Color.WHITE,
    /** Cor do contorno; null = sem contorno. */
    val outline: Int? = Color.BLACK,
    val size: Float = 64f,
    val x: Float = 256f,
    val y: Float = 440f,
    val rotation: Float = 0f,
)

object StickerFonts {
    val all: List<Pair<String, Typeface>> by lazy {
        listOf(
            "Padrão" to Typeface.create("sans-serif", Typeface.BOLD),
            "Impacto" to Typeface.create("sans-serif-black", Typeface.NORMAL),
            "Condensada" to Typeface.create("sans-serif-condensed", Typeface.BOLD),
            "Serifa" to Typeface.create("serif", Typeface.BOLD),
            "Máquina" to Typeface.create("monospace", Typeface.BOLD),
            "Divertida" to Typeface.create("casual", Typeface.NORMAL),
            "Cursiva" to Typeface.create("cursive", Typeface.BOLD),
            "Fina" to Typeface.create("sans-serif-light", Typeface.NORMAL),
        )
    }

    fun get(i: Int): Typeface = all.getOrElse(i) { all[0] }.second
}
