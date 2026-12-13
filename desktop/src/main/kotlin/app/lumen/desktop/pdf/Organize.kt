package app.lumen.desktop.pdf

import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.desktop.AppState
import app.lumen.desktop.OrganizeTab
import app.lumen.desktop.PdfTab
import app.lumen.desktop.Platform
import app.lumen.desktop.writeAtomically
import app.lumen.reader.pdf.engine.PdfAssembler
import app.lumen.reader.pdf.engine.PdfReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.imageio.ImageIO

private val keys = AtomicLong()

/** One page in the organiser: a page of a source PDF, or a picture that becomes a page. */
private sealed class Item {
    val key = keys.incrementAndGet()
    var rotation by mutableStateOf(0)

    class Page(val source: Int, val page: Int) : Item()
    class Picture(val file: File, val image: BufferedImage) : Item()
}

private class Source(val file: File, val pdf: PdfFile)

/**
 * Merge, reorder, rotate, delete and extract pages, or turn pictures into pages. Pages are
 * copied object-for-object by the shared engine, so text stays text and nothing is re-rendered.
 */
@Composable
fun OrganizeView(tab: OrganizeTab, app: AppState) {
    val scope = rememberCoroutineScope()
    val sources = remember { mutableStateListOf<Source>() }
    val items = remember { mutableStateListOf<Item>() }
    val selected = remember { mutableStateListOf<Long>() }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    suspend fun addFiles(files: List<File>) {
        for (f in files) {
            if (f.extension.lowercase() == "pdf") {
                runCatching { PdfFile.open(f) }.onSuccess { pdf ->
                    sources += Source(f, pdf)
                    repeat(pdf.pageCount) { items += Item.Page(sources.lastIndex, it) }
                }.onFailure { app.toast("Couldn't add ${f.name}: ${it.message}") }
            } else {
                val img = withContext(Dispatchers.IO) { runCatching { ImageIO.read(f) }.getOrNull() }
                if (img != null) items += Item.Picture(f, img) else app.toast("Couldn't read ${f.name}")
            }
        }
    }

    LaunchedEffect(Unit) {
        addFiles(tab.sources)
        loading = false
    }

    val targets = if (selected.isEmpty()) emptyList() else items.filter { it.key in selected }

    fun build(which: List<Item>): ByteArray {
        val readers = sources.map { PdfReader(it.file.readBytes()) }
        val asm = PdfAssembler()
        for (it in which) when (it) {
            is Item.Page -> {
                val r = readers[it.source]
                asm.addPage(r, r.pages[it.page], it.rotation)
            }
            is Item.Picture -> {
                // JPEG straight into the PDF, sized to an A4-wide page.
                val rgb = BufferedImage(it.image.width, it.image.height, BufferedImage.TYPE_INT_RGB)
                rgb.createGraphics().apply { color = java.awt.Color.WHITE; fillRect(0, 0, rgb.width, rgb.height); drawImage(it.image, 0, 0, null); dispose() }
                val jpeg = ByteArrayOutputStream().also { out -> ImageIO.write(rgb, "jpg", out) }.toByteArray()
                val pageW = 595f
                asm.addJpegPage(jpeg, rgb.width, rgb.height, pageW, pageW * rgb.height / rgb.width, rotate = it.rotation)
            }
        }
        return ByteArrayOutputStream().also { asm.write(it, tab.sources.firstOrNull()?.nameWithoutExtension) }.toByteArray()
    }

    fun save(which: List<Item>, target: File?) {
        val file = target ?: return
        if (which.isEmpty()) return
        scope.launch {
            saving = true
            runCatching { withContext(Dispatchers.IO) { file.writeAtomically(build(which)) } }
                .onSuccess {
                    app.toast("Saved ${which.size} page" + (if (which.size == 1) "" else "s") + " to ${file.name}")
                    if (which.size == items.size) tab.changed = false
                    app.tabs.filterIsInstance<PdfTab>().filter { it.file.absoluteFile == file.absoluteFile }.forEach { it.reload++ }
                }
                .onFailure { app.toast("Couldn't save: ${it.message}") }
            saving = false
        }
    }

    fun mutate(block: () -> Unit) {
        block(); tab.changed = true
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton({
                    val files = Platform.chooseFiles(app.window, "Add PDFs or pictures", true, listOf("pdf", "png", "jpg", "jpeg", "bmp", "gif"))
                    scope.launch { addFiles(files); if (files.isNotEmpty()) tab.changed = true }
                }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add files") }
                VerticalDivider(Modifier.height(24.dp).padding(horizontal = 10.dp))
                ToolIcon(Icons.Rounded.SelectAll, "Select all / none") {
                    if (selected.size == items.size) selected.clear() else { selected.clear(); selected += items.map { it.key } }
                }
                ToolIcon(Icons.Rounded.RotateLeft, "Rotate left", enabled = targets.isNotEmpty()) { mutate { targets.forEach { it.rotation = (it.rotation + 270) % 360 } } }
                ToolIcon(Icons.Rounded.RotateRight, "Rotate right", enabled = targets.isNotEmpty()) { mutate { targets.forEach { it.rotation = (it.rotation + 90) % 360 } } }
                ToolIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Move earlier", enabled = targets.isNotEmpty()) {
                    mutate {
                        for (i in 1 until items.size) if (items[i].key in selected && items[i - 1].key !in selected) {
                            val t = items[i]; items[i] = items[i - 1]; items[i - 1] = t
                        }
                    }
                }
                ToolIcon(Icons.AutoMirrored.Rounded.ArrowForward, "Move later", enabled = targets.isNotEmpty()) {
                    mutate {
                        for (i in items.size - 2 downTo 0) if (items[i].key in selected && items[i + 1].key !in selected) {
                            val t = items[i]; items[i] = items[i + 1]; items[i + 1] = t
                        }
                    }
                }
                ToolIcon(Icons.Rounded.Delete, "Delete", enabled = targets.isNotEmpty() && targets.size < items.size) {
                    mutate { items.removeAll { it.key in selected }; selected.clear() }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (selected.isEmpty()) "${items.size} pages · click pages to select" else "${selected.size} of ${items.size} selected",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                if (selected.isNotEmpty()) {
                    FilledTonalButton({ save(targets, Platform.chooseSave(app.window, "Save selected pages", "Extracted pages.pdf")) }, enabled = !saving) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Extract")
                    }
                    Spacer(Modifier.width(8.dp))
                }
                val single = tab.sources.singleOrNull()
                if (single != null && sources.size == 1 && items.none { it is Item.Picture }) {
                    FilledTonalButton({
                        if (DeskInk.fileFor(single).exists()) app.toast("${single.name} has markup that isn't saved yet: save it first, or use Save as")
                        else save(items.toList(), single)
                    }, enabled = !saving && tab.changed) { Text("Save") }
                    Spacer(Modifier.width(8.dp))
                }
                Button({
                    val name = (tab.sources.firstOrNull()?.nameWithoutExtension ?: "Document") + if (tab.sources.size > 1) " (merged).pdf" else " (edited).pdf"
                    save(items.toList(), Platform.chooseSave(app.window, "Save PDF as", name))
                }, enabled = !saving && items.isNotEmpty()) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (saving) "Saving…" else "Save as")
                }
            }
        }
        HorizontalDivider()
        if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
            val grid = rememberLazyGridState()
            LazyVerticalGrid(
                GridCells.Adaptive(170.dp), state = grid,
                contentPadding = PaddingValues(24.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(items, key = { it.key }) { item ->
                    val index = items.indexOf(item)
                    val isSel = item.key in selected
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { if (isSel) selected.remove(item.key) else selected += item.key }
                            .padding(10.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.8f), contentAlignment = Alignment.Center) {
                            Thumb(item, sources)
                        }
                        Text("${index + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                        Text(
                            when (item) {
                                is Item.Page -> sources[item.source].file.name + " · p" + (item.page + 1)
                                is Item.Picture -> item.file.name
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

@Composable
private fun Thumb(item: Item, sources: List<Source>) {
    var img by remember(item.key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.key) {
        img = when (item) {
            is Item.Page -> sources[item.source].pdf.render(item.page, 256)
            is Item.Picture -> withContext(Dispatchers.Default) { item.image.toComposeImageBitmap() }
        }
    }
    val aspect = when (item) {
        is Item.Page -> sources[item.source].pdf.aspect(item.page)
        is Item.Picture -> item.image.width.toFloat() / item.image.height
    }
    val turned = item.rotation % 180 != 0
    Box(
        Modifier
            .fillMaxHeight(if (turned) aspect.coerceAtMost(1f) * 0.8f else 1f)
            .aspectRatio(aspect)
            .graphicsLayer { rotationZ = item.rotation.toFloat() }
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}
