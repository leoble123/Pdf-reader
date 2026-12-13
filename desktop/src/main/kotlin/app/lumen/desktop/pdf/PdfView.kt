package app.lumen.desktop.pdf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.max
import app.lumen.desktop.AppState
import app.lumen.desktop.Notebooks
import app.lumen.desktop.OrganizeTab
import app.lumen.desktop.PdfTab
import app.lumen.desktop.Platform
import app.lumen.desktop.writeAtomically
import app.lumen.reader.pdf.engine.PdfAnnotator
import app.lumen.reader.pdf.engine.PdfReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

enum class PageTheme(val label: String, val paper: Color, val filter: ColorFilter?) {
    Light("Light", Color.White, null),
    Sepia(
        "Sepia", Color(0xFFF4ECD8),
        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(0.957f, 0f, 0f, 0f, 0f, 0f, 0.925f, 0f, 0f, 0f, 0f, 0f, 0.847f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
    ),
    Night(
        "Night", Color(0xFF1A1A1E),
        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(-0.80f, 0f, 0f, 0f, 230f, 0f, -0.80f, 0f, 0f, 228f, 0f, 0f, -0.80f, 0f, 224f, 0f, 0f, 0f, 1f, 0f)))
    )
}

private const val HoldToSnapMillis = 480L
private val ZoomSteps = listOf(0.5f, 0.67f, 0.8f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PdfView(tab: PdfTab, app: AppState) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var noteAt by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
    var searchFocused by remember { mutableStateOf(false) }

    LaunchedEffect(tab.reload, tab.needsPassword) {
        if (tab.needsPassword) return@LaunchedEffect
        if (tab.doc != null && tab.reload == 0) return@LaunchedEffect
        val page = tab.list.firstVisibleItemIndex
        runCatching { PdfFile.open(tab.file, password.ifEmpty { null }) }
            .onSuccess { d ->
                tab.doc?.close(); tab.doc = d; tab.error = null
                tab.list.scrollToItem(page.coerceAtMost(d.pageCount - 1))
            }
            .onFailure { if (it is PasswordRequired) tab.needsPassword = true else tab.error = it.message ?: "This PDF couldn't be opened" }
    }
    val doc = tab.doc

    // Remember the page for next time.
    LaunchedEffect(tab) {
        snapshotFlow { tab.list.firstVisibleItemIndex }.collectLatest { delay(500); app.store.savePage(tab.file, it) }
    }

    // Search runs page by page so the first results show up immediately.
    LaunchedEffect(doc, tab.query, tab.searching) {
        tab.hits.clear(); tab.activeHit = 0
        if (doc == null || !tab.searching || tab.query.trim().length < 2) return@LaunchedEffect
        delay(250)
        var first = true
        doc.search(tab.query) { page, rects ->
            tab.hits[page] = rects
            if (first) {
                first = false
                scope.launch { tab.list.animateScrollToItem(page) }
            }
        }
    }

    fun setZoom(z: Float) {
        val nz = z.coerceIn(0.4f, 5f)
        val ratio = nz / tab.zoom
        val idx = tab.list.firstVisibleItemIndex
        val off = tab.list.firstVisibleItemScrollOffset
        tab.zoom = nz
        scope.launch { tab.list.scrollToItem(idx, (off * ratio).roundToInt()) }
    }

    fun stepZoom(dir: Int) {
        val next = if (dir > 0) ZoomSteps.firstOrNull { it > tab.zoom + 0.01f } ?: 5f else ZoomSteps.lastOrNull { it < tab.zoom - 0.01f } ?: 0.4f
        setZoom(next)
    }

    fun stepHit(delta: Int) {
        val all = tab.hits.keys.sorted().flatMap { p -> tab.hits[p]!!.indices.map { p to it } }
        if (all.isEmpty()) return
        tab.activeHit = ((tab.activeHit + delta) % all.size + all.size) % all.size
        scope.launch { tab.list.animateScrollToItem(all[tab.activeHit].first) }
    }

    fun saveMarkup() {
        if (tab.ink.isEmpty || tab.busy != null) return
        scope.launch {
            tab.busy = "Saving…"
            val nb = tab.notebook
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    val reader = PdfReader(tab.file.readBytes())
                    ByteArrayOutputStream().also { PdfAnnotator.save(reader, tab.ink.pages.toMap(), it) }.toByteArray()
                }
                if (nb != null) {
                    // Notebooks keep their ink live; exporting writes an annotated copy.
                    val target = Platform.chooseSave(app.window, "Export notebook", nb.name.replace(Regex("[\\\\/:*?\"<>|]"), "-") + ".pdf")
                    if (target != null) {
                        withContext(Dispatchers.IO) { target.writeAtomically(bytes) }
                        app.toast("Exported to ${target.name}")
                    }
                } else {
                    withContext(Dispatchers.IO) { tab.file.writeAtomically(bytes) }
                    tab.ink.discard()
                    tab.reload++
                    app.toast("Markup saved into ${tab.file.name}")
                }
            }
            result.onFailure { app.toast("Couldn't save: ${it.message ?: "this PDF can't be edited"}") }
            tab.busy = null
        }
    }

    // Keyboard shortcuts for this tab.
    DisposableEffect(tab, doc, searchFocused) {
        app.keyHandler = handler@{ e ->
            if (e.type != KeyEventType.KeyDown) return@handler false
            val ctrl = e.isCtrlPressed || e.isMetaPressed
            when {
                ctrl && e.key == Key.F -> { tab.searching = true; true }
                ctrl && (e.key == Key.Equals || e.key == Key.Plus || e.key == Key.NumPadAdd) -> { stepZoom(1); true }
                ctrl && (e.key == Key.Minus || e.key == Key.NumPadSubtract) -> { stepZoom(-1); true }
                ctrl && (e.key == Key.Zero || e.key == Key.NumPad0) -> { setZoom(1f); true }
                ctrl && e.key == Key.Z && !e.isShiftPressed -> tab.ink.undo().also { if (!it) app.toast("Nothing to undo") }.let { true }
                ctrl && (e.key == Key.Y || (e.key == Key.Z && e.isShiftPressed)) -> tab.ink.redo().let { true }
                ctrl && e.key == Key.S -> { saveMarkup(); true }
                ctrl && e.key == Key.P -> { doc?.let { d -> scope.launch { d.print(tab.title) } }; true }
                e.key == Key.Escape && tab.searching -> { tab.searching = false; true }
                searchFocused -> false
                e.key == Key.PageDown || (e.key == Key.Spacebar && !e.isShiftPressed) -> { scope.launch { tab.list.animateScrollBy(tab.list.layoutInfo.viewportSize.height * 0.9f) }; true }
                e.key == Key.PageUp || (e.key == Key.Spacebar && e.isShiftPressed) -> { scope.launch { tab.list.animateScrollBy(-tab.list.layoutInfo.viewportSize.height * 0.9f) }; true }
                e.key == Key.DirectionDown -> { scope.launch { tab.list.animateScrollBy(90f) }; true }
                e.key == Key.DirectionUp -> { scope.launch { tab.list.animateScrollBy(-90f) }; true }
                e.key == Key.MoveHome -> { scope.launch { tab.list.scrollToItem(0) }; true }
                e.key == Key.MoveEnd -> { doc?.let { d -> scope.launch { tab.list.scrollToItem(d.pageCount - 1) } }; true }
                else -> false
            }
        }
        onDispose { app.keyHandler = null }
    }

    Column(Modifier.fillMaxSize()) {
        // --- Toolbar ---
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(Icons.Rounded.ViewSidebar, "Page thumbnails", tab.thumbs) { tab.thumbs = !tab.thumbs }
                VerticalDivider(Modifier.height(24.dp).padding(horizontal = 6.dp))
                if (doc != null) PageField(tab.list.firstVisibleItemIndex, doc.pageCount) { p -> scope.launch { tab.list.scrollToItem(p) } }
                Spacer(Modifier.width(8.dp))
                ToolIcon(Icons.Rounded.ZoomOut, "Zoom out (Ctrl −)") { stepZoom(-1) }
                Text("${(tab.zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(48.dp).clickable { setZoom(1f) }, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                ToolIcon(Icons.Rounded.ZoomIn, "Zoom in (Ctrl +)") { stepZoom(1) }
                ToolIcon(Icons.Rounded.FitScreen, "Fit width (Ctrl 0)") { setZoom(1f) }
                Spacer(Modifier.weight(1f))
                tab.busy?.let { Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 12.dp)) }
                if (tab.notebook != null) {
                    ToolIcon(Icons.Rounded.PostAdd, "Add page") {
                        Notebooks.addPage(tab.file)?.let { i ->
                            tab.reload++
                            scope.launch { delay(300); tab.list.animateScrollToItem(i.pages - 1) }
                        }
                    }
                }
                ToolIcon(Icons.Rounded.Search, "Find (Ctrl F)", tab.searching) { tab.searching = !tab.searching }
                ToolIcon(Icons.Rounded.Draw, "Draw and annotate", tab.markup) { tab.markup = !tab.markup }
                ThemeButton(tab)
                if (tab.notebook == null) ToolIcon(Icons.Rounded.ViewModule, "Organise pages") { app.add(OrganizeTab(listOf(tab.file))) }
                ToolIcon(Icons.Rounded.Print, "Print (Ctrl P)") { doc?.let { d -> scope.launch { d.print(tab.title) } } }
                if (!tab.ink.isEmpty) {
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = ::saveMarkup, enabled = tab.busy == null) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (tab.notebook != null) "Export PDF" else "Save markup")
                    }
                }
            }
        }
        if (tab.markup) MarkupBar(tab.ink)
        if (tab.searching) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    OutlinedTextField(
                        tab.query, { tab.query = it },
                        singleLine = true,
                        placeholder = { Text("Find in document") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { stepHit(1) }),
                        modifier = Modifier.width(360.dp).focusRequester(focus).onFocusChanged { searchFocused = it.isFocused }
                    )
                    Spacer(Modifier.width(12.dp))
                    val total = tab.hits.values.sumOf { it.size }
                    Text(
                        when {
                            tab.query.trim().length < 2 -> ""
                            total == 0 -> "No matches yet"
                            else -> "${tab.activeHit + 1} of $total"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    ToolIcon(Icons.Rounded.KeyboardArrowUp, "Previous match") { stepHit(-1) }
                    ToolIcon(Icons.Rounded.KeyboardArrowDown, "Next match (Enter)") { stepHit(1) }
                    Spacer(Modifier.weight(1f))
                    ToolIcon(Icons.Rounded.Close, "Close (Esc)") { tab.searching = false }
                }
            }
        }
        HorizontalDivider()

        when {
            tab.needsPassword -> PasswordPrompt(password, { password = it }) { tab.needsPassword = false; tab.reload++ }
            tab.error != null -> Message("Couldn't open this PDF", tab.error!!)
            doc == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> Row(Modifier.fillMaxSize()) {
                if (tab.thumbs) Thumbnails(tab, doc)
                Pages(tab, doc, onNote = { noteAt = it }, onZoom = { factor -> setZoom(tab.zoom * factor) })
            }
        }
    }

    noteAt?.let { (page, x, y) ->
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { noteAt = null },
            title = { Text("Add text") },
            text = {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(text, { text = it }, modifier = Modifier.focusRequester(focus).fillMaxWidth())
            },
            confirmButton = { Button({ tab.ink.addNote(page, x, y, text); noteAt = null }) { Text("Add") } },
            dismissButton = { TextButton({ noteAt = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Pages(tab: PdfTab, doc: PdfFile, onNote: (Triple<Int, Float, Float>) -> Unit, onZoom: (Float) -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            // Ctrl + wheel zooms (before the list gets to scroll).
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { e ->
                if (e.keyboardModifiers.isCtrlPressed || e.keyboardModifiers.isMetaPressed) {
                    val dy = e.changes.first().scrollDelta.y
                    if (dy != 0f) onZoom(if (dy < 0) 1.1f else 1 / 1.1f)
                    e.changes.forEach { it.consume() }
                }
            }
    ) {
        val viewport = maxWidth
        val base = min(viewport - 64.dp, 980.dp).coerceAtLeast(200.dp)
        val pageW = base * tab.zoom
        val contentW = max(viewport, pageW + 64.dp)
        val h = rememberScrollState()
        Box(Modifier.fillMaxSize().horizontalScroll(h)) {
            LazyColumn(
                state = tab.list,
                modifier = Modifier.width(contentW).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(doc.pageCount, key = { it }) { i -> PageView(tab, doc, i, pageW, onNote) }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(tab.list), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        if (contentW > viewport) HorizontalScrollbar(rememberScrollbarAdapter(h), Modifier.align(Alignment.BottomCenter).fillMaxWidth())
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PageView(tab: PdfTab, doc: PdfFile, index: Int, width: androidx.compose.ui.unit.Dp, onNote: (Triple<Int, Float, Float>) -> Unit) {
    val density = LocalDensity.current
    // Render in 128 px steps so small zoom nudges reuse the same bitmap.
    val px = with(density) { width.toPx() }.let { ((it / 128f).roundToInt().coerceAtLeast(1) * 128).coerceAtMost(4096) }
    var image by remember(index) { mutableStateOf(doc.cached(index, px) ?: doc.anyCached(index)) }
    LaunchedEffect(index, px, doc) {
        if (image != null && doc.cached(index, px) == null) delay(90) // let a zoom gesture settle
        image = doc.render(index, px)
    }
    val ink = tab.ink
    val measurer = rememberTextMeasurer()
    val theme = tab.theme
    val hits = tab.hits[index]
    val accent = MaterialTheme.colorScheme.primary
    var hover by remember { mutableStateOf<Offset?>(null) }
    val aspect = doc.aspect(index)

    Box(
        Modifier
            .width(width)
            .aspectRatio(aspect)
            .shadow(3.dp, RoundedCornerShape(2.dp))
            .background(theme.paper)
    ) {
        image?.let {
            Image(it, "Page ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = theme.filter, filterQuality = FilterQuality.Medium)
        }
        if (hits != null) Canvas(Modifier.matchParentSize()) {
            hits.forEach { r ->
                drawRect(Color(0xFFFFD60A).copy(alpha = 0.4f), Offset(r.left * size.width, r.top * size.height), Size(r.width * size.width, r.height * size.height))
            }
        }
        val marks = ink.pages[index]
        if (!marks.isNullOrEmpty()) {
            val hlBlend = if (theme == PageTheme.Night) BlendMode.Screen else BlendMode.Multiply
            Canvas(Modifier.matchParentSize().graphicsLayer { blendMode = hlBlend }) { drawMarks(marks, null, highlights = true) }
            Canvas(Modifier.matchParentSize().graphicsLayer { }) { drawMarks(marks, measurer, highlights = false) }
        }
        if (ink.live?.page == index) {
            Canvas(Modifier.matchParentSize().graphicsLayer { }) {
                ink.liveVersion
                ink.live?.let { drawLive(it) }
            }
        }
        if (tab.markup) {
            Canvas(
                Modifier
                    .matchParentSize()
                    .pointerHoverIcon(if (ink.tool == InkTool.Text) PointerIcon.Text else PointerIcon.Crosshair)
                    .onPointerEvent(PointerEventType.Move) { hover = it.changes.first().position }
                    .onPointerEvent(PointerEventType.Exit) { hover = null }
                    .pointerInput(index, aspect) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val right = currentEvent.buttons.isSecondaryPressed
                            fun norm(p: Offset) = Offset(p.x / size.width, p.y / size.height)
                            val start = norm(down.position)
                            if (ink.tool == InkTool.Text && !right) {
                                onNote(Triple(index, start.x, start.y)); return@awaitEachGesture
                            }
                            val erasing = ink.tool == InkTool.Eraser || right
                            if (erasing) {
                                ink.beginBatch(); ink.erase(index, start.x, start.y, aspect)
                            } else ink.begin(index, start.x, start.y, aspect)
                            down.consume()
                            var last = start
                            var anchor = down.position
                            var anchorClock = System.currentTimeMillis()
                            var snapped = erasing
                            while (true) {
                                val e = if (!snapped) {
                                    // Hold still to straighten into a line or shape.
                                    val remaining = anchorClock + HoldToSnapMillis - System.currentTimeMillis()
                                    if (remaining <= 0) null else withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                } else awaitPointerEvent()
                                if (e == null) {
                                    snapped = true; ink.snapLive(); continue
                                }
                                val c = e.changes.first()
                                if (!c.pressed) {
                                    if (erasing) ink.endBatch() else ink.end()
                                    break
                                }
                                val straight = e.keyboardModifiers.isShiftPressed
                                for (hs in c.historical) {
                                    val p = norm(hs.position)
                                    if (erasing) ink.eraseAlong(index, last.x, last.y, p.x, p.y, aspect) else ink.extend(p.x, p.y, straight)
                                    last = p
                                }
                                val p = norm(c.position)
                                if (erasing) ink.eraseAlong(index, last.x, last.y, p.x, p.y, aspect) else ink.extend(p.x, p.y, straight)
                                last = p
                                hover = c.position
                                if ((c.position - anchor).getDistance() > 6.dp.toPx()) {
                                    anchor = c.position; anchorClock = System.currentTimeMillis()
                                } else if (!snapped && System.currentTimeMillis() - anchorClock >= HoldToSnapMillis) {
                                    snapped = true; ink.snapLive()
                                }
                                c.consume()
                            }
                        }
                    }
            ) {
                val h = hover ?: return@Canvas
                if (ink.tool == InkTool.Eraser) {
                    val r = ink.eraserSize * size.width
                    drawCircle(Color.White.copy(alpha = 0.35f), r, h)
                    drawCircle(Color.Black.copy(alpha = 0.55f), r, h, style = Stroke(1.dp.toPx()))
                } else if (ink.tool != InkTool.Text) {
                    val r = (ink.width * size.width * (if (ink.tool == InkTool.Highlighter) 4f else 1f) / 2).coerceAtLeast(2.dp.toPx())
                    drawCircle(Color(ink.color).copy(alpha = 0.45f), r, h)
                }
            }
        }
    }
}

@Composable
private fun Thumbnails(tab: PdfTab, doc: PdfFile) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    val current = tab.list.firstVisibleItemIndex
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.width(168.dp).fillMaxHeight()) {
        Box {
            LazyColumn(state = state, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                items(doc.pageCount, key = { it }) { i ->
                    var img by remember(i) { mutableStateOf(doc.cached(i, 256)) }
                    LaunchedEffect(i) { if (img == null) img = doc.render(i, 256) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { scope.launch { tab.list.scrollToItem(i) } }) {
                        Box(
                            Modifier.width(120.dp).aspectRatio(doc.aspect(i)).background(Color.White)
                                .border(if (i == current) 2.dp else 1.dp, if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                        }
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

@Composable
private fun MarkupBar(ink: DeskInk) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            InkTool.entries.forEach { t ->
                val icon = when (t) {
                    InkTool.Pen -> Icons.Rounded.Edit
                    InkTool.Highlighter -> Icons.Rounded.BorderColor
                    InkTool.Eraser -> Icons.Rounded.CleaningServices
                    InkTool.Text -> Icons.Rounded.TextFields
                }
                ToolIcon(icon, t.label + if (t == InkTool.Eraser) " (or right-drag)" else "", ink.tool == t) { ink.tool = t }
            }
            VerticalDivider(Modifier.height(24.dp).padding(horizontal = 8.dp))
            if (ink.tool == InkTool.Eraser) {
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(ink.eraseWhole, { ink.eraseWhole = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Whole strokes") }
                    SegmentedButton(!ink.eraseWhole, { ink.eraseWhole = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Partial") }
                }
                Spacer(Modifier.width(12.dp))
                Text("Size", style = MaterialTheme.typography.labelLarge)
                Slider(ink.eraserSize, { ink.eraserSize = it }, valueRange = 0.006f..0.05f, modifier = Modifier.width(160.dp).padding(horizontal = 8.dp))
                TextButton({ ink.clearAll() }, enabled = !ink.isEmpty) { Text("Clear all") }
            } else {
                DeskInk.Palette.forEach { c ->
                    val sel = ink.color == c
                    Box(
                        Modifier.padding(horizontal = 3.dp).size(if (sel) 26.dp else 22.dp).clip(CircleShape).background(Color(c))
                            .border(2.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable { ink.color = c }
                    )
                }
                if (ink.tool != InkTool.Text) {
                    Spacer(Modifier.width(12.dp))
                    Text("Size", style = MaterialTheme.typography.labelLarge)
                    Slider(ink.width, { ink.width = it }, valueRange = 0.0012f..0.014f, modifier = Modifier.width(160.dp).padding(horizontal = 8.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Text("Hold still to straighten · Shift for straight lines", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            ToolIcon(Icons.AutoMirrored.Rounded.Undo, "Undo (Ctrl Z)", enabled = ink.canUndo) { ink.undo() }
            ToolIcon(Icons.AutoMirrored.Rounded.Redo, "Redo (Ctrl Y)", enabled = ink.canRedo) { ink.redo() }
        }
    }
}

@Composable
private fun ThemeButton(tab: PdfTab) {
    ToolIcon(Icons.Rounded.Palette, "Page colour: ${tab.theme.label}") {
        tab.theme = PageTheme.entries[(tab.theme.ordinal + 1) % PageTheme.entries.size]
    }
}

@Composable
private fun PageField(current: Int, count: Int, onGo: (Int) -> Unit) {
    var text by remember(current) { mutableStateOf((current + 1).toString()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            text, { text = it.filter(Char::isDigit).take(6) },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { text.toIntOrNull()?.let { onGo((it - 1).coerceIn(0, count - 1)) } }),
            modifier = Modifier.width(52.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(vertical = 6.dp)
        )
        Text(" / $count", style = MaterialTheme.typography.labelLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolIcon(icon: ImageVector, desc: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(), { PlainTooltip { Text(desc) } }, rememberTooltipState()) {
        if (selected) {
            IconToggleButton(true, { onClick() }, enabled = enabled, colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconToggleButtonColors()) {
                Icon(icon, desc)
            }
        } else {
            IconButton(onClick, enabled = enabled) { Icon(icon, desc) }
        }
    }
}

@Composable
fun Message(title: String, detail: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PasswordPrompt(value: String, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Password protected", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value, onChange, singleLine = true, label = { Text("Password") },
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            keyboardActions = KeyboardActions(onDone = { onSubmit() })
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(onSubmit) { Text("Unlock") }
    }
}

