package com.montajpro.core.library

import com.montajpro.core.model.MediaKind

/** The shelves of the free library. */
enum class StockType(val kind: MediaKind) {
    VIDEO(MediaKind.VIDEO),
    PHOTO(MediaKind.IMAGE),
    MUSIC(MediaKind.AUDIO),
    SOUND(MediaKind.AUDIO),
}

/** Services that answer without an account or a key. */
enum class StockProvider(val title: String, val types: Set<StockType>) {
    OPENVERSE("Openverse", setOf(StockType.PHOTO, StockType.MUSIC, StockType.SOUND)),
    NASA("NASA", setOf(StockType.VIDEO, StockType.PHOTO, StockType.SOUND)),
}

/** The terms one file is offered under, as the service states them. */
data class StockLicense(
    /** Short name shown to the user, for example "CC BY 4.0" or "CC0". */
    val label: String,
    val url: String,
    val attributionRequired: Boolean,
    val commercialAllowed: Boolean,
    val modificationAllowed: Boolean,
    /** The condition that derived works carry the same license ("share alike"). */
    val shareAlike: Boolean = false,
)

data class StockItem(
    val provider: StockProvider,
    val id: String,
    val type: StockType,
    val title: String,
    val creator: String,
    val license: StockLicense,
    /** The page that describes the file, for people to read. */
    val sourcePage: String,
    /** A small picture of the file; null for most sounds. */
    val thumbnailUrl: String?,
    /** The file itself, when the search already names it. */
    val fileUrl: String?,
    /** A list of the file's renditions, to be read before downloading. */
    val manifestUrl: String? = null,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    /** Size of the file when the search states it; 0 when unknown. */
    val sizeBytes: Long = 0,
    /** The credit line the service itself proposes. */
    val creditLine: String? = null,
) {
    /** Unique across services, and stable between searches. */
    val key: String get() = "${provider.name}:$id"
}

data class StockPage(val items: List<StockItem>, val page: Int, val hasMore: Boolean)
