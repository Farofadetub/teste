package com.figurinhas.studio.ui

import android.app.Application
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.figurinhas.studio.data.PackRepository
import com.figurinhas.studio.data.StickerPack
import com.figurinhas.studio.media.MediaKind
import com.figurinhas.studio.media.StickerFactory
import com.figurinhas.studio.media.StickerRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data class Pack(val id: String) : Screen
    data class Editor(val packId: String, val uri: Uri, val kind: MediaKind) : Screen
}

class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    val repo = PackRepository.get(app)

    private val _packs = MutableStateFlow(repo.all())
    val packs = _packs.asStateFlow()

    private val _busy = MutableStateFlow<String?>(null)
    val busy = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set

    fun go(s: Screen) { screen = s }

    fun back(): Boolean = when (val s = screen) {
        is Screen.Editor -> { screen = Screen.Pack(s.packId); true }
        is Screen.Pack -> { screen = Screen.Home; true }
        Screen.Home -> false
    }

    fun toast(msg: String?) { _message.value = msg }
    fun consumeMessage() { _message.value = null }

    private fun refresh() { _packs.value = repo.all() }

    fun createPack(name: String, publisher: String, animated: Boolean) {
        val p = repo.create(name, publisher, animated)
        refresh()
        screen = Screen.Pack(p.id)
    }

    fun deletePack(id: String) {
        repo.deletePack(id)
        refresh()
        screen = Screen.Home
    }

    fun deleteSticker(pack: StickerPack, fileName: String) = io {
        repo.removeSticker(pack.id, fileName)
    }

    fun saveSticker(packId: String, req: StickerRequest) {
        viewModelScope.launch {
            _busy.value = "Processando…"
            try {
                withContext(Dispatchers.Default) {
                    val result = StickerFactory.build(app, req) { _busy.value = it }
                    repo.addSticker(packId, result.bytes, req.emojis, result.preview)
                }
                refresh()
                screen = Screen.Pack(packId)
                _message.value = "Figurinha salva!"
            } catch (e: Throwable) {
                _message.value = "Erro: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = null
            }
        }
    }

    fun setAudioFromUri(packId: String, stickerFile: String, uri: Uri) = io {
        val type = app.contentResolver.getType(uri)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "m4a"
        app.contentResolver.openInputStream(uri)?.use { repo.setAudio(packId, stickerFile, it, ext) }
    }

    fun setAudioFromFile(packId: String, stickerFile: String, file: File) = io {
        file.inputStream().use { repo.setAudio(packId, stickerFile, it, "m4a") }
        file.delete()
    }

    fun removeAudio(packId: String, stickerFile: String) = io {
        repo.setAudio(packId, stickerFile, null)
    }

    private fun io(block: () -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: Throwable) {
                _message.value = "Erro: ${e.message}"
            }
            refresh()
        }
    }
}
