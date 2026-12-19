package com.readen.reader.data

import android.content.Context
import com.readen.reader.model.BookTheme
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

data class LoadedCustomTheme(
    val theme: BookTheme,
    val rootDir: File,
)

class ThemeStore(private val context: Context) {
    private val themesRoot = File(context.filesDir, "themes").apply { mkdirs() }

    fun importFromStream(input: InputStream): LoadedCustomTheme {
        val tempDir = File(themesRoot, "import_tmp")
        if (tempDir.exists()) tempDir.deleteRecursively()
        tempDir.mkdirs()

        val canonicalTemp = tempDir.canonicalPath
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val clean = ReadenPackageReader.normalizeRelPath(entry.name)
                    val outFile = File(tempDir, clean)
                    val canonicalOut = outFile.canonicalPath
                    require(canonicalOut.startsWith("$canonicalTemp${File.separator}")) {
                        "Invalid zip entry path: ${entry.name}"
                    }
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { out -> zip.copyTo(out) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val themeFile = File(tempDir, "theme.json")
        require(themeFile.isFile) { "Missing theme.json in .readentheme package" }
        val theme = ReadenPackageReader.parseTheme(JSONObject(themeFile.readText()))

        theme.tilemap?.let { tm ->
            require(ReadenPackageReader.resolveAssetFile(tempDir, tm.src).isFile) {
                "Missing tilemap asset: ${tm.src}"
            }
        }
        theme.fontFile?.let { ff ->
            val lower = ff.lowercase()
            require(lower.endsWith(".ttf") || lower.endsWith(".otf")) {
                "Invalid font_file extension: $ff"
            }
            require(ReadenPackageReader.resolveAssetFile(tempDir, ff).isFile) {
                "Missing font_file asset: $ff"
            }
        }

        val safeId = theme.id.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destDir = File(themesRoot, safeId)
        if (destDir.exists()) destDir.deleteRecursively()
        if (!tempDir.renameTo(destDir)) {
            tempDir.copyRecursively(destDir, overwrite = true)
            tempDir.deleteRecursively()
        }

        return LoadedCustomTheme(theme = theme, rootDir = destDir)
    }

    fun loadTheme(themeId: String?): LoadedCustomTheme? {
        if (themeId.isNullOrBlank()) return null
        val safeId = themeId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = File(themesRoot, safeId)
        val themeFile = File(dir, "theme.json")
        if (!themeFile.isFile) return null
        return runCatching {
            LoadedCustomTheme(
                theme = ReadenPackageReader.parseTheme(JSONObject(themeFile.readText())),
                rootDir = dir,
            )
        }.getOrNull()
    }
}
