package com.montajpro.core.codec

class JsonFormatException(message: String) : Exception(message)

/**
 * Small dependency-free JSON reader/writer for project files. Values are null, Boolean, Long,
 * Double, String, List and Map. Nesting depth is bounded because project files can be imported
 * from outside the app.
 */
object Json {
    private const val MAX_DEPTH = 32

    fun write(value: Any?): String = StringBuilder().also { append(it, value, 0) }.toString()

    private fun append(out: StringBuilder, value: Any?, depth: Int) {
        require(depth <= MAX_DEPTH) { "JSON nesting too deep" }
        when (value) {
            null -> out.append("null")
            is Boolean, is Int, is Long -> out.append(value.toString())
            is Float, is Double -> {
                require((value as Number).toDouble().isFinite()) { "JSON has no way to write $value" }
                out.append(value.toString())
            }
            is String -> appendString(out, value)
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((key, item) in value) {
                    if (!first) out.append(',')
                    first = false
                    appendString(out, key as String)
                    out.append(':')
                    append(out, item, depth + 1)
                }
                out.append('}')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    append(out, item, depth + 1)
                }
                out.append(']')
            }
            else -> throw IllegalArgumentException("Unsupported JSON value: ${value.javaClass}")
        }
    }

    private fun appendString(out: StringBuilder, value: String) {
        out.append('"')
        for (c in value) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (c < ' ') out.append("\\u").append(c.code.toString(16).padStart(4, '0')) else out.append(c)
            }
        }
        out.append('"')
    }

    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.value(0)
        parser.skipSpace()
        if (!parser.atEnd()) throw JsonFormatException("Unexpected content at ${parser.position}")
        return value
    }

    private class Parser(private val text: String) {
        var position = 0
            private set

        fun atEnd() = position >= text.length

        fun skipSpace() {
            while (position < text.length && text[position] in " \t\r\n") position++
        }

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw JsonFormatException("Nesting too deep")
            skipSpace()
            if (atEnd()) throw JsonFormatException("Unexpected end")
            return when (val c = text[position]) {
                '{' -> obj(depth)
                '[' -> array(depth)
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c in '0'..'9') number() else throw JsonFormatException("Unexpected '$c'")
            }
        }

        private fun literal(word: String, result: Any?): Any? {
            if (!text.startsWith(word, position)) throw JsonFormatException("Bad literal at $position")
            position += word.length
            return result
        }

        private fun number(): Any {
            val start = position
            while (position < text.length && text[position] in "+-.eE0123456789") position++
            val raw = text.substring(start, position)
            return raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: throw JsonFormatException("Bad number: $raw")
        }

        private fun string(): String {
            position++
            val out = StringBuilder()
            while (true) {
                if (atEnd()) throw JsonFormatException("Unterminated string")
                val c = text[position++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (atEnd()) throw JsonFormatException("Unterminated escape")
                        when (val e = text[position++]) {
                            '"', '\\', '/' -> out.append(e)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000c')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (position + 4 > text.length) throw JsonFormatException("Bad unicode escape")
                                val code = text.substring(position, position + 4).toIntOrNull(16)
                                    ?: throw JsonFormatException("Bad unicode escape")
                                out.append(code.toChar())
                                position += 4
                            }
                            else -> throw JsonFormatException("Bad escape: $e")
                        }
                    }
                    else -> out.append(c)
                }
            }
        }

        private fun array(depth: Int): List<Any?> {
            position++
            val result = ArrayList<Any?>()
            skipSpace()
            if (consume(']')) return result
            while (true) {
                result.add(value(depth + 1))
                skipSpace()
                if (consume(']')) return result
                expect(',')
            }
        }

        private fun obj(depth: Int): Map<String, Any?> {
            position++
            val result = LinkedHashMap<String, Any?>()
            skipSpace()
            if (consume('}')) return result
            while (true) {
                skipSpace()
                if (atEnd() || text[position] != '"') throw JsonFormatException("Expected key at $position")
                val key = string()
                skipSpace()
                expect(':')
                result[key] = value(depth + 1)
                skipSpace()
                if (consume('}')) return result
                expect(',')
            }
        }

        private fun consume(c: Char): Boolean {
            if (position < text.length && text[position] == c) {
                position++
                return true
            }
            return false
        }

        private fun expect(c: Char) {
            if (!consume(c)) throw JsonFormatException("Expected '$c' at $position")
        }
    }
}
