package com.figurinhas.studio.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.figurinhas.studio.data.PackRepository
import com.figurinhas.studio.data.Sticker
import com.figurinhas.studio.data.StickerPack
import com.figurinhas.studio.media.AudioPlayer
import com.figurinhas.studio.media.AudioRecorder
import com.figurinhas.studio.media.MediaLoader
import com.figurinhas.studio.whatsapp.WhatsApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackScreen(vm: AppViewModel, packId: String) {
    val context = LocalContext.current
    val packs by vm.packs.collectAsState()
    val pack = packs.find { it.id == packId }
    if (pack == null) {
        LaunchedEffect(Unit) { vm.go(Screen.Home) }
        return
    }

    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var chooseApp by remember { mutableStateOf<List<String>?>(null) }
    var selected by remember { mutableStateOf<Sticker?>(null) }
    var added by remember { mutableStateOf(false) }

    LaunchedEffect(pack.id, pack.imageDataVersion) {
        added = withContext(Dispatchers.IO) { WhatsApp.isAdded(context, pack) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.go(Screen.Editor(pack.id, uri, MediaLoader.kindOf(context, uri)))
    }

    val addLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            added = true
            vm.toast("Pacote adicionado ao WhatsApp!")
        } else {
            res.data?.getStringExtra("validation_error")?.let { vm.toast("WhatsApp recusou: $it") }
        }
    }

    fun addTo(pkg: String) {
        try {
            addLauncher.launch(WhatsApp.addPackIntent(context, pack, pkg))
        } catch (_: ActivityNotFoundException) {
            vm.toast("Atualize o WhatsApp para adicionar figurinhas.")
        }
    }

    fun onAddToWhatsApp() {
        WhatsApp.validate(context, pack)?.let { vm.toast(it); return }
        val apps = WhatsApp.installed(context)
        when (apps.size) {
            0 -> vm.toast("WhatsApp não está instalado.")
            1 -> addTo(apps[0])
            else -> chooseApp = apps
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // Barra superior
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mais") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Excluir pacote") }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { PackHeader(pack) }
            if (pack.stickers.size < PackRepository.MAX_STICKERS) {
                item {
                    AddStickerCell {
                        val type = if (pack.animated) ActivityResultContracts.PickVisualMedia.ImageAndVideo
                        else ActivityResultContracts.PickVisualMedia.ImageOnly
                        picker.launch(PickVisualMediaRequest(type))
                    }
                }
            }
            items(pack.stickers, key = { it.fileName }) { s ->
                Box(Modifier.aspectRatio(1f).clickable { selected = s }) {
                    AsyncImage(
                        model = vm.repo.file(pack.id, s.fileName),
                        contentDescription = s.emojis.joinToString(" "),
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (s.audioFile != null) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp, "Tem áudio",
                            tint = Color.White,
                            modifier = Modifier.align(Alignment.TopEnd).size(26.dp)
                                .background(Blue, CircleShape).padding(4.dp),
                        )
                    }
                }
            }
        }

        // Botão "Adicionar ao WhatsApp" + compartilhar
        val n = pack.stickers.size
        val subtitle = when {
            n < PackRepository.MIN_STICKERS -> "Adicione pelo menos ${PackRepository.MIN_STICKERS} figurinhas ($n/${PackRepository.MIN_STICKERS})"
            added -> "Já está no WhatsApp ✓ ($n/${PackRepository.MAX_STICKERS})"
            else -> "$n/${PackRepository.MAX_STICKERS} figurinhas"
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onAddToWhatsApp() },
                modifier = Modifier.weight(1f).height(68.dp),
                shape = RoundedCornerShape(34.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WhatsGreen, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Box(
                    Modifier.size(38.dp).background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Call, null, tint = WhatsGreen, modifier = Modifier.size(22.dp)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Adicionar ao WhatsApp", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f))
                }
            }
            Spacer(Modifier.width(12.dp))
            Surface(
                onClick = {
                    if (n == 0) vm.toast("O pacote está vazio.")
                    else WhatsApp.shareFiles(context, pack.stickers.map { vm.repo.file(pack.id, it.fileName) }, preferWhatsApp = false)
                },
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier.size(64.dp).shadow(6.dp, CircleShape),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Share, "Compartilhar", modifier = Modifier.size(28.dp)) }
            }
        }
    }

    chooseApp?.let { apps ->
        AlertDialog(
            onDismissRequest = { chooseApp = null },
            title = { Text("Adicionar em…") },
            text = {
                Column {
                    apps.forEach { pkg ->
                        TextButton(onClick = { chooseApp = null; addTo(pkg) }) { Text(WhatsApp.label(pkg)) }
                    }
                }
            },
            confirmButton = {},
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Excluir \"${pack.name}\"?") },
            text = { Text("As figurinhas deste pacote serão apagadas.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deletePack(pack.id) }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }

    selected?.let { s ->
        val current = pack.stickers.find { it.fileName == s.fileName }
        if (current == null) selected = null
        else StickerDialog(vm, pack, current) { selected = null }
    }
}

@Composable
private fun PackHeader(pack: StickerPack) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Text(pack.name, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text(
            "${pack.stickers.size} figurinhas • " + (if (pack.animated) "Animado" else "Estático"),
            fontSize = 16.sp, color = Color.Gray,
        )
        if (pack.publisher.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF4F5F7)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).background(Blue, CircleShape), contentAlignment = Alignment.Center) {
                    Text(pack.publisher.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                Spacer(Modifier.width(12.dp))
                Text(pack.publisher, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AddStickerCell(onClick: () -> Unit) {
    Column(
        Modifier.aspectRatio(1f).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(64.dp).background(Color(0xFF424242), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("Adicionar figurinha", fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StickerDialog(vm: AppViewModel, pack: StickerPack, sticker: Sticker, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val recorder = remember { AudioRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val audio = sticker.audioFile?.let { vm.repo.file(pack.id, it) }

    DisposableEffect(Unit) {
        onDispose {
            recorder.stop()
            AudioPlayer.stop()
        }
    }

    fun startRec() {
        try {
            recorder.start()
            recording = true
        } catch (e: Exception) {
            vm.toast("Não foi possível gravar: ${e.message}")
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startRec() else vm.toast("Permissão de microfone negada.")
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.setAudioFromUri(pack.id, sticker.fileName, uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sticker.emojis.joinToString(" ")) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AsyncImage(
                    model = vm.repo.file(pack.id, sticker.fileName),
                    contentDescription = null,
                    modifier = Modifier.size(200.dp),
                )
                Text("Áudio da figurinha", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (recording) {
                        OutlinedButton(onClick = {
                            recording = false
                            recorder.stop()?.let { vm.setAudioFromFile(pack.id, sticker.fileName, it) }
                        }) { Icon(Icons.Filled.Stop, null); Text(" Parar") }
                    } else {
                        OutlinedButton(onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            ) startRec() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }) { Icon(Icons.Filled.Mic, null); Text(" Gravar") }
                        OutlinedButton(onClick = { audioPicker.launch("audio/*") }) { Text("Arquivo") }
                    }
                }
                if (audio != null && !recording) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            if (playing) { AudioPlayer.stop(); playing = false }
                            else runCatching { AudioPlayer.play(audio) { playing = false }; playing = true }
                        }) { Text(if (playing) "■ Parar" else "▶ Ouvir") }
                        TextButton(onClick = { vm.removeAudio(pack.id, sticker.fileName) }) { Text("Remover áudio") }
                    }
                }
                Text(
                    "O WhatsApp não reproduz som dentro de figurinhas. Ao enviar, o áudio vai junto como arquivo de áudio.",
                    fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.Center,
                )
                Button(
                    onClick = {
                        val files = listOfNotNull(vm.repo.file(pack.id, sticker.fileName), audio)
                        runCatching { WhatsApp.shareFiles(context, files) }
                            .onFailure { vm.toast("Não foi possível compartilhar: ${it.message}") }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsGreen),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (audio != null) "Enviar no WhatsApp com áudio" else "Enviar no WhatsApp") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        dismissButton = {
            TextButton(onClick = { vm.deleteSticker(pack, sticker.fileName); onDismiss() }) {
                Icon(Icons.Filled.Delete, null, tint = Color.Red)
                Text(" Excluir", color = Color.Red)
            }
        },
    )
}
