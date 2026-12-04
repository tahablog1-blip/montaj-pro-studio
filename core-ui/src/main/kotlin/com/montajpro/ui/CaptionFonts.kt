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

    val all: List<CaptionFont> = resources + BUNDLED_FONTS.map {
        CaptionFont(it.id, it.label, FontSource.Asset(it.hasBoldFile, it.hasWeightAxis))
    }

    fun byId(id: String): CaptionFont = all.firstOrNull { it.id == id } ?: all.first()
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
            }
            checkNotNull(loaded) { "Bundled font ${font.id} is missing" }
        }
}
