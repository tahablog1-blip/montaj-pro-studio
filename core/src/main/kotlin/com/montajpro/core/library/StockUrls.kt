package com.montajpro.core.library

/** Building and cleaning web addresses without any Android class. */
object StockUrls {
    private const val SAFE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    /** Characters that may stay as they are in an address that is already put together. */
    private const val KEEP = "$SAFE:/?#[]@!$&'()*+,;=%"

    /** Percent-encodes one query value. */
    fun encode(value: String): String = encodeExcept(value, SAFE)

    fun query(base: String, parameters: List<Pair<String, String>>): String =
        base + parameters.joinToString("&", prefix = "?") { (name, value) -> "$name=${encode(value)}" }

    /**
     * Makes an address from a service usable: plain http is raised to https, and spaces or
     * non-Latin letters in file names are encoded. Returns null for anything that is not a web
     * address, so that a service cannot make the app open a local file.
     */
    fun secure(url: String?): String? {
        val text = url?.trim().orEmpty()
        val rest = when {
            text.startsWith("https://", ignoreCase = true) -> text.substring(8)
            text.startsWith("http://", ignoreCase = true) -> text.substring(7)
            else -> return null
        }
        if (rest.isEmpty() || rest.startsWith("/")) return null
        return "https://" + encodeExcept(rest, KEEP)
    }

    private fun encodeExcept(value: String, allowed: String): String {
        val out = StringBuilder(value.length)
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val code = byte.toInt() and 0xFF
            val char = code.toChar()
            if (code < 128 && char in allowed) out.append(char)
            else out.append('%').append(HEX[code shr 4]).append(HEX[code and 15])
        }
        return out.toString()
    }

    private const val HEX = "0123456789ABCDEF"
}
