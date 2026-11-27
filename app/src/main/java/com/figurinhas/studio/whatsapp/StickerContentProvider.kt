package com.figurinhas.studio.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.figurinhas.studio.data.PackRepository
import com.figurinhas.studio.data.StickerPack
import java.io.FileNotFoundException

/**
 * Contrato exigido pelo WhatsApp para importar pacotes:
 *  - metadata                       → todos os pacotes
 *  - metadata/{id}                  → um pacote
 *  - stickers/{id}                  → figurinhas do pacote
 *  - stickers_asset/{id}/{arquivo}  → arquivo (webp / ícone png)
 */
class StickerContentProvider : ContentProvider() {

    private lateinit var matcher: UriMatcher
    private lateinit var authority: String

    override fun onCreate(): Boolean {
        authority = context!!.packageName + ".stickercontentprovider"
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, METADATA, ALL_PACKS)
            addURI(authority, "$METADATA/*", ONE_PACK)
            addURI(authority, "$STICKERS/*", STICKERS_CODE)
            addURI(authority, "$STICKERS_ASSET/*/*", ASSET_CODE)
        }
        return true
    }

    private val repo get() = PackRepository.get(context!!)

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = when (matcher.match(uri)) {
            ALL_PACKS -> packsCursor(repo.all())
            ONE_PACK -> packsCursor(listOfNotNull(repo.get(uri.lastPathSegment.orEmpty())))
            STICKERS_CODE -> stickersCursor(repo.get(uri.lastPathSegment.orEmpty()))
            else -> throw IllegalArgumentException("URI desconhecida: $uri")
        }
        cursor.setNotificationUri(context!!.contentResolver, uri)
        return cursor
    }

    private fun packsCursor(packs: List<StickerPack>): Cursor {
        val c = MatrixCursor(
            arrayOf(
                "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher",
                "sticker_pack_icon", "android_play_store_link", "ios_app_download_link",
                "sticker_pack_publisher_email", "sticker_pack_publisher_website",
                "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website",
                "image_data_version", "whatsapp_will_not_cache_stickers", "animated_sticker_pack",
            )
        )
        packs.forEach { p ->
            c.addRow(
                arrayOf<Any>(
                    p.id, p.name, p.publisher.ifBlank { "Figurinhas Studio" }, p.trayFile,
                    "", "", "", "", "", "",
                    p.imageDataVersion.toString(), 0, if (p.animated) 1 else 0,
                )
            )
        }
        return c
    }

    private fun stickersCursor(pack: StickerPack?): Cursor {
        val c = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"))
        pack?.stickers?.forEach { s -> c.addRow(arrayOf<Any>(s.fileName, s.emojis.joinToString(","), "")) }
        return c
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
        if (matcher.match(uri) != ASSET_CODE) throw FileNotFoundException(uri.toString())
        val seg = uri.pathSegments
        val packId = seg[seg.size - 2]
        val name = seg[seg.size - 1]
        val dir = repo.packDir(packId).canonicalFile
        val file = repo.file(packId, name).canonicalFile
        if (file.parentFile != dir || !file.isFile || name.startsWith("pack.json")) {
            throw FileNotFoundException(uri.toString())
        }
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, file.length())
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        ALL_PACKS -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
        ONE_PACK -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
        STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
        ASSET_CODE -> if (uri.lastPathSegment.orEmpty().endsWith(".png")) "image/png" else "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    companion object {
        private const val METADATA = "metadata"
        private const val STICKERS = "stickers"
        private const val STICKERS_ASSET = "stickers_asset"
        private const val ALL_PACKS = 1
        private const val ONE_PACK = 2
        private const val STICKERS_CODE = 3
        private const val ASSET_CODE = 4
    }
}
