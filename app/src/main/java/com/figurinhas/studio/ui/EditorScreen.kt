package com.figurinhas.studio.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.figurinhas.studio.data.PackRepository
import com.figurinhas.studio.media.BackgroundRemover
import com.figurinhas.studio.media.MediaKind
import com.figurinhas.studio.media.MediaLoader
import com.figurinhas.studio.media.StickerFactory
import com.figurinhas.studio.media.StickerMaker
import com.figurinhas.studio.media.StickerRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

@Composable
fun EditorScreen(vm: AppViewModel, screen: Screen.Editor) {
    val context = LocalContext.current
    val pack = remember(screen.packId) { vm.repo.get(screen.packId) } ?: return
    val motion = pack.animated && screen.kind != MediaKind.IMAGE

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var cutout by remember { mutableStateOf<Bitmap?>(null) }
    var removeBg by remember { mutableStateOf(false) }
    var removingBg by remember { mutableStateOf(false) }
    var fill by remember { mutableStateOf(false) }
    var caption by remember { mutableStateOf("") }
    var emojis by remember { mutableStateOf(PackRepository.DEFAULT_EMOJI) }
    var durationMs by remember { mutableStateOf(0L) }
    var range by remember { mutableStateOf(0f..3f) }
    var previewTime by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }

    // Carrega duração (vídeo/GIF) uma vez
    LaunchedEffect(screen.uri) {
        if (motion) {
            val d = withContext(Dispatchers.IO) {
                runCatching { MediaLoader.durationMs(context, screen.uri, screen.kind) }.getOrDefault(0L)
            }
            durationMs = d
            val total = d / 1000f
            range = 0f..min(total, 3f).coerceAtLeast(0.5f)
        }
    }

    // Quadro de pré-visualização
    LaunchedEffect(screen.uri, previewTime) {
        source = withContext(Dispatchers.IO) {
            runCatching { MediaLoader.frameAt(context, screen.uri, if (motion) screen.kind else MediaKind.IMAGE, previewTime) }
                .onFailure { error = "Não foi possível abrir o arquivo: ${it.message}" }
                .getOrNull()
        }
        cutout = null
        removeBg = false
    }

    // Remoção de fundo (somente figurinha a partir de foto)
    LaunchedEffect(removeBg, source) {
        val src = source
        if (removeBg && cutout == null && src != null) {
            removingBg = true
            cutout = runCatching { BackgroundRemover.remove(src) }
                .onFailure {
                    removeBg = false
                    vm.toast("Remoção de fundo indisponível: ${it.message}")
                }
                .getOrNull()
            removingBg = false
        }
    }

    val base = if (removeBg) cutout else source
    val preview = remember(base, fill, caption) { base?.let { StickerMaker.compose(it, fill, caption) } }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
            Text(
                if (motion) "Nova figurinha animada" else "Nova figurinha",
                fontSize = 20.sp, fontWeight = FontWeight.Bold,
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Checkerboard()
                when {
                    preview != null -> Image(preview.asImageBitmap(), null, Modifier.fillMaxSize())
                    error != null -> Text(error!!, color = Color.Red, modifier = Modifier.padding(24.dp))
                    else -> CircularProgressIndicator()
                }
                if (removingBg) CircularProgressIndicator()
            }

            if (motion && durationMs > 0) {
                val total = durationMs / 1000f
                Text(
                    "Trecho: %.1fs – %.1fs (máx. %ds)".format(range.start, range.endInclusive, StickerFactory.MAX_LENGTH_MS / 1000),
                    fontWeight = FontWeight.SemiBold,
                )
                RangeSlider(
                    value = range,
                    valueRange = 0f..total.coerceAtLeast(0.5f),
                    onValueChange = { r ->
                        val maxLen = StickerFactory.MAX_LENGTH_MS / 1000f
                        range = if (r.endInclusive - r.start > maxLen) {
                            if (r.start != range.start) r.start..(r.start + maxLen) else (r.endInclusive - maxLen)..r.endInclusive
                        } else r
                    },
                    onValueChangeFinished = { previewTime = (range.start * 1000).toLong() },
                )
            }

            if (!motion) {
                ToggleRow("Remover fundo (IA no aparelho)", removeBg) { removeBg = it }
            }
            ToggleRow("Preencher todo o quadro (cortar)", fill) { fill = it }

            OutlinedTextField(
                value = caption, onValueChange = { caption = it.take(40) },
                label = { Text("Texto na figurinha (opcional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = emojis, onValueChange = { emojis = it },
                label = { Text("Emojis (1 a 3) — usados na busca do WhatsApp") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }

        Button(
            onClick = {
                val list = splitEmojis(emojis)
                if (list.isEmpty()) { vm.toast("Informe pelo menos 1 emoji."); return@Button }
                vm.saveSticker(
                    screen.packId,
                    StickerRequest(
                        uri = screen.uri,
                        kind = screen.kind,
                        animated = pack.animated,
                        image = if (motion) null else base,
                        fill = fill,
                        caption = caption,
                        emojis = list,
                        startMs = (range.start * 1000).toLong(),
                        lengthMs = ((range.endInclusive - range.start) * 1000).toLong(),
                    ),
                )
            },
            enabled = base != null && !removingBg,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp).height(56.dp),
            shape = RoundedCornerShape(28.dp),
        ) { Text("Salvar figurinha", fontSize = 17.sp) }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Checkerboard() {
    Canvas(Modifier.fillMaxSize()) {
        val cell = 16.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        drawRect(Color.White)
        for (r in 0 until rows) for (c in 0 until cols) {
            if ((r + c) % 2 == 0) drawRect(Color(0xFFE6E6E6), Offset(c * cell, r * cell), Size(cell, cell))
        }
    }
}

/** Separa emojis por grafema (suporta emojis compostos), até 3. */
private fun splitEmojis(text: String): List<String> {
    val it = android.icu.text.BreakIterator.getCharacterInstance()
    val clean = text.replace(" ", "").replace(",", "")
    it.setText(clean)
    val out = mutableListOf<String>()
    var start = it.first()
    var end = it.next()
    while (end != android.icu.text.BreakIterator.DONE && out.size < 3) {
        out += clean.substring(start, end)
        start = end
        end = it.next()
    }
    return out
}
