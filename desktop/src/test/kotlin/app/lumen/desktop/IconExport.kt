package app.lumen.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

/** Writes the Windows icon (PNG-compressed .ico, 16–256 px) used by the launcher. */
class IconExport {
    @Test fun exportIco() {
        val sizes = listOf(16, 24, 32, 48, 64, 128, 256)
        val pngs = sizes.map { s ->
            val scene = ImageComposeScene(s, s, Density(1f)) { Image(LumenIcon, null, Modifier.fillMaxSize()) }
            scene.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes.also { scene.close() }
        }
        val out = ByteArrayOutputStream()
        fun le16(v: Int) { out.write(v and 0xFF); out.write(v shr 8 and 0xFF) }
        fun le32(v: Int) { le16(v and 0xFFFF); le16(v ushr 16) }
        le16(0); le16(1); le16(sizes.size)
        var offset = 6 + 16 * sizes.size
        sizes.forEachIndexed { i, s ->
            out.write(if (s >= 256) 0 else s); out.write(if (s >= 256) 0 else s)
            out.write(0); out.write(0); le16(1); le16(32); le32(pngs[i].size); le32(offset)
            offset += pngs[i].size
        }
        pngs.forEach { out.write(it) }
        File("build/icon").mkdirs()
        File("build/icon/lumen.ico").writeBytes(out.toByteArray())
        File("build/icon/lumen-256.png").writeBytes(pngs.last())
    }
}
