package com.figurinhas.studio.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.figurinhas.studio.data.PackRepository
import com.figurinhas.studio.media.BackgroundRemover
import com.figurinhas.studio.media.ImageTransform
import com.figurinhas.studio.media.MediaKind
import com.figurinhas.studio.media.MediaLoader
import com.figurinhas.studio.media.StickerFactory
import com.figurinhas.studio.media.StickerFonts
import com.figurinhas.studio.media.StickerMaker
import com.figurinhas.studio.media.StickerRequest
import com.figurinhas.studio.media.TextLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

private val TextColors = listOf(
    Color.White, Color.Black, Color(0xFFFFD60A), Color(0xFFFF3B30), Color(0xFFFF9500),
    Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF2D92),
)

@Composable
fun EditorScreen(vm: AppViewModel, screen: Screen.Editor) {
    val context = LocalContext.current
    val pack = remember(screen.packId) { vm.repo.get(screen.packId) } ?: return
    val motion = pack.animated && screen.kind != MediaKind.IMAGE

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var cutout by remember { mutableStateOf<Bitmap?>(null) }
    var removeBg by remember { mutableStateOf(false) }
    var removingBg by remember { mutableStateOf(false) }
    var transform by remember { mutableStateOf(ImageTransform()) }
    var text by remember { mutableStateOf(TextLayer()) }
    var emojis by remember { mutableStateOf(PackRepository.DEFAULT_EMOJI) }
    var durationMs by remember { mutableStateOf(0L) }
    var range by remember { mutableStateOf(0f..3f) }
    var previewTime by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(screen.uri) {
        if (motion) {
            val d = withContext(Dispatchers.IO) {
                runCatching { MediaLoader.durationMs(context, screen.uri, screen.kind) }.getOrDefault(0L)
            }
            durationMs = d
            range = 0f..min(d / 1000f, 3f).coerceAtLeast(0.5f)
        }
    }

    LaunchedEffect(screen.uri, previewTime) {
        source = withContext(Dispatchers.IO) {
            runCatching { MediaLoader.frameAt(context, screen.uri, if (motion) screen.kind else MediaKind.IMAGE, previewTime) }
                .onFailure { error = "Não foi possível abrir o arquivo: ${it.message}" }
                .getOrNull()
        }
        cutout = null
        removeBg = false
    }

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
            // ---------- Área de edição ----------
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0xFFDDDDDD), RoundedCornerShape(20.dp))
                    .clipToBounds()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val k = StickerMaker.SIZE / size.width.toFloat() // px da tela -> espaço 512
                            val p = down.position * k
                            val onText = StickerMaker.hitText(text, p.x, p.y)
                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan() * k
                                val rot = event.calculateRotation()
                                if (onText) {
                                    val t = text
                                    text = t.copy(
                                        x = (t.x + pan.x).coerceIn(0f, 512f),
                                        y = (t.y + pan.y).coerceIn(0f, 512f),
                                        size = (t.size * zoom).coerceIn(16f, 300f),
                                        rotation = t.rotation + rot,
                                    )
                                } else {
                                    val t = transform
                                    transform = t.copy(
                                        offsetX = t.offsetX + pan.x,
                                        offsetY = t.offsetY + pan.y,
                                        scale = (t.scale * zoom).coerceIn(0.2f, 8f),
                                        rotation = t.rotation + rot,
                                    )
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Checkerboard()
                val img = base
                if (img != null) {
                    Canvas(Modifier.fillMaxSize()) {
                        val k = size.width / StickerMaker.SIZE
                        drawIntoCanvas { c ->
                            val nc = c.nativeCanvas
                            nc.save()
                            nc.scale(k, k)
                            StickerMaker.render(nc, img, transform, text)
                            nc.restore()
                        }
                    }
                } else if (error != null) {
                    Text(error!!, color = Color.Red, modifier = Modifier.padding(24.dp))
                } else {
                    CircularProgressIndicator()
                }
                if (removingBg) CircularProgressIndicator()
            }
            Text(
                "☝️ Arraste para mover • 🤏 Use dois dedos para ampliar e girar.\n" +
                    "Toque e arraste o texto para mudá-lo de lugar.",
                fontSize = 13.sp, color = Color.Gray,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { transform = ImageTransform() }) {
                    Icon(Icons.Filled.CenterFocusStrong, null)
                    Text(" Centralizar imagem")
                }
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
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Remover fundo (IA no aparelho)", Modifier.weight(1f))
                    Switch(checked = removeBg, onCheckedChange = { removeBg = it })
                }
            }

            // ---------- Texto ----------
            SectionTitle("Texto")
            OutlinedTextField(
                value = text.text, onValueChange = { text = text.copy(text = it.take(80)) },
                label = { Text("Escreva algo (opcional)") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            if (text.text.isNotBlank()) {
                Text("Fonte", fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StickerFonts.all.forEachIndexed { i, (label, tf) ->
                        FilterChip(
                            selected = text.font == i,
                            onClick = { text = text.copy(font = i) },
                            label = { Text(label, fontFamily = FontFamily(tf), fontSize = 16.sp) },
                        )
                    }
                }
                Text("Cor do texto", fontWeight = FontWeight.SemiBold)
                ColorRow(selected = text.color) { text = text.copy(color = it) }

                Text("Contorno", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = text.outline == null, onClick = { text = text.copy(outline = null) }, label = { Text("Sem") })
                    FilterChip(selected = text.outline == android.graphics.Color.BLACK, onClick = { text = text.copy(outline = android.graphics.Color.BLACK) }, label = { Text("Preto") })
                    FilterChip(selected = text.outline == android.graphics.Color.WHITE, onClick = { text = text.copy(outline = android.graphics.Color.WHITE) }, label = { Text("Branco") })
                }

                Text("Tamanho", fontWeight = FontWeight.SemiBold)
                Slider(value = text.size, onValueChange = { text = text.copy(size = it) }, valueRange = 20f..200f)
                OutlinedButton(onClick = { text = text.copy(x = 256f, y = 440f, rotation = 0f) }) {
                    Text("Voltar texto para baixo")
                }
            }

            SectionTitle("Emojis")
            OutlinedTextField(
                value = emojis, onValueChange = { emojis = it },
                label = { Text("1 a 3 emojis (para a busca do WhatsApp)") },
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
                        transform = transform,
                        text = text.takeIf { it.text.isNotBlank() },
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
private fun SectionTitle(t: String) {
    Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun ColorRow(selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TextColors.forEach { c ->
            val argb = c.toArgb()
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(c)
                    .border(
                        BorderStroke(if (argb == selected) 3.dp else 1.dp, if (argb == selected) Blue else Color(0xFFBBBBBB)),
                        CircleShape,
                    )
                    .clickable { onPick(argb) },
            )
        }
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
