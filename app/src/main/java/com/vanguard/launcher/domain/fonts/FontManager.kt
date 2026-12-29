package com.vanguard.launcher.domain.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.text.font.FontFamily
import com.vanguard.launcher.data.model.FontPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages curated launcher fonts and securely imports custom `.ttf` / `.otf` fonts via SAF.
 * Validates font magic bytes and enforces a 10 MB size ceiling to prevent memory abuse.
 */
class FontManager(private val context: Context) {

    private val customFamilyCache = ConcurrentHashMap<String, FontFamily>()

    private val fontsDir: File
        get() = File(context.filesDir, "fonts").apply { mkdirs() }

    fun resolveFontFamily(preset: FontPreset, customFileName: String?): FontFamily {
        return when (preset) {
            FontPreset.SYSTEM -> FontFamily.Default
            FontPreset.SANS -> FontFamily.SansSerif
            FontPreset.SERIF -> FontFamily.Serif
            FontPreset.MONO -> FontFamily.Monospace
            FontPreset.ROUNDED -> FontFamily.Cursive
            FontPreset.CUSTOM -> {
                if (customFileName.isNullOrBlank()) return FontFamily.Default
                customFamilyCache[customFileName] ?: loadCustomFont(customFileName) ?: FontFamily.Default
            }
        }
    }

    private fun loadCustomFont(fileName: String): FontFamily? {
        val safeName = File(fileName).name
        val target = File(fontsDir, safeName)
        if (!target.exists() || !target.canonicalPath.startsWith(fontsDir.canonicalPath)) {
            return null
        }
        return runCatching {
            val typeface = Typeface.createFromFile(target)
            FontFamily(typeface).also { customFamilyCache[safeName] = it }
        }.getOrNull()
    }

    fun listImportedFonts(): List<String> {
        return fontsDir.listFiles()
            ?.filter { it.isFile && (it.extension.equals("ttf", true) || it.extension.equals("otf", true)) }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
    }

    suspend fun importFontFromUri(uri: Uri, displayName: String?): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val data = stream.readNBytes(MAX_FONT_BYTES + 1)
                if (data.size > MAX_FONT_BYTES) error("Font file exceeds 10 MB limit.")
                data
            } ?: error("Unable to open selected font file.")

            if (!hasValidFontHeader(bytes)) {
                error("File does not have a valid TrueType (.ttf) or OpenType (.otf) header.")
            }

            val ext = if (bytes.size >= 4 && bytes[0] == 'O'.code.toByte() && bytes[1] == 'T'.code.toByte()) {
                "otf"
            } else {
                "ttf"
            }
            val cleanBase = (displayName ?: "custom_font")
                .substringBeforeLast('.')
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
                .take(40)
                .ifBlank { "custom_font" }
            val fileName = "${cleanBase}_${System.currentTimeMillis() % 10000}.$ext"
            val dest = File(fontsDir, fileName)
            dest.writeBytes(bytes)

            // Verify Android's native Typeface parser accepts it
            val tf = runCatching { Typeface.createFromFile(dest) }.getOrNull()
            if (tf == null) {
                dest.delete()
                error("Android could not load this font file.")
            }
            customFamilyCache[fileName] = FontFamily(tf)
            fileName
        }
    }

    private fun hasValidFontHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // TrueType: 00 01 00 00 or 'true' (74 72 75 65); OpenType: 'OTTO' (4F 54 54 4F)
        val isTtf = (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
            (b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65)
        val isOtf = b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F
        return isTtf || isOtf
    }

    companion object {
        private const val MAX_FONT_BYTES = 10 * 1024 * 1024
    }
}
