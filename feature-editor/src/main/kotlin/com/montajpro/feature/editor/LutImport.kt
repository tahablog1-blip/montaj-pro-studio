package com.montajpro.feature.editor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.montajpro.core.grade.LutRef
import com.montajpro.core.grade.LutTable
import java.io.File
import java.security.MessageDigest

/** Copies a chosen .cube file into the app's own storage, so projects keep working without the original. */
internal object LutImport {
    private const val MAX_BYTES = 8_000_000

    fun copy(context: Context, uri: Uri): LutRef? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = input.readNBytesCompat(MAX_BYTES + 1)
            if (buffer.size > MAX_BYTES) return null
            buffer
        } ?: return null
        val text = bytes.toString(Charsets.UTF_8)
        LutTable.parseCube(text) ?: return null
        val name = displayName(context, uri)?.substringBeforeLast('.')?.take(40)?.ifBlank { null } ?: "LUT"
        val hash = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }.take(16)
        val dir = File(context.filesDir, "luts").apply { mkdirs() }
        val file = File(dir, "$hash.cube")
        if (!file.exists()) file.writeBytes(bytes)
        LutRef(file.absolutePath, name)
    }.getOrNull()

    private fun displayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (out.size() <= limit) {
            val n = read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
