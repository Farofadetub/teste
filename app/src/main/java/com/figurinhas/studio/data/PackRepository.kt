package com.figurinhas.studio.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.figurinhas.studio.media.StickerMaker
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Guarda os pacotes em filesDir/packs/<id>/ (pack.json + tray + figurinhas + áudios).
 * Compartilhado entre a UI e o ContentProvider lido pelo WhatsApp.
 */
class PackRepository private constructor(context: Context) {

    private val root = File(context.filesDir, "packs").apply { mkdirs() }
    private val lock = Any()

    fun packDir(id: String) = File(root, id)
    fun file(packId: String, name: String) = File(packDir(packId), name)

    fun all(): List<StickerPack> = synchronized(lock) {
        root.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { readPack(it.name) }
            ?.sortedByDescending { it.createdAt }
            ?: emptyList()
    }

    fun get(id: String): StickerPack? = synchronized(lock) { readPack(id) }

    fun create(name: String, publisher: String, animated: Boolean): StickerPack {
        val id = "pack_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val pack = StickerPack(
            id = id,
            name = name.trim().take(128),
            publisher = publisher.trim().take(128),
            animated = animated,
            trayFile = "",
            imageDataVersion = 1,
            stickers = emptyList(),
            createdAt = System.currentTimeMillis(),
        )
        synchronized(lock) {
            packDir(id).mkdirs()
            write(pack)
        }
        return pack
    }

    fun addSticker(packId: String, data: ByteArray, emojis: List<String>, preview: Bitmap): StickerPack =
        synchronized(lock) {
            val pack = readPack(packId) ?: error("Pacote não encontrado")
            require(pack.stickers.size < MAX_STICKERS) { "O pacote já tem $MAX_STICKERS figurinhas (máximo do WhatsApp)." }
            val name = "s_" + System.currentTimeMillis().toString(36) + "_" + (100..999).random() + ".webp"
            file(packId, name).writeBytes(data)
            var updated = pack.copy(
                stickers = pack.stickers + Sticker(name, emojis.ifEmpty { listOf(DEFAULT_EMOJI) }),
                imageDataVersion = pack.imageDataVersion + 1,
            )
            if (pack.stickers.isEmpty() || pack.trayFile.isEmpty()) updated = writeTray(updated, preview)
            write(updated)
            updated
        }

    fun removeSticker(packId: String, fileName: String): StickerPack? = synchronized(lock) {
        val pack = readPack(packId) ?: return null
        val s = pack.stickers.find { it.fileName == fileName } ?: return pack
        file(packId, s.fileName).delete()
        s.audioFile?.let { file(packId, it).delete() }
        var updated = pack.copy(
            stickers = pack.stickers - s,
            imageDataVersion = pack.imageDataVersion + 1,
        )
        if (pack.stickers.first() == s) {
            updated.stickers.firstOrNull()?.let { first ->
                BitmapFactory.decodeFile(file(packId, first.fileName).path)?.let { updated = writeTray(updated, it) }
            }
        }
        write(updated)
        updated
    }

    /** Define (ou remove, se [input] == null) o áudio de uma figurinha. */
    fun setAudio(packId: String, stickerFile: String, input: InputStream?, ext: String = "m4a"): StickerPack? =
        synchronized(lock) {
            val pack = readPack(packId) ?: return null
            val s = pack.stickers.find { it.fileName == stickerFile } ?: return pack
            s.audioFile?.let { file(packId, it).delete() }
            val audioName = input?.let {
                val n = "a_" + stickerFile.substringBeforeLast('.') + "_" +
                    System.currentTimeMillis().toString(36) + "." + ext.ifBlank { "m4a" }
                file(packId, n).outputStream().use { out -> it.copyTo(out) }
                n
            }
            val updated = pack.copy(stickers = pack.stickers.map {
                if (it.fileName == stickerFile) it.copy(audioFile = audioName) else it
            })
            write(updated)
            updated
        }

    fun deletePack(id: String) = synchronized(lock) { packDir(id).deleteRecursively() }

    private fun writeTray(pack: StickerPack, bmp: Bitmap): StickerPack {
        val bytes = StickerMaker.makeTray(bmp)
        val name = "tray_${pack.imageDataVersion}.png"
        packDir(pack.id).listFiles { f -> f.name.startsWith("tray_") }?.forEach { it.delete() }
        file(pack.id, name).writeBytes(bytes)
        return pack.copy(trayFile = name)
    }

    private fun readPack(id: String): StickerPack? {
        val f = File(packDir(id), "pack.json")
        if (!f.exists()) return null
        return runCatching { StickerPack.fromJson(JSONObject(f.readText())) }.getOrNull()
    }

    private fun write(pack: StickerPack) {
        val dir = packDir(pack.id)
        val tmp = File(dir, "pack.json.tmp")
        tmp.writeText(pack.toJson().toString())
        tmp.renameTo(File(dir, "pack.json"))
    }

    companion object {
        const val MIN_STICKERS = 3
        const val MAX_STICKERS = 30
        const val DEFAULT_EMOJI = "😀"

        @Volatile
        private var instance: PackRepository? = null

        fun get(context: Context): PackRepository =
            instance ?: synchronized(this) {
                instance ?: PackRepository(context.applicationContext).also { instance = it }
            }
    }
}
