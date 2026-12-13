package app.lumen.desktop.doc

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.desktop.AppState
import app.lumen.desktop.TextTab
import app.lumen.desktop.pdf.Message
import app.lumen.desktop.writeAtomically
import app.lumen.reader.core.FileKind
import app.lumen.reader.rich.Markdown
import app.lumen.reader.text.DarkCode
import app.lumen.reader.text.Highlighter
import app.lumen.reader.text.Lang
import app.lumen.reader.text.LightCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

private const val EditableLimit = 4 shl 20
private const val HighlightLimit = 160_000

/** Text, code and Markdown: an editor with syntax colours, plus a live preview for Markdown. */
@Composable
fun TextView(tab: TextTab, app: AppState) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tab.file) {
        if (tab.text != null) return@LaunchedEffect
        runCatching {
            withContext(Dispatchers.IO) {
                val bytes = tab.file.readBytes()
                if (bytes.size > EditableLimit) error("This file is too big to edit here (${bytes.size / (1 shl 20)} MB)")
                decode(bytes)
            }
        }.onSuccess { (text, cs) -> tab.charset = cs; tab.saved = text; tab.text = text }
            .onFailure { error = it.message ?: "This file couldn't be read" }
    }

    fun save() {
        val t = tab.text ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { tab.file.writeAtomically(t.toByteArray(tab.charset)) } }
                .onSuccess { tab.saved = t; app.toast("Saved ${tab.file.name}") }
                .onFailure { app.toast("Couldn't save: ${it.message}") }
        }
    }

    DisposableEffect(tab) {
        app.keyHandler = { e ->
            val ctrl = e.isCtrlPressed || e.isMetaPressed
            if (e.type == KeyEventType.KeyDown && ctrl && e.key == Key.S) { save(); true } else false
        }
        onDispose { app.keyHandler = null }
    }

    val text = tab.text
    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (tab.kind == FileKind.Markdown) {
                    SingleChoiceSegmentedButtonRow {
                        SegmentedButton(tab.preview, { tab.preview = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Preview") }
                        SegmentedButton(!tab.preview, { tab.preview = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Edit") }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (text != null) Text(
                    "${text.count { it == '\n' } + 1} lines · ${tab.charset.displayName()}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 16.dp)
                )
                Button(::save, enabled = tab.dirty) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Save")
                }
            }
        }
        HorizontalDivider()
        when {
            error != null -> Message("Couldn't open ${tab.file.name}", error!!)
            text == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            tab.kind == FileKind.Markdown && tab.preview -> {
                val blocks = remember(text) { Markdown.parse(text).blocks }
                RichBlocks(blocks, paper = false, modifier = Modifier.fillMaxSize())
            }
            else -> CodeEditor(text, tab.file.extension.lowercase()) { tab.text = it }
        }
    }
}

@Composable
private fun CodeEditor(text: String, ext: String, onChange: (String) -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lang = remember(ext) { if (ext == "md" || ext == "markdown") Lang.Plain else Highlighter.langFor(ext) }
    val palette = if (dark) DarkCode else LightCode
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurface)
    val v = rememberScrollState()
    val h = rememberScrollState()
    val lines = text.count { it == '\n' } + 1
    val highlight = remember(lang, palette) {
        VisualTransformation { s ->
            if (lang == Lang.Plain || s.length > HighlightLimit) TransformedText(s, OffsetMapping.Identity)
            else TransformedText(colorize(s.text, lang, palette), OffsetMapping.Identity)
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Row(Modifier.fillMaxSize().verticalScroll(v)) {
            // Line numbers scroll with the text because they share the vertical scroll.
            Text(
                (1..lines).joinToString("\n"),
                style = style.copy(color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.End),
                modifier = Modifier.widthIn(min = 44.dp).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
            )
            Box(Modifier.weight(1f).horizontalScroll(h)) {
                BasicTextField(
                    text, onChange,
                    textStyle = style,
                    visualTransformation = highlight,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.padding(12.dp).widthIn(min = 600.dp)
                )
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(v), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        HorizontalScrollbar(rememberScrollbarAdapter(h), Modifier.align(Alignment.BottomCenter).fillMaxWidth())
    }
}

private fun colorize(text: String, lang: Lang, palette: app.lumen.reader.text.CodePalette): AnnotatedString {
    val lines = text.split('\n')
    val starts = Highlighter.blockCommentStarts(lines, lang)
    return buildAnnotatedString {
        lines.forEachIndexed { i, line ->
            append(Highlighter.highlight(line, lang, palette, starts.getOrElse(i) { false }))
            if (i < lines.lastIndex) append('\n')
        }
    }
}

/** UTF-8 (with or without BOM) when the bytes are valid UTF-8, otherwise Windows-1252. */
private fun decode(bytes: ByteArray): Pair<String, Charset> {
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to Charsets.UTF_8
    }
    return runCatching {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString() to Charsets.UTF_8
    }.getOrElse {
        val cs = Charset.forName("windows-1252")
        String(bytes, cs) to cs
    }
}
