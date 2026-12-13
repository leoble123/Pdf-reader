package app.lumen.reader.rich

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.kxml2.io.KXmlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/** Lumen for PC copy of the Android Archive: kXML instead of android.util.Xml, ImageIO for pictures. */
/** Thread-safe random access to a zip-based document (OOXML, ODF, EPUB). */
class Archive(file: File) : Closeable {
    private val zip = ZipFile(file)
    private val lock = Mutex()

    fun exists(path: String) = zip.getEntry(path) != null

    fun text(path: String): String? = zip.getEntry(path)?.let { e ->
        zip.getInputStream(e).use { it.readBytes() }.let { bytes ->
            if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            else String(bytes, Charsets.UTF_8)
        }
    }

    fun <T> stream(path: String, block: (InputStream) -> T): T? =
        zip.getEntry(path)?.let { e -> zip.getInputStream(e).use(block) }

    fun parser(path: String): XmlPullParser? {
        val e = zip.getEntry(path) ?: return null
        val bytes = zip.getInputStream(e).use { it.readBytes() }
        return KXmlParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bytes.inputStream(), null)
        }
    }

    /** Lazily decodes an embedded image, downsampled to roughly [maxWidth] pixels. */
    fun imageLoader(path: String): (suspend (Int) -> ImageBitmap?)? {
        if (zip.getEntry(path) == null) return null
        return { maxWidth ->
            withContext(Dispatchers.IO) {
                lock.withLock {
                    runCatching {
                        val bytes = zip.getInputStream(zip.getEntry(path)).use { it.readBytes() }
                        val img = javax.imageio.ImageIO.read(bytes.inputStream()) ?: return@runCatching null
                        val scaled = if (img.width > maxWidth * 2) {
                            val h = img.height * maxWidth / img.width
                            java.awt.image.BufferedImage(maxWidth, h, java.awt.image.BufferedImage.TYPE_INT_ARGB).also { out ->
                                val g = out.createGraphics()
                                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                                g.drawImage(img, 0, 0, maxWidth, h, null); g.dispose()
                            }
                        } else img
                        scaled.toComposeImageBitmap()
                    }.getOrNull()
                }
            }
        }
    }

    /** OOXML relationship map: Id → resolved target path (or the URL for external targets). */
    fun rels(relsPath: String, baseDir: String): Map<String, Pair<String, Boolean>> {
        val out = HashMap<String, Pair<String, Boolean>>()
        val p = parser(relsPath) ?: return out
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.name == "Relationship") {
                val id = p.getAttributeValue(null, "Id") ?: continue
                val target = p.getAttributeValue(null, "Target") ?: continue
                val external = p.getAttributeValue(null, "TargetMode") == "External"
                out[id] = (if (external) target else resolvePath(baseDir, target)) to external
            }
        }
        return out
    }

    override fun close() = zip.close()

    companion object {
        fun resolvePath(baseDir: String, target: String): String {
            if (target.startsWith("/")) return target.removePrefix("/")
            val parts = ArrayList<String>()
            if (baseDir.isNotEmpty()) parts += baseDir.trim('/').split('/')
            for (seg in target.substringBefore('#').split('/')) {
                when (seg) {
                    "", "." -> Unit
                    ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                    else -> parts += java.net.URLDecoder.decode(seg.replace("+", "%2B"), "UTF-8")
                }
            }
            return parts.joinToString("/")
        }
    }
}
