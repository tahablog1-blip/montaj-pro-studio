package com.montajpro.core.library

/** Names and formats of downloaded files. */
object StockFiles {
    /** Format the device can decode and the app can save, by the type a server declares. */
    private val BY_MIME = mapOf(
        "video/mp4" to "mp4",
        "video/webm" to "webm",
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/webp" to "webp",
        "audio/mpeg" to "mp3",
        "audio/mp3" to "mp3",
        "audio/mp4" to "m4a",
        "audio/x-m4a" to "m4a",
        "audio/aac" to "aac",
        "audio/wav" to "wav",
        "audio/x-wav" to "wav",
        "audio/wave" to "wav",
        "audio/ogg" to "ogg",
        "application/ogg" to "ogg",
        "audio/flac" to "flac",
        "audio/x-flac" to "flac",
    )

    private val MIME_BY_EXTENSION = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "webm" to "video/webm",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "wav" to "audio/x-wav",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "flac" to "audio/flac",
    )

    /** The extension in the path of an address, or "" when it has none. */
    fun extensionOf(url: String): String {
        val name = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        val extension = name.substringAfterLast('.', "").lowercase()
        return if (extension.length in 2..5 && extension.all { it.isLetterOrDigit() }) extension else ""
    }

    /**
     * The format to save a download as: what the server declares, else what the address says.
     * Null means the file is not of the expected kind, such as an error page.
     */
    fun format(contentType: String?, url: String, type: StockType): Pair<String, String>? {
        val declared = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val extension = BY_MIME[declared]
            ?: extensionOf(url).takeIf { declared.isEmpty() || declared.endsWith("octet-stream") }
            ?: return null
        val mime = MIME_BY_EXTENSION[extension] ?: return null
        val family = when (type) {
            StockType.VIDEO -> "video/"
            StockType.PHOTO -> "image/"
            else -> "audio/"
        }
        return if (mime.startsWith(family)) extension to mime else null
    }

    /** A file name the phone and a computer both accept. */
    fun name(title: String, extension: String, suffix: String): String {
        val clean = title.map { if (it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_') it else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .take(60)
            .trim()
        val safeSuffix = suffix.filter { it.isLetterOrDigit() }.takeLast(8)
        return listOf(clean.ifEmpty { "montaj" }, safeSuffix).filter { it.isNotEmpty() }.joinToString("_") + ".$extension"
    }
}
