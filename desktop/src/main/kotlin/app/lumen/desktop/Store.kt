package app.lumen.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

class RecentFile(val path: String, val time: Long, val page: Int) {
    val file get() = File(path)
}

/** Recents and settings, persisted as small JSON files in the data folder. */
class Store(private val dir: File = Platform.dataDir) {
    val recents = mutableStateListOf<RecentFile>()
    var theme by mutableStateOf(ThemeMode.System)
        private set
    var lastPaper by mutableStateOf(app.lumen.reader.notebook.Paper.Lined)

    private val recentsFile get() = File(dir, "recents.json")
    private val settingsFile get() = File(dir, "settings.json")

    init {
        runCatching {
            val arr = JSONArray(recentsFile.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                recents += RecentFile(o.getString("path"), o.getLong("time"), o.optInt("page"))
            }
        }
        runCatching {
            val o = JSONObject(settingsFile.readText())
            theme = ThemeMode.valueOf(o.optString("theme", "System"))
            lastPaper = app.lumen.reader.notebook.Paper.valueOf(o.optString("paper", "Lined"))
        }
    }

    fun record(file: File, page: Int? = null) {
        val path = file.absolutePath
        val old = recents.firstOrNull { it.path == path }
        recents.removeAll { it.path == path }
        recents.add(0, RecentFile(path, System.currentTimeMillis(), page ?: old?.page ?: 0))
        while (recents.size > 40) recents.removeAt(recents.lastIndex)
        save()
    }

    fun forget(path: String) {
        recents.removeAll { it.path == path }
        save()
    }

    fun pageOf(file: File) = recents.firstOrNull { it.path == file.absolutePath }?.page ?: 0

    fun savePage(file: File, page: Int) {
        val i = recents.indexOfFirst { it.path == file.absolutePath }
        if (i >= 0 && recents[i].page != page) {
            recents[i] = RecentFile(recents[i].path, recents[i].time, page)
            save()
        }
    }

    fun updateTheme(t: ThemeMode) {
        theme = t; saveSettings()
    }

    fun updatePaper(p: app.lumen.reader.notebook.Paper) {
        lastPaper = p; saveSettings()
    }

    private fun saveSettings() {
        runCatching { settingsFile.writeText(JSONObject().put("theme", theme.name).put("paper", lastPaper.name).toString()) }
    }

    private fun save() {
        val arr = JSONArray()
        recents.forEach { arr.put(JSONObject().put("path", it.path).put("time", it.time).put("page", it.page)) }
        runCatching { recentsFile.writeText(arr.toString()) }
    }
}
