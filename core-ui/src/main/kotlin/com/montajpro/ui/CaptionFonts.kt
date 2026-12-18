package com.montajpro.ui

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import java.util.concurrent.ConcurrentHashMap

/** Where the file of a caption font is. */
sealed interface FontSource {
    /** A font resource of the app, used by its own interface too. */
    data class Resources(@FontRes val regular: Int, @FontRes val bold: Int) : FontSource

    /** A family under assets/fonts, made bold by a second file or by its weight axis. */
    data class Asset(val hasBoldFile: Boolean, val hasWeightAxis: Boolean) : FontSource

    /** A font the user imported, kept in the app's own storage. */
    data class File(val path: String) : FontSource
}

/** Fonts offered for captions. All are bundled under the SIL Open Font License. */
data class CaptionFont(
    /** Stored in projects, so it never changes. */
    val id: String,
    val label: String,
    val source: FontSource,
)

object CaptionFonts {
    private val resources = listOf(
        CaptionFont("cairo", "Cairo", FontSource.Resources(R.font.cairo_regular, R.font.cairo_bold)),
        CaptionFont("tajawal", "Tajawal", FontSource.Resources(R.font.tajawal_regular, R.font.tajawal_bold)),
        CaptionFont("amiri", "Amiri", FontSource.Resources(R.font.amiri_regular, R.font.amiri_bold)),
        CaptionFont("reemkufi", "Reem Kufi", FontSource.Resources(R.font.reemkufi_regular, R.font.reemkufi_bold)),
        // Lalezar ships a single weight.
        CaptionFont("lalezar", "Lalezar", FontSource.Resources(R.font.lalezar_regular, R.font.lalezar_regular)),
    )

    private val bundled: List<CaptionFont> = resources + BUNDLED_FONTS.map {
        CaptionFont(it.id, it.label, FontSource.Asset(it.hasBoldFile, it.hasWeightAxis))
    }

    /** The bundled fonts first, then the user's own, newest last. */
    val all: List<CaptionFont> get() = bundled + UserFonts.fonts.value

    fun byId(id: String): CaptionFont = all.firstOrNull { it.id == id } ?: bundled.first()
}

/** Fonts the user imports from their phone. Ids start with [PREFIX] and never change. */
object UserFonts {
    const val PREFIX = "user:"
    private const val MAX_BYTES = 20L * 1024 * 1024
    private val extensions = setOf("ttf", "otf")

    private val state = kotlinx.coroutines.flow.MutableStateFlow<List<CaptionFont>>(emptyList())
    val fonts: kotlinx.coroutines.flow.StateFlow<List<CaptionFont>> = state

    private fun folder(context: Context) = java.io.File(context.filesDir, "fonts").apply { mkdirs() }

    /** Reads the imported fonts from storage. Cheap, so it is safe to call at start-up. */
    fun refresh(context: Context) {
        state.value = folder(context).listFiles().orEmpty()
            .filter { it.isFile && it.extension.lowercase() in extensions }
            .sortedBy { it.lastModified() }
            .map { CaptionFont(PREFIX + it.nameWithoutExtension, it.nameWithoutExtension, FontSource.File(it.absolutePath)) }
    }

    /** Copies a font file into the app. Returns the new font, or null if it is not a font the phone can read. */
    fun import(context: Context, uri: android.net.Uri): CaptionFont? {
        val display = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: "font"
        val extension = display.substringAfterLast('.', "ttf").lowercase().takeIf { it in extensions } ?: "ttf"
        val base = display.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifEmpty { "font" }
        var name = base
        var n = 2
        while (java.io.File(folder(context), "$name.ttf").exists() || java.io.File(folder(context), "$name.otf").exists()) name = "$base ${n++}"
        val target = java.io.File(folder(context), "$name.$extension")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) error("too big")
                        out.write(buffer, 0, read)
                    }
                }
            } != null
        }.getOrDefault(false)
        val readable = copied && runCatching { android.graphics.Typeface.Builder(target).build() != null }.getOrDefault(false)
        if (!readable) {
            target.delete()
            return null
        }
        refresh(context)
        return state.value.firstOrNull { it.id == PREFIX + name }
    }

    fun remove(context: Context, font: CaptionFont) {
        val source = font.source as? FontSource.File ?: return
        java.io.File(source.path).delete()
        CaptionTypefaces.forget(font.id)
        refresh(context)
    }
}

/** The typefaces behind [CaptionFonts], the same for the editor's previews and for the renderer. */
object CaptionTypefaces {
    private const val REGULAR_WEIGHT = 400
    private const val BOLD_WEIGHT = 700

    private val cache = ConcurrentHashMap<String, Typeface>()

    fun load(context: Context, font: CaptionFont, bold: Boolean): Typeface =
        cache.getOrPut("${font.id}:$bold") {
            val loaded = when (val source = font.source) {
                is FontSource.Resources ->
                    ResourcesCompat.getFont(context, if (bold) source.bold else source.regular)

                is FontSource.Asset -> {
                    val suffix = if (bold && source.hasBoldFile) "-bold" else ""
                    val builder = Typeface.Builder(context.assets, "fonts/${font.id}$suffix.ttf")
                    // A variable font's default instance may be a thin one, so a weight is always set.
                    if (source.hasWeightAxis) {
                        builder.setFontVariationSettings("'wght' ${if (bold) BOLD_WEIGHT else REGULAR_WEIGHT}")
                    }
                    builder.build()
                }

                // A removed or broken file falls back to Cairo rather than stopping an export.
                is FontSource.File -> runCatching {
                    val base = Typeface.Builder(java.io.File(source.path)).build()
                    if (base != null && bold) Typeface.create(base, Typeface.BOLD) else base
                }.getOrNull() ?: load(context, CaptionFonts.byId("cairo"), bold)
            }
            checkNotNull(loaded) { "Bundled font ${font.id} is missing" }
        }

    fun forget(id: String) {
        cache.remove("$id:true")
        cache.remove("$id:false")
    }
}
