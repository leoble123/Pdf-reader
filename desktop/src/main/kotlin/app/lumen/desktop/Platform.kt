package app.lumen.desktop

import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import java.security.MessageDigest

/** OS integration: where data lives, native file dialogs, handing files to other apps. */
object Platform {
    private val os = System.getProperty("os.name").orEmpty().lowercase()
    val isWindows = os.startsWith("windows")
    val isMac = os.startsWith("mac")

    /** %APPDATA%\Lumen, ~/Library/Application Support/Lumen or ~/.local/share/lumen. */
    val dataDir: File by lazy {
        val home = System.getProperty("user.home")
        val dir = when {
            System.getProperty("lumen.data") != null -> File(System.getProperty("lumen.data"))
            isWindows -> File(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", "Lumen")
            isMac -> File(home, "Library/Application Support/Lumen")
            else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "lumen")
        }
        dir.apply { mkdirs() }
    }

    fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

    fun openExternally(file: File): Boolean = runCatching {
        Desktop.getDesktop().open(file); true
    }.getOrDefault(false)

    fun browse(uri: String): Boolean = runCatching {
        Desktop.getDesktop().browse(URI(uri)); true
    }.getOrDefault(false)

    /** Native open dialog. [extensions] narrows the list where the OS dialog supports it. */
    fun chooseFiles(parent: Frame?, title: String, multiple: Boolean = true, extensions: List<String> = emptyList()): List<File> {
        val d = FileDialog(parent, title, FileDialog.LOAD)
        d.isMultipleMode = multiple
        if (extensions.isNotEmpty()) {
            // Windows honours the wildcard file name; macOS and Linux honour the filter.
            if (isWindows) d.file = extensions.joinToString(";") { "*.$it" }
            d.setFilenameFilter { _, name -> extensions.any { name.lowercase().endsWith(".$it") } }
        }
        d.isVisible = true
        return d.files.orEmpty().toList()
    }

    fun chooseSave(parent: Frame?, title: String, suggested: String, dir: File? = null): File? {
        val d = FileDialog(parent, title, FileDialog.SAVE)
        d.file = suggested
        dir?.let { d.directory = it.path }
        d.isVisible = true
        val name = d.file ?: return null
        return File(d.directory, name)
    }
}

/** Writes through a temp file and swaps it in, so a crash mid-save never leaves half a file. */
fun File.writeAtomically(bytes: ByteArray) {
    val tmp = File(parentFile, ".$name.lumen-tmp")
    tmp.writeBytes(bytes)
    if (!tmp.renameTo(this)) {
        // Windows can't rename over an existing file.
        writeBytes(bytes); tmp.delete()
    }
}
