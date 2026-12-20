package com.montajpro.feature.export

import androidx.annotation.StringRes
import com.montajpro.ui.R
import java.io.FileNotFoundException

/**
 * Why an export stopped, in words a person can act on. The technical detail
 * stays in the log; the screen only ever shows one of these.
 */
enum class ExportFailure(@StringRes val message: Int) {
    SPACE(R.string.export_failed_space),
    PERMISSION(R.string.export_failed_permission),
    MISSING(R.string.export_failed_missing),
    UNSUPPORTED(R.string.export_failed_unsupported),
    NO_SOUND(R.string.export_failed_no_sound),
    OTHER(R.string.export_failed_other),
    ;

    companion object {
        /** Media3 error code names such as ERROR_CODE_ENCODER_INIT_FAILED. */
        fun of(code: String): String {
            val c = code.uppercase()
            return when {
                "NO_PERMISSION" in c -> PERMISSION
                "FILE_NOT_FOUND" in c -> MISSING
                "ENCOD" in c || "DECOD" in c || "UNSUPPORTED" in c || "FORMAT" in c -> UNSUPPORTED
                else -> OTHER
            }.name
        }

        fun of(e: Throwable): String {
            val text = generateSequence(e) { it.cause }.mapNotNull { it.message }.joinToString(" ")
            return when {
                "ENOSPC" in text || "No space" in text -> SPACE
                generateSequence(e) { it.cause }.any { it is SecurityException } -> PERMISSION
                generateSequence(e) { it.cause }.any { it is FileNotFoundException } -> MISSING
                else -> OTHER
            }.name
        }

        fun from(reason: String): ExportFailure = entries.firstOrNull { it.name == reason } ?: OTHER
    }
}
