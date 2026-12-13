package app.lumen.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.lumen.desktop.doc.DocView
import app.lumen.desktop.doc.ImageView
import app.lumen.desktop.doc.OtherView
import app.lumen.desktop.doc.TableView
import app.lumen.desktop.doc.TextView
import app.lumen.desktop.pdf.OrganizeView
import app.lumen.desktop.pdf.PdfView
import kotlinx.coroutines.delay
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDropEvent
import java.io.File

fun main(args: Array<String>) {
    app.lumen.desktop.pdf.PdfFile.warmUp()
    lumen(args)
}

private fun lumen(args: Array<String>) = application {
    val app = remember { AppState(Store()).also { a -> args.map(::File).filter { it.isFile }.forEach { a.open(it) } } }
    val state = rememberWindowState(size = DpSize(1280.dp, 840.dp), position = WindowPosition(Alignment.Center))
    Window(
        onCloseRequest = {
            val dirty = app.tabs.firstOrNull { it.dirty }
            if (dirty == null) exitApplication() else {
                app.selected = app.tabs.indexOf(dirty); app.closing = dirty
            }
        },
        state = state,
        title = app.current?.let { if (it is HomeTab) "Lumen" else "${it.title} · Lumen" } ?: "Lumen",
        icon = LumenIcon,
        onPreviewKeyEvent = { e ->
            // Ctrl+Tab cycles tabs (AWT would otherwise use it for focus traversal).
            if (e.type == KeyEventType.KeyDown && e.key == Key.Tab && e.isCtrlPressed && app.tabs.size > 1) {
                val n = app.tabs.size
                app.selected = (app.selected + if (e.isShiftPressed) n - 1 else 1) % n
                true
            } else app.keyHandler?.invoke(e) ?: false
        }
    ) {
        LaunchedEffect(Unit) {
            app.window = window
            window.minimumSize = java.awt.Dimension(720, 480)
            window.focusTraversalKeysEnabled = false
            // Drop files anywhere on the window to open them.
            window.contentPane.dropTarget = object : DropTarget() {
                override fun drop(evt: DropTargetDropEvent) {
                    runCatching {
                        evt.acceptDrop(DnDConstants.ACTION_COPY)
                        @Suppress("UNCHECKED_CAST")
                        (evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<File>).forEach { app.open(it) }
                        evt.dropComplete(true)
                    }.onFailure { evt.dropComplete(false) }
                }
            }
        }
        Menus(app, onQuit = ::exitApplication)
        LumenTheme(app.store.theme) {
            AppContent(app)
        }
    }
}

@Composable
private fun FrameWindowScope.Menus(app: AppState, onQuit: () -> Unit) {
    MenuBar {
        Menu("File", mnemonic = 'F') {
            Item("Open…", shortcut = KeyShortcut(Key.O, ctrl = true)) { openDialog(app) }
            Item("New notebook", shortcut = KeyShortcut(Key.N, ctrl = true)) {
                app.open(Notebooks.create(app.store.lastPaper).file)
            }
            Item("Merge PDFs…") {
                val files = Platform.chooseFiles(app.window, "Choose PDFs to merge", true, listOf("pdf"))
                if (files.isNotEmpty()) app.add(OrganizeTab(files))
            }
            if (app.store.recents.isNotEmpty()) Menu("Open recent") {
                app.store.recents.take(12).forEach { r -> Item(r.file.name) { app.open(r.file) } }
            }
            Separator()
            Item("Close tab", shortcut = KeyShortcut(Key.W, ctrl = true)) { app.current?.let(app::requestClose) }
            Item("Quit", shortcut = KeyShortcut(Key.Q, ctrl = true)) {
                if (app.tabs.none { it.dirty }) onQuit() else app.closing = app.tabs.first { it.dirty }
            }
        }
        Menu("View", mnemonic = 'V') {
            Item("Home", shortcut = KeyShortcut(Key.H, ctrl = true, shift = true)) { app.selected = 0 }
            Item("Next tab   Ctrl+Tab") { app.selected = (app.selected + 1) % app.tabs.size }
            Item("Previous tab   Ctrl+Shift+Tab") { app.selected = (app.selected - 1 + app.tabs.size) % app.tabs.size }
            Separator()
            ThemeMode.entries.forEach { m -> RadioButtonItem("${m.label} theme", app.store.theme == m) { app.store.updateTheme(m) } }
        }
        Menu("Help", mnemonic = 'H') {
            Item("Data folder") { Platform.openExternally(Platform.dataDir) }
            Item("About Lumen") { app.toast("Lumen for PC ${Version} · offline: your files never leave this computer") }
        }
    }
}

fun openDialog(app: AppState) {
    Platform.chooseFiles(app.window, "Open").forEach { app.open(it) }
}

@Composable
internal fun AppContent(app: AppState) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            TabStrip(app)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val tab = app.current
                if (tab != null) key(tab.id) {
                    when (tab) {
                        is HomeTab -> HomeView(app)
                        is PdfTab -> PdfView(tab, app)
                        is DocTab -> DocView(tab, app)
                        is TextTab -> TextView(tab, app)
                        is TableTab -> TableView(tab, app)
                        is ImageTab -> ImageView(tab, app)
                        is OtherTab -> OtherView(tab, app)
                        is OrganizeTab -> OrganizeView(tab, app)
                    }
                }
                app.message?.let { msg ->
                    LaunchedEffect(msg) { delay(3500); if (app.message == msg) app.message = null }
                    Snackbar(Modifier.align(Alignment.BottomCenter).padding(24.dp).widthIn(max = 560.dp)) { Text(msg) }
                }
            }
        }
    }
    app.closing?.let { tab ->
        AlertDialog(
            onDismissRequest = { app.closing = null },
            title = { Text("Close ${tab.title}?") },
            text = { Text(if (tab is PdfTab) "Your markup is kept and will be here next time you open this PDF." else "You have unsaved changes. They'll be lost if you close now.") },
            confirmButton = { Button({ app.close(tab) }) { Text(if (tab is PdfTab) "Close" else "Close without saving") } },
            dismissButton = { TextButton({ app.closing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TabStrip(app: AppState) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().height(40.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), verticalAlignment = Alignment.Bottom) {
            app.tabs.forEachIndexed { i, tab ->
                val sel = i == app.selected
                Row(
                    Modifier
                        .padding(end = 2.dp)
                        .height(34.dp)
                        .widthIn(max = 240.dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                        .background(if (sel) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { app.selected = i }
                        .padding(start = 12.dp, end = if (tab is HomeTab) 12.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tab is HomeTab) Icon(Icons.Rounded.Home, "Home", Modifier.size(18.dp))
                    else {
                        Text(
                            (if (tab.dirty) "● " else "") + tab.title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.size(4.dp))
                        Icon(
                            Icons.Rounded.Close, "Close", Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                                .clickable { app.requestClose(tab) }.padding(3.dp)
                        )
                    }
                }
            }
        }
    }
}

const val Version = "1.0.0"
