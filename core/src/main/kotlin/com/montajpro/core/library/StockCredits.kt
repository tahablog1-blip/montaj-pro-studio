package com.montajpro.core.library

import com.montajpro.core.codec.Json
import com.montajpro.core.codec.JsonFormatException

/** What must be remembered about one downloaded file, for as long as it may be used. */
data class StockCredit(
    /** Where the downloaded file lives on the device. */
    val uri: String,
    /** Which work of which service it is, to recognise it in later searches. */
    val key: String,
    val type: StockType,
    val title: String,
    val creator: String,
    val provider: StockProvider,
    val license: StockLicense,
    val sourcePage: String,
    val creditLine: String?,
    val downloadedAtMs: Long,
) {
    /** The sentence to publish with a video that uses the file. */
    fun text(): String {
        val base = creditLine?.takeIf { it.isNotBlank() } ?: buildString {
            append('"').append(title).append('"')
            if (creator.isNotEmpty()) append(" by ").append(creator)
            append(" — ").append(license.label)
            if (license.url.isNotEmpty()) append(" (").append(license.url).append(')')
        }
        return "$base\n$sourcePage"
    }

    companion object {
        fun of(item: StockItem, uri: String, atMs: Long) = StockCredit(
            uri = uri,
            key = item.key,
            type = item.type,
            title = item.title,
            creator = item.creator,
            provider = item.provider,
            license = item.license,
            sourcePage = item.sourcePage,
            creditLine = item.creditLine,
            downloadedAtMs = atMs,
        )
    }
}

object StockCredits {
    /** The credits owed for the files at [uris], one paragraph each, without repeats. */
    fun textFor(uris: Collection<String>, credits: List<StockCredit>): String =
        usedBy(uris, credits).filter { it.license.attributionRequired }.joinToString("\n\n") { it.text() }

    fun usedBy(uris: Collection<String>, credits: List<StockCredit>): List<StockCredit> {
        val wanted = uris.toSet()
        return credits.filter { it.uri in wanted }.distinctBy { it.key }
    }

    fun write(credits: List<StockCredit>): String = Json.write(
        mapOf(
            "version" to 1,
            "files" to credits.map {
                mapOf(
                    "uri" to it.uri,
                    "key" to it.key,
                    "type" to it.type.name,
                    "title" to it.title,
                    "creator" to it.creator,
                    "provider" to it.provider.name,
                    "license" to mapOf(
                        "label" to it.license.label,
                        "url" to it.license.url,
                        "attribution" to it.license.attributionRequired,
                        "commercial" to it.license.commercialAllowed,
                        "modification" to it.license.modificationAllowed,
                        "shareAlike" to it.license.shareAlike,
                    ),
                    "source" to it.sourcePage,
                    "creditLine" to it.creditLine,
                    "at" to it.downloadedAtMs,
                )
            },
        ),
    )

    /** Entries that cannot be read are dropped; a damaged file gives an empty list. */
    fun read(json: String): List<StockCredit> {
        val root = try {
            Json.parse(json).obj()
        } catch (e: JsonFormatException) {
            return emptyList()
        }
        return root["files"].list().mapNotNull { raw ->
            val entry = raw.obj()
            val license = entry["license"].obj()
            val type = StockType.entries.firstOrNull { it.name == entry.text("type") }
            val provider = StockProvider.entries.firstOrNull { it.name == entry.text("provider") }
            if (type == null || provider == null || entry.text("uri").isEmpty()) return@mapNotNull null
            StockCredit(
                uri = entry.text("uri"),
                key = entry.text("key"),
                type = type,
                title = entry.text("title"),
                creator = entry.text("creator"),
                provider = provider,
                license = StockLicense(
                    label = license.text("label"),
                    url = license.text("url"),
                    attributionRequired = license["attribution"] != false,
                    commercialAllowed = license["commercial"] == true,
                    modificationAllowed = license["modification"] == true,
                    shareAlike = license["shareAlike"] == true,
                ),
                sourcePage = entry.text("source"),
                creditLine = entry.text("creditLine").ifEmpty { null },
                downloadedAtMs = entry.number("at"),
            )
        }
    }
}
