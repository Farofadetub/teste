# Figurinhas Studio

App Android (Kotlin + Jetpack Compose) para criar figurinhas do WhatsApp e publicar pacotes direto no app com o botão **"Adicionar ao WhatsApp"**.

## Recursos
- **Pacotes** estáticos ou animados (3 a 30 figurinhas, regra do WhatsApp).
- **Figurinhas estáticas** a partir de fotos: remoção de fundo com IA no aparelho (ML Kit), ajustar/preencher, texto com contorno.
- **Figurinhas animadas** a partir de vídeo ou GIF: escolha do trecho (até 8 s), texto sobreposto. O WebP animado é gerado por um encoder próprio em Kotlin (`AnimatedWebp.kt`), sem bibliotecas nativas.
- Compressão automática para os limites do WhatsApp (512×512; 100 KB estática; 500 KB animada; ícone 96×96).
- **Adicionar ao WhatsApp** (e WhatsApp Business) via intent oficial `ENABLE_STICKER_PACK` + `ContentProvider`; mostra se o pacote já foi adicionado.
- **Áudio**: grave ou escolha um áudio por figurinha e envie a figurinha + áudio numa conversa.

> ⚠️ O formato de figurinha do WhatsApp **não suporta som**. Por isso o áudio é enviado junto, como arquivo de áudio, e não dentro da figurinha.

## Compilar
- Android Studio (Ladybug ou mais novo) → abrir a pasta → Run.
- Linha de comando: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
- Cada push roda o workflow **Android build** no GitHub Actions e publica o APK como artefato.

Requisitos: Android 9+ (minSdk 28).

## Estrutura
```
app/src/main/java/com/figurinhas/studio/
├── data/        Modelo e repositório (JSON + arquivos em filesDir/packs)
├── media/       Composição, WebP estático/animado, extração de quadros, remoção de fundo, áudio
├── whatsapp/    ContentProvider do WhatsApp e helpers (adicionar, validar, compartilhar)
└── ui/          Telas Compose (início, pacote, editor)
```
