package com.figurinhas.studio.whatsapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.figurinhas.studio.data.PackRepository
import com.figurinhas.studio.data.StickerPack
import com.figurinhas.studio.media.StickerMaker
import java.io.File

object WhatsApp {
    const val CONSUMER = "com.whatsapp"
    const val BUSINESS = "com.whatsapp.w4b"

    fun label(pkg: String) = if (pkg == BUSINESS) "WhatsApp Business" else "WhatsApp"

    fun installed(context: Context): List<String> = listOf(CONSUMER, BUSINESS).filter {
        try {
            context.packageManager.getPackageInfo(it, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun authority(context: Context) = context.packageName + ".stickercontentprovider"

    fun addPackIntent(context: Context, pack: StickerPack, pkg: String): Intent =
        Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", pack.id)
            putExtra("sticker_pack_authority", authority(context))
            putExtra("sticker_pack_name", pack.name)
            setPackage(pkg)
        }

    /** Mesmas regras que o WhatsApp valida ao importar. Retorna a mensagem de erro ou null. */
    fun validate(context: Context, pack: StickerPack): String? {
        val repo = PackRepository.get(context)
        val n = pack.stickers.size
        if (n < PackRepository.MIN_STICKERS) return "O pacote precisa de pelo menos ${PackRepository.MIN_STICKERS} figurinhas."
        if (n > PackRepository.MAX_STICKERS) return "Máximo de ${PackRepository.MAX_STICKERS} figurinhas por pacote."
        if (pack.name.isBlank()) return "Dê um nome ao pacote."
        if (pack.trayFile.isBlank() || !repo.file(pack.id, pack.trayFile).exists()) return "Ícone do pacote ausente."
        val limit = if (pack.animated) StickerMaker.ANIMATED_MAX_BYTES else StickerMaker.STATIC_MAX_BYTES
        pack.stickers.forEachIndexed { i, s ->
            val f = repo.file(pack.id, s.fileName)
            if (!f.exists()) return "Figurinha ${i + 1} não encontrada."
            if (f.length() > limit) return "Figurinha ${i + 1} é maior que ${limit / 1024}KB."
            if (s.emojis.isEmpty() || s.emojis.size > 3) return "Figurinha ${i + 1} precisa de 1 a 3 emojis."
        }
        return null
    }

    /** Consulta o WhatsApp para saber se o pacote já foi adicionado. */
    fun isAdded(context: Context, pack: StickerPack): Boolean = installed(context).any { pkg ->
        val auth = if (pkg == BUSINESS) "com.whatsapp.w4b.provider.sticker_whitelist_check"
        else "com.whatsapp.provider.sticker_whitelist_check"
        val uri = Uri.Builder().scheme("content").authority(auth).appendPath("is_whitelisted")
            .appendQueryParameter("authority", authority(context))
            .appendQueryParameter("identifier", pack.id)
            .build()
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                c.moveToFirst() && c.getInt(c.getColumnIndexOrThrow("result")) == 1
            } ?: false
        }.getOrDefault(false)
    }

    fun fileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)

    /**
     * Envia arquivos (figurinha + áudio opcional) para uma conversa do WhatsApp.
     * Se o WhatsApp não estiver instalado, abre o seletor do Android.
     */
    fun shareFiles(context: Context, files: List<File>, preferWhatsApp: Boolean = true) {
        val uris = ArrayList(files.map { fileUri(context, it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeOf(files[0])
                putExtra(Intent.EXTRA_STREAM, uris[0])
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val pkg = installed(context).firstOrNull()
        if (preferWhatsApp && pkg != null) {
            intent.setPackage(pkg)
            context.startActivity(intent)
        } else {
            context.startActivity(Intent.createChooser(intent, "Compartilhar"))
        }
    }

    private fun mimeOf(f: File) = when (f.extension.lowercase()) {
        "webp" -> "image/webp"
        "png" -> "image/png"
        "m4a", "aac", "mp4" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "ogg", "opus" -> "audio/ogg"
        else -> "*/*"
    }
}
