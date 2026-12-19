package com.montajpro.core.library

import com.montajpro.core.codec.Json

/**
 * The NASA Image and Video Library, which needs no key. A search lists works; the files of one
 * work are listed in a second document, the manifest.
 */
object NasaLibrary {
    const val PAGE_SIZE = 20

    private const val GUIDELINES = "https://www.nasa.gov/nasa-brand-center/images-and-media/"

    val LICENSE = StockLicense(
        label = "NASA media guidelines",
        url = GUIDELINES,
        // NASA asks to be named as the source.
        attributionRequired = true,
        commercialAllowed = true,
        modificationAllowed = true,
    )

    fun searchUrl(query: String, type: StockType, page: Int): String {
        require(type in StockProvider.NASA.types) { "NASA has no $type" }
        val media = when (type) {
            StockType.VIDEO -> "video"
            StockType.PHOTO -> "image"
            else -> "audio"
        }
        return StockUrls.query(
            "https://images-api.nasa.gov/search",
            listOf(
                "q" to query.trim().take(200),
                "media_type" to media,
                "page" to page.toString(),
                "page_size" to PAGE_SIZE.toString(),
            ),
        )
    }

    fun parse(json: String, type: StockType, page: Int): StockPage {
        val collection = Json.parse(json).obj()["collection"].obj()
        val items = collection["items"].list().mapNotNull { item(it.obj(), type) }
        val hasMore = collection["links"].list().any { it.obj().text("rel") == "next" }
        return StockPage(items, page, hasMore)
    }

    private fun item(entry: Map<*, *>, type: StockType): StockItem? {
        val data = entry["data"].list().firstOrNull().obj()
        val id = data.text("nasa_id").ifEmpty { return null }
        val manifest = StockUrls.secure(entry.text("href")) ?: return null
        val thumbnail = entry["links"].list().map { it.obj() }
            .filter { it.text("render") == "image" }
            .minByOrNull { rank(it.text("href"), listOf("~thumb.", "~small.", "~medium.")) }
            ?.let { StockUrls.secure(it.text("href")) }
        // NASA also shows works that belong to others; their owner is named instead of NASA.
        val creator = listOf("photographer", "secondary_creator").map { data.text(it) }
            .firstOrNull { it.isNotEmpty() }
            ?: data.text("center").let { if (it.isEmpty()) "NASA" else "NASA/$it" }
        return StockItem(
            provider = StockProvider.NASA,
            id = id,
            type = type,
            title = data.text("title").ifEmpty { id },
            creator = creator,
            license = LICENSE,
            sourcePage = "https://images.nasa.gov/details/" + StockUrls.encode(id),
            thumbnailUrl = thumbnail,
            fileUrl = null,
            manifestUrl = manifest,
        )
    }

    /** The manifest is a plain list of addresses. */
    fun parseManifest(json: String): List<String> {
        val root = Json.parse(json)
        // images-assets.nasa.gov serves a bare list; images-api.nasa.gov/asset wraps it.
        val entries = root as? List<*>
            ?: root.obj()["collection"].obj()["items"].list().map { it.obj().text("href") }
        return entries.mapNotNull { StockUrls.secure(it as? String) }
    }

    /**
     * The rendition to put on the timeline: large enough for a phone video, and not the original,
     * which can be gigabytes. Returns null when no file of a playable format is listed.
     */
    fun downloadFile(files: List<String>, type: StockType): String? = choose(
        files, type,
        video = listOf("~medium.", "~large.", "~mobile.", "~small.", "~orig."),
        photo = listOf("~large.", "~medium.", "~orig.", "~small."),
        sound = listOf("~128k.", "~orig.", "~64k."),
    )

    /** A lighter rendition to watch or listen to before downloading. */
    fun previewFile(files: List<String>, type: StockType): String? = choose(
        files, type,
        video = listOf("~preview.", "~mobile.", "~small.", "~medium.", "~large.", "~orig."),
        photo = listOf("~medium.", "~large.", "~small.", "~orig."),
        sound = listOf("~128k.", "~64k.", "~orig."),
    )

    private fun choose(
        files: List<String>,
        type: StockType,
        video: List<String>,
        photo: List<String>,
        sound: List<String>,
    ): String? {
        val (order, extensions) = when (type) {
            StockType.VIDEO -> video to setOf("mp4", "m4v")
            StockType.PHOTO -> photo to setOf("jpg", "jpeg", "png")
            else -> sound to setOf("mp3", "m4a", "wav")
        }
        return files
            .filter { StockFiles.extensionOf(it) in extensions }
            .filter { type == StockType.PHOTO || "~thumb" !in it }
            .minByOrNull { rank(it, order) }
    }

    private fun rank(url: String, order: List<String>): Int =
        order.indexOfFirst { url.contains(it, ignoreCase = true) }.let { if (it < 0) order.size else it }
}
