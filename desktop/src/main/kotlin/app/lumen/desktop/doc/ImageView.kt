package app.lumen.desktop.doc

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.loadSvgPainter
import androidx.compose.ui.unit.dp
import app.lumen.desktop.AppState
import app.lumen.desktop.ImageTab
import app.lumen.desktop.OtherTab
import app.lumen.desktop.Platform
import app.lumen.desktop.TextTab
import app.lumen.desktop.kindIcon
import app.lumen.desktop.pdf.Message
import app.lumen.desktop.pdf.ToolIcon
import app.lumen.reader.core.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Pictures (PNG, JPEG, WebP, GIF, BMP, TIFF, SVG): wheel to zoom, drag to pan, double-click to fit. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ImageView(tab: ImageTab, app: AppState) {
    val density = LocalDensity.current
    var painter by remember { mutableStateOf<Painter?>(null) }
    var info by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var rotation by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(tab.file) {
        runCatching {
            withContext(Dispatchers.IO) {
                val bytes = tab.file.readBytes()
                if (tab.file.extension.lowercase() == "svg") loadSvgPainter(bytes.inputStream(), density) to "Vector image"
                else {
                    // Skia decodes PNG, JPEG, WebP, GIF and BMP; ImageIO covers TIFF and the rest.
                    val img = runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                        ?: javax.imageio.ImageIO.read(bytes.inputStream())?.toComposeImageBitmap()
                        ?: error("This image format isn't supported")
                    BitmapPainter(img, filterQuality = FilterQuality.High) to "${img.width} × ${img.height} px"
                }
            }
        }.onSuccess { (p, i) -> painter = p; info = i + " · " + size(tab.file.length()) }
            .onFailure { error = it.message ?: "This image couldn't be opened" }
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(Icons.Rounded.ZoomOut, "Zoom out") { scale = (scale / 1.25f).coerceAtLeast(0.1f) }
                Text("${(scale * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(52.dp))
                ToolIcon(Icons.Rounded.ZoomIn, "Zoom in") { scale = (scale * 1.25f).coerceAtMost(20f) }
                ToolIcon(Icons.Rounded.FitScreen, "Fit (double-click)") { scale = 1f; offset = Offset.Zero }
                ToolIcon(Icons.Rounded.RotateRight, "Rotate view") { rotation = (rotation + 90f) % 360f }
                Spacer(Modifier.weight(1f))
                Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                ToolIcon(Icons.Rounded.OpenInNew, "Open in your default app") { Platform.openExternally(tab.file) }
            }
        }
        HorizontalDivider()
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .onPointerEvent(PointerEventType.Scroll) { e ->
                    val dy = e.changes.first().scrollDelta.y
                    if (dy != 0f) scale = (scale * if (dy < 0) 1.15f else 1 / 1.15f).coerceIn(0.1f, 20f)
                }
                .pointerInput(Unit) { detectDragGestures { _, d -> offset += d } }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero }) },
            contentAlignment = Alignment.Center
        ) {
            when {
                error != null -> Message("Couldn't open ${tab.file.name}", error!!)
                painter == null -> CircularProgressIndicator()
                else -> Image(
                    painter!!, tab.file.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(24.dp).graphicsLayer {
                        scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y; rotationZ = rotation
                    }
                )
            }
        }
    }
}

/** Files Lumen doesn't show itself (web pages, video, audio, archives…): hand them to the right app. */
@Composable
fun OtherView(tab: OtherTab, app: AppState) {
    val (icon, tint) = kindIcon(tab.kind)
    Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(if (tab.kind == FileKind.Unknown) Icons.AutoMirrored.Rounded.InsertDriveFile else icon, null, Modifier.size(40.dp), tint = tint)
        }
        Spacer(Modifier.height(16.dp))
        Text(tab.file.name, style = MaterialTheme.typography.titleLarge)
        Text("${tab.kind.label} · ${size(tab.file.length())}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Row {
            Button({ if (!Platform.openExternally(tab.file)) app.toast("No app is set up to open this file") }) {
                Icon(Icons.Rounded.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(if (tab.kind == FileKind.Html) "Open in browser" else "Open with default app")
            }
            Spacer(Modifier.width(12.dp))
            if (tab.kind == FileKind.Html || tab.kind == FileKind.Svg) {
                FilledTonalButton({ app.add(TextTab(tab.file, FileKind.Code)) }) {
                    Icon(Icons.Rounded.Code, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Edit source")
                }
                Spacer(Modifier.width(12.dp))
            }
            FilledTonalButton({ tab.file.parentFile?.let { Platform.openExternally(it) } }) {
                Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Show in folder")
            }
        }
    }
}

fun size(bytes: Long): String = when {
    bytes >= 1 shl 30 -> "%.1f GB".format(bytes / (1 shl 30).toDouble())
    bytes >= 1 shl 20 -> "%.1f MB".format(bytes / (1 shl 20).toDouble())
    bytes >= 1 shl 10 -> "%.0f KB".format(bytes / (1 shl 10).toDouble())
    else -> "$bytes bytes"
}
