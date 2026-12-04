package com.montajpro.studio.support

import android.Manifest
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** The small generated files under assets/media (see tools/make_test_media.sh). */
enum class TestMedia(val file: String, private val mime: String, private val folder: String) {
    A("montaj_a.mp4", "video/mp4", "DCIM/MontajTest"),
    B("montaj_b.mp4", "video/mp4", "DCIM/MontajTest"),
    C("montaj_c.mp4", "video/mp4", "DCIM/MontajTest"),
    PHOTO("montaj_photo.png", "image/png", "Pictures/MontajTest"),
    MUSIC("montaj_music.m4a", "audio/mp4", "Music/MontajTest"),
    ;

    /** Puts the file in the device library once. Never deletes: saved projects point at it. */
    fun ensureImported() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val resolver = instrumentation.targetContext.contentResolver
        val collection: Uri = when {
            mime.startsWith("video/") -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            mime.startsWith("image/") -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val present = resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
            arrayOf(file),
            null,
        )?.use { it.count > 0 } ?: false
        if (present) return

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection, values)) { "Could not add $file to the library" }
        checkNotNull(resolver.openOutputStream(uri)).use { output ->
            instrumentation.context.assets.open("media/$file").use { it.copyTo(output) }
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }
}

/** Runs before the activity starts: permissions and, when asked, the test media. */
class DeviceSetup(private val importMedia: Boolean = true) : ExternalResource() {
    override fun before() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        for (permission in permissions) {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, permission)
        }
        if (importMedia) TestMedia.entries.forEach { it.ensureImported() }
    }
}
