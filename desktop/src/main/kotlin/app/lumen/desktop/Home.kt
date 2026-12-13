package app.lumen.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.desktop.pdf.DeskInk
import app.lumen.desktop.pdf.drawMarks
import app.lumen.reader.core.FileKind
import app.lumen.reader.notebook.Paper
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeView(app: AppState) {
    var version by remember { mutableIntStateOf(0) }
    val books = remember(version, app.tabs.size) { Notebooks.list() }
    var picking by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Notebooks.Info?>(null) }
    val grid = rememberLazyGridState()

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(200.dp),
            state = grid,
            contentPadding = PaddingValues(horizontal = 40.dp, vertical = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            full("head") {
                Column {
                    Text("Lumen", style = MaterialTheme.typography.displayMedium)
                    Text(
                        "Read, mark up and organise your files. Everything stays on this computer.",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button({ openDialog(app) }) {
                            Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Open file")
                        }
                        FilledTonalButton({ picking = true }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("New notebook")
                        }
                        FilledTonalButton({
                            val files = Platform.chooseFiles(app.window, "Choose PDFs to merge", true, listOf("pdf"))
                            if (files.isNotEmpty()) app.add(OrganizeTab(files))
                        }) {
                            Icon(Icons.Rounded.MergeType, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Merge PDFs")
                        }
                        Text(
                            "or drop files anywhere in this window",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
            if (books.isNotEmpty()) {
                full("nb-h") { Section("Notebooks") }
                books.forEach { b ->
                    item(key = "nb:" + b.file.path) {
                        ContextMenuArea(items = {
                            listOf(
                                ContextMenuItem("Rename") { renaming = b },
                                ContextMenuItem("Delete") { Notebooks.delete(b); version++ }
                            )
                        }) {
                            NotebookCard(b) { app.open(b.file) }
                        }
                    }
                }
            }
            full("rec-h") { Section("Recent") }
            if (app.store.recents.isEmpty()) {
                full("rec-empty") {
                    Text(
                        "Files you open show up here. Lumen reads PDF, Word, PowerPoint, OpenDocument, EPUB, Excel and CSV, " +
                            "Markdown, text and code, and images.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            app.store.recents.forEach { r ->
                item(key = "r:" + r.path) {
                    ContextMenuArea(items = {
                        listOf(
                            ContextMenuItem("Show in folder") { r.file.parentFile?.let { Platform.openExternally(it) } },
                            ContextMenuItem("Remove from list") { app.store.forget(r.path) }
                        )
                    }) {
                        RecentCard(r) { app.open(r.file) }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("New notebook") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Paper.entries.forEach { p ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable {
                            picking = false
                            app.store.updatePaper(p)
                            app.open(Notebooks.create(p).file)
                        }) {
                            Canvas(
                                Modifier.width(110.dp).aspectRatio(595f / 842f).clip(RoundedCornerShape(6.dp))
                                    .border(if (p == app.store.lastPaper) 2.dp else 1.dp, if (p == app.store.lastPaper) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                            ) { drawPaper(p) }
                            Text(p.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } }
        )
    }
    renaming?.let { b ->
        var name by remember(b) { mutableStateOf(b.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename notebook") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { Button({ Notebooks.rename(b, name); renaming = null; version++ }) { Text("Rename") } },
            dismissButton = { TextButton({ renaming = null }) { Text("Cancel") } }
        )
    }
}

private fun LazyGridScope.full(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Section(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun NotebookCard(b: Notebooks.Info, onOpen: () -> Unit) {
    val marks = remember(b.file.path, b.modified) { DeskInk.forPdf(b.file).pages[0].orEmpty() }
    Surface(
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpen)
    ) {
        Column(Modifier.padding(12.dp)) {
            Canvas(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(6.dp))) {
                // Top of the first page, as it looks now.
                val w = size.width
                val h = w * 842f / 595f
                drawIntoPage(w, h) { drawPaper(b.paper); drawMarks(marks, null) }
            }
            Text(b.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
            Text("${b.pages} page" + if (b.pages == 1) "" else "s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Draws [block] as if the canvas were a full page of [w]×[h] (the card shows its top). */
private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIntoPage(w: Float, h: Float, crossinline block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    val canvas = drawContext.canvas
    val scope = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
    scope.draw(this, layoutDirection, canvas, androidx.compose.ui.geometry.Size(w, h)) { block() }
}

@Composable
private fun RecentCard(r: RecentFile, onOpen: () -> Unit) {
    val kind = FileKind.detect(r.file.name, null)
    val (icon, tint) = kindIcon(kind)
    Surface(
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpen)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint)
            }
            Column(Modifier.padding(start = 12.dp).widthIn(max = 400.dp)) {
                Text(r.file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    (r.file.parentFile?.name ?: "") + " · " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(r.time)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun kindIcon(kind: FileKind): Pair<ImageVector, Color> = when (kind) {
    FileKind.Pdf -> Icons.Rounded.PictureAsPdf to Color(0xFFE5484D)
    FileKind.Docx, FileKind.Odt -> Icons.Rounded.Description to Color(0xFF3E7BFA)
    FileKind.Pptx -> Icons.Rounded.Slideshow to Color(0xFFF76808)
    FileKind.Xlsx, FileKind.Csv -> Icons.Rounded.TableChart to Color(0xFF30A46C)
    FileKind.Epub -> Icons.Rounded.AutoStories to Color(0xFF8E4EC6)
    FileKind.Markdown, FileKind.Text -> Icons.Rounded.Article to Color(0xFF6E7781)
    FileKind.Code -> Icons.Rounded.Code to Color(0xFF0091FF)
    FileKind.Image, FileKind.Svg -> Icons.Rounded.Image to Color(0xFF12A594)
    FileKind.Html -> Icons.Rounded.Language to Color(0xFF64A0FF)
    FileKind.Video -> Icons.Rounded.Movie to Color(0xFFD6409F)
    FileKind.Audio -> Icons.Rounded.MusicNote to Color(0xFFF5A623)
    else -> Icons.AutoMirrored.Rounded.InsertDriveFile to Color(0xFF8B8D98)
}
