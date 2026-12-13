package app.lumen.desktop.doc

import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.desktop.AppState
import app.lumen.desktop.DocTab
import app.lumen.desktop.pdf.Message
import app.lumen.reader.core.FileKind
import app.lumen.reader.rich.Align
import app.lumen.reader.rich.Archive
import app.lumen.reader.rich.Block
import app.lumen.reader.rich.DocxParser
import app.lumen.reader.rich.EpubParser
import app.lumen.reader.rich.OdtParser
import app.lumen.reader.rich.PptxParser
import app.lumen.reader.rich.RichDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Word, OpenDocument, PowerPoint and EPUB, parsed by the same code as the Android app. */
@Composable
fun DocView(tab: DocTab, app: AppState) {
    var doc by remember { mutableStateOf<RichDoc?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var archive by remember { mutableStateOf<Archive?>(null) }
    LaunchedEffect(tab.file) {
        runCatching {
            withContext(Dispatchers.IO) {
                val zip = Archive(tab.file)
                archive = zip
                when (tab.kind) {
                    FileKind.Docx -> DocxParser.parse(zip)
                    FileKind.Pptx -> PptxParser.parse(zip)
                    FileKind.Odt -> OdtParser.parse(zip)
                    else -> EpubParser.parse(zip)
                }
            }
        }.onSuccess { doc = it }.onFailure { error = it.message ?: "This file couldn't be read" }
    }
    DisposableEffect(Unit) { onDispose { runCatching { archive?.close() } } }

    val d = doc
    when {
        error != null -> Message("Couldn't open ${tab.file.name}", error!!)
        d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> {
            val list = rememberLazyListState()
            Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
                if (d.toc.size > 1) Contents(d, list)
                // Documents read as paper: white page, dark ink, whatever the app theme.
                RichBlocks(d.blocks, list, paper = true, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Contents(doc: RichDoc, list: LazyListState) {
    val scope = rememberCoroutineScope()
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.width(240.dp).fillMaxHeight()) {
        val state = rememberLazyListState()
        Box {
            LazyColumn(state = state, contentPadding = PaddingValues(vertical = 16.dp)) {
                item { Text("Contents", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) }
                itemsIndexed(doc.toc) { _, (label, index) ->
                    Text(
                        label, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable { scope.launch { list.animateScrollToItem(index) } }.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** Renders the shared document model. [paper] draws it as a white page (documents) rather than in the app theme (Markdown). */
@Composable
fun RichBlocks(blocks: List<Block>, list: LazyListState = rememberLazyListState(), paper: Boolean, modifier: Modifier = Modifier) {
    val ink = if (paper) Color(0xFF1B1B21) else MaterialTheme.colorScheme.onSurface
    val muted = if (paper) Color(0xFF5E5E68) else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (paper) Color.White else MaterialTheme.colorScheme.background
    Box(modifier.fillMaxHeight()) {
        SelectionContainer {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, contentPadding = PaddingValues(vertical = if (paper) 28.dp else 0.dp)) {
                itemsIndexed(blocks) { i, b ->
                    Box(
                        Modifier.widthIn(max = 860.dp).fillMaxWidth().background(bg)
                            .padding(horizontal = 56.dp, vertical = 0.dp)
                            .padding(top = if (i == 0) 40.dp else 0.dp, bottom = if (i == blocks.lastIndex) 56.dp else 0.dp)
                    ) { BlockView(b, ink, muted, paper) }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun BlockView(b: Block, ink: Color, muted: Color, paper: Boolean) {
    val type = MaterialTheme.typography
    when (b) {
        is Block.Heading -> Text(
            b.text,
            style = when (b.level) { 1 -> type.headlineLarge; 2 -> type.headlineSmall; 3 -> type.titleLarge; else -> type.titleMedium },
            color = ink, modifier = Modifier.padding(top = if (b.level <= 2) 22.dp else 14.dp, bottom = 8.dp)
        )
        is Block.Paragraph -> Text(
            b.text, style = type.bodyLarge.copy(lineHeight = type.bodyLarge.fontSize * 1.55f), color = ink,
            textAlign = when (b.align) { Align.Center -> TextAlign.Center; Align.End -> TextAlign.End; Align.Justify -> TextAlign.Justify; else -> TextAlign.Start },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
        )
        is Block.ListItem -> Row(Modifier.padding(start = (b.depth * 24).dp, top = 3.dp, bottom = 3.dp)) {
            Text(b.marker, style = type.bodyLarge, color = muted, modifier = Modifier.width(28.dp))
            Text(b.text, style = type.bodyLarge, color = ink)
        }
        is Block.Quote -> Row(Modifier.padding(vertical = 8.dp).height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)))
            Text(b.text, style = type.bodyLarge, color = muted, modifier = Modifier.padding(start = 14.dp))
        }
        is Block.Code -> Surface(
            shape = RoundedCornerShape(10.dp), color = if (paper) Color(0xFFF3F3F6) else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
            Text(
                b.text, fontFamily = FontFamily.Monospace, style = type.bodyMedium, color = ink, softWrap = false,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(14.dp)
            )
        }
        Block.Rule -> HorizontalDivider(Modifier.padding(vertical = 18.dp))
        is Block.Image -> ImageBlock(b)
        is Block.Table -> TableBlock(b, ink)
        is Block.Section -> Column(Modifier.padding(top = 28.dp)) {
            HorizontalDivider()
            Text(b.title, style = type.labelLarge, color = muted, modifier = Modifier.padding(top = 10.dp))
        }
        is Block.Slide -> Surface(
            shape = RoundedCornerShape(12.dp), color = Color.White, shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
        ) {
            Column(Modifier.padding(28.dp)) {
                Text("Slide ${b.index}", style = type.labelMedium, color = Color(0xFF5E5E68))
                b.title?.let { Text(it, style = type.headlineSmall, color = Color(0xFF1B1B21), modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)) }
                b.body.forEach { BlockView(it, Color(0xFF1B1B21), Color(0xFF5E5E68), true) }
            }
        }
    }
}

@Composable
private fun ImageBlock(b: Block.Image) {
    var img by remember(b.key) { mutableStateOf<ImageBitmap?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        val px = with(LocalDensity.current) { maxWidth.toPx() }.toInt().coerceAtLeast(64)
        LaunchedEffect(b.key) { img = b.load(px) }
        img?.let { Image(it, b.alt, Modifier.widthIn(max = with(LocalDensity.current) { it.width.toDp() })) }
    }
}

@Composable
private fun TableBlock(b: Block.Table, ink: Color) {
    val line = Color(0xFFD6D6DE)
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp).border(1.dp, line, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp))) {
        b.rows.forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().background(if (r == 0 && b.header) Color(0xFFF1F1F5) else Color.Transparent).height(IntrinsicSize.Min)) {
                row.forEachIndexed { c, cell ->
                    if (c > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
                    Text(cell, style = MaterialTheme.typography.bodyMedium, color = ink, modifier = Modifier.weight(1f).padding(8.dp))
                }
            }
            if (r < b.rows.lastIndex) HorizontalDivider(color = line)
        }
    }
    Spacer(Modifier.height(4.dp))
}
