package com.montajpro.core.library

import com.montajpro.core.codec.Json

/**
 * Openverse: openly licensed pictures and sound gathered from many sites. Searching needs no key;
 * anonymous callers get at most 20 results a page and a daily allowance per address.
 */
object Openverse {
    const val PAGE_SIZE = 20

    fun searchUrl(query: String, type: StockType, page: Int, commercialOnly: Boolean): String {
        require(type in StockProvider.OPENVERSE.types) { "Openverse has no $type" }
        val path = if (type == StockType.PHOTO) "images" else "audio"
        val parameters = buildList {
            add("q" to query.trim().take(200))
            add("page" to page.toString())
            add("page_size" to PAGE_SIZE.toString())
            // Editing a file changes it, so works that forbid changes are never offered.
            add("license_type" to if (commercialOnly) "commercial,modification" else "modification")
            add("mature" to "false")
            if (type == StockType.MUSIC) add("category" to "music")
            // Freesound, where the sound effects are, files nothing under a category, so asking for
            // the sound_effect category finds nothing. The shelf asks for that source instead.
            if (type == StockType.SOUND) add("source" to "freesound")
        }
        return StockUrls.query("https://api.openverse.org/v1/$path/", parameters)
    }

    /** Throws [com.montajpro.core.codec.JsonFormatException] when the answer is not JSON. */
    fun parse(json: String, type: StockType): StockPage {
        val root = Json.parse(json).obj()
        val items = root["results"].list().mapNotNull { item(it.obj(), type) }
        val page = root.number("page").toInt().coerceAtLeast(1)
        return StockPage(items, page, hasMore = page < root.number("page_count"))
    }

    private fun item(entry: Map<*, *>, type: StockType): StockItem? {
        val id = entry.text("id").ifEmpty { return null }
        val file = StockUrls.secure(entry.text("url")) ?: return null
        // Vector and layered pictures cannot be put on the timeline.
        val fileType = entry.text("filetype").lowercase()
        if (type == StockType.PHOTO && fileType in setOf("svg", "gif", "tif", "tiff", "xcf", "pdf")) return null
        if (entry["mature"] == true) return null
        val license = license(entry.text("license"), entry.text("license_version"), entry.text("license_url"))
            ?: return null
        return StockItem(
            provider = StockProvider.OPENVERSE,
            id = id,
            type = type,
            title = entry.text("title").ifEmpty { id },
            creator = entry.text("creator"),
            license = license,
            sourcePage = StockUrls.secure(entry.text("foreign_landing_url")) ?: file,
            thumbnailUrl = StockUrls.secure(entry.text("thumbnail")),
            fileUrl = file,
            durationMs = entry.number("duration"),
            width = entry.number("width").toInt(),
            height = entry.number("height").toInt(),
            sizeBytes = entry.number("filesize"),
            creditLine = entry.text("attribution").ifEmpty { null },
        )
    }

    /** Null for a license this app cannot explain to the user. */
    fun license(code: String, version: String, url: String): StockLicense? {
        val id = code.lowercase()
        val known = setOf("cc0", "pdm", "by", "by-sa", "by-nd", "by-nc", "by-nc-sa", "by-nc-nd", "sampling+", "nc-sampling+")
        if (id !in known) return null
        val label = when (id) {
            "cc0" -> "CC0"
            "pdm" -> "Public domain"
            else -> "CC ${id.uppercase()} $version".trim()
        }
        val parts = id.split('-')
        return StockLicense(
            label = label,
            url = StockUrls.secure(url).orEmpty(),
            attributionRequired = id != "cc0" && id != "pdm",
            commercialAllowed = "nc" !in parts,
            modificationAllowed = "nd" !in parts,
            shareAlike = "sa" in parts,
        )
    }
}
