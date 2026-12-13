package app.lumen.desktop.doc

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.desktop.AppState
import app.lumen.desktop.TableTab
import app.lumen.desktop.pdf.Message
import app.lumen.desktop.writeAtomically
import app.lumen.reader.rich.Archive
import app.lumen.reader.table.Csv
import app.lumen.reader.table.CsvWriter
import app.lumen.reader.table.Workbook
import app.lumen.reader.table.Xlsx
import app.lumen.reader.table.XlsxWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private val CellW = 150.dp
private val CellH = 32.dp
private val RowHeadW = 56.dp

/** CSV/TSV and Excel: a scrolling grid; click a cell, edit it in the bar above, save. */
@Composable
fun TableView(tab: TableTab, app: AppState) {
    val scope = rememberCoroutineScope()
    var book by remember { mutableStateOf<Workbook?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var sheetIndex by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf(0 to 0) }
    var draft by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    val xlsx = tab.file.extension.lowercase() in setOf("xlsx", "xlsm")

    LaunchedEffect(tab.file) {
        runCatching {
            withContext(Dispatchers.IO) {
                if (xlsx) Archive(tab.file).use { Xlsx.parse(it) } else Csv.parse(String(tab.file.readBytes(), Charsets.UTF_8))
            }
        }.onSuccess { book = it }.onFailure { error = it.message ?: "This table couldn't be read" }
    }

    fun save() {
        val b = book ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = ByteArrayOutputStream()
                    if (xlsx) XlsxWriter.write(tab.file, b, out) else CsvWriter.write(b.sheets[0], b.delimiter, out)
                    tab.file.writeAtomically(out.toByteArray())
                }
            }.onSuccess { tab.edited = false; app.toast("Saved ${tab.file.name}") }
                .onFailure { app.toast("Couldn't save: ${it.message}") }
        }
    }

    DisposableEffect(tab) {
        app.keyHandler = { e -> if (e.type == KeyEventType.KeyDown && (e.isCtrlPressed || e.isMetaPressed) && e.key == Key.S) { save(); true } else false }
        onDispose { app.keyHandler = null }
    }

    val b = book
    when {
        error != null -> Message("Couldn't open ${tab.file.name}", error!!)
        b == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> {
            val sheet = b.sheets[sheetIndex.coerceIn(0, b.sheets.lastIndex)]
            fun cell(r: Int, c: Int) = sheet.rows.getOrNull(r)?.getOrNull(c).orEmpty()
            fun commit() {
                val (r, c) = sel
                if (draft != cell(r, c)) {
                    sheet.set(r, c, draft); tab.edited = true; version++
                }
            }
            Column(Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(XlsxWriter.columnName(sel.second) + (sel.first + 1), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp))
                        OutlinedTextField(
                            draft, { draft = it }, singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commit(); sel = (sel.first + 1) to sel.second; draft = cell(sel.first, sel.second) }),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton({ commit() }) { Text("Apply") }
                        TextButton({ sheet.addRow(); tab.edited = true; version++ }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text("Row")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(::save, enabled = tab.edited) {
                            Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Save")
                        }
                    }
                }
                HorizontalDivider()
                val h = rememberScrollState()
                val v = rememberLazyListState()
                val cols = maxOf(sheet.columns, 1)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(state = v, modifier = Modifier.fillMaxSize()) {
                        item {
                            Row(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
                                Box(Modifier.width(RowHeadW).height(CellH))
                                Row(Modifier.horizontalScroll(h)) {
                                    for (c in 0 until cols) Box(Modifier.width(CellW).height(CellH), contentAlignment = Alignment.Center) {
                                        Text(XlsxWriter.columnName(c), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        items(sheet.rows.size, key = { "$sheetIndex:$it:$version" }) { r ->
                            Row {
                                Box(Modifier.width(RowHeadW).height(CellH).background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
                                    Text("${r + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(Modifier.horizontalScroll(h)) {
                                    for (c in 0 until cols) {
                                        val selected = sel == r to c
                                        Box(
                                            Modifier.width(CellW).height(CellH)
                                                .border(if (selected) 2.dp else 0.5.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                                                .clickable { commit(); sel = r to c; draft = cell(r, c) }
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(cell(r, c), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    VerticalScrollbar(rememberScrollbarAdapter(v), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    HorizontalScrollbar(rememberScrollbarAdapter(h), Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = RowHeadW))
                }
                if (b.sheets.size > 1) {
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp)) {
                        b.sheets.forEachIndexed { i, s ->
                            FilterChip(i == sheetIndex, { commit(); sheetIndex = i; sel = 0 to 0; draft = "" }, { Text(s.name) }, Modifier.padding(end = 6.dp))
                        }
                    }
                }
                if (b.truncated) Text(
                    "Very large table: only the first part is shown.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)
                )
            }
            LaunchedEffect(sheetIndex) { draft = cell(sel.first, sel.second) }
        }
    }
}
