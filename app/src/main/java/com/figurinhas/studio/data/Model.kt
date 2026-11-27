package com.figurinhas.studio.data

import org.json.JSONArray
import org.json.JSONObject

data class Sticker(
    val fileName: String,
    val emojis: List<String>,
    /** Áudio opcional (o WhatsApp não toca som em figurinhas; é enviado junto). */
    val audioFile: String? = null,
)

data class StickerPack(
    val id: String,
    val name: String,
    val publisher: String,
    val animated: Boolean,
    val trayFile: String,
    val imageDataVersion: Int,
    val stickers: List<Sticker>,
    val createdAt: Long,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("publisher", publisher)
        put("animated", animated)
        put("trayFile", trayFile)
        put("imageDataVersion", imageDataVersion)
        put("createdAt", createdAt)
        put("stickers", JSONArray().apply {
            stickers.forEach { s ->
                put(JSONObject().apply {
                    put("fileName", s.fileName)
                    put("emojis", JSONArray(s.emojis))
                    s.audioFile?.let { put("audioFile", it) }
                })
            }
        })
    }

    companion object {
        fun fromJson(o: JSONObject): StickerPack {
            val arr = o.optJSONArray("stickers") ?: JSONArray()
            val stickers = (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                val em = s.optJSONArray("emojis") ?: JSONArray()
                Sticker(
                    fileName = s.getString("fileName"),
                    emojis = (0 until em.length()).map { em.getString(it) },
                    audioFile = s.optString("audioFile").takeIf { it.isNotEmpty() },
                )
            }
            return StickerPack(
                id = o.getString("id"),
                name = o.getString("name"),
                publisher = o.optString("publisher"),
                animated = o.optBoolean("animated"),
                trayFile = o.optString("trayFile"),
                imageDataVersion = o.optInt("imageDataVersion", 1),
                stickers = stickers,
                createdAt = o.optLong("createdAt"),
            )
        }
    }
}
