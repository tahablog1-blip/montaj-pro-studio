package com.montajpro.core.codec

import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MAX_VOLUME_PERCENT
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextAlignSpec
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType

class ProjectFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Versioned project document. Bump [SCHEMA_VERSION] and add a migration when it changes. */
object ProjectCodec {
    const val SCHEMA_VERSION = 1

    fun encode(project: Project): String = Json.write(
        mapOf(
            "schemaVersion" to SCHEMA_VERSION,
            "id" to project.id,
            "name" to project.name,
            "aspect" to project.aspect.name,
            "createdAtMs" to project.createdAtMs,
            "updatedAtMs" to project.updatedAtMs,
            "tracks" to project.tracks.map(::track),
        ),
    )

    fun decode(json: String): Project = try {
        val root = Json.parse(json).asMap()
        val version = root.long("schemaVersion").toInt()
        if (version > SCHEMA_VERSION) {
            throw ProjectFormatException("Project was saved by a newer version (schema $version)")
        }
        val tracks = root.list("tracks").map { readTrack(it.asMap()) }
        validate(tracks)
        Project(
            id = root.string("id"),
            name = root.string("name"),
            aspect = enumOr(root["aspect"], AspectRatio.ORIGINAL),
            tracks = tracks,
            createdAtMs = root.long("createdAtMs", 0),
            updatedAtMs = root.long("updatedAtMs", 0),
        )
    } catch (e: ProjectFormatException) {
        throw e
    } catch (e: Exception) {
        throw ProjectFormatException("Invalid project file: ${e.message}", e)
    }

    private fun validate(tracks: List<Track>) {
        val main = tracks.singleOrNull { it.id == MAIN_TRACK_ID }
        require(main != null && main.type == TrackType.VIDEO) { "Missing main video track" }
        require(tracks.map { it.id }.toSet().size == tracks.size) { "Duplicate track id" }
        val clips = tracks.flatMap { it.clips }
        require(clips.map { it.id }.toSet().size == clips.size) { "Duplicate clip id" }
        for (clip in clips) {
            require(clip.startUs >= 0 && clip.sourceInUs >= 0 && clip.sourceOutUs > clip.sourceInUs) {
                "Bad times in clip ${clip.id}"
            }
        }
        var cursor = 0L
        for (clip in main.clips) {
            require(clip.media != null && clip.media.kind != MediaKind.AUDIO) { "Video track needs picture media" }
            require(clip.startUs == cursor) { "Video track has a gap or overlap" }
            cursor = clip.endUs
        }
        for (track in tracks) {
            if (track.type == TrackType.TEXT) require(track.clips.all { it.text != null }) { "Text clip without text" }
            if (track.type.isAudio) require(track.clips.all { it.media != null }) { "Audio clip without media" }
        }
    }

    private fun track(track: Track) = mapOf(
        "id" to track.id,
        "type" to track.type.name,
        "muted" to track.muted,
        "locked" to track.locked,
        "clips" to track.clips.map(::clip),
    )

    private fun clip(clip: Clip) = buildMap<String, Any?> {
        put("id", clip.id)
        put("startUs", clip.startUs)
        put("inUs", clip.sourceInUs)
        put("outUs", clip.sourceOutUs)
        put("volume", clip.volumePercent)
        put("fadeInUs", clip.fadeInUs)
        put("fadeOutUs", clip.fadeOutUs)
        put("rotation", clip.rotationDegrees)
        put("mirrored", clip.mirrored)
        clip.media?.let {
            put(
                "media",
                mapOf(
                    "uri" to it.uri, "name" to it.name, "kind" to it.kind.name, "durationUs" to it.durationUs,
                    "width" to it.width, "height" to it.height, "hasAudio" to it.hasAudio,
                ),
            )
        }
        clip.text?.let { put("text", it) }
        clip.textStyle?.let { put("style", style(it)) }
    }

    private fun style(s: TextStyleSpec) = mapOf(
        "font" to s.font, "size" to s.sizePermille, "color" to s.colorArgb, "bold" to s.bold,
        "align" to s.align.name, "strokeColor" to s.strokeColorArgb, "stroke" to s.strokePermille,
        "shadow" to s.shadow, "background" to s.backgroundArgb, "opacity" to s.opacityPercent,
        "x" to s.posXPermille, "y" to s.posYPermille, "rotation" to s.rotationDegrees,
        "spacing" to s.letterSpacingPermille,
    )

    private fun readTrack(map: Map<String, Any?>) = Track(
        id = map.string("id"),
        type = TrackType.valueOf(map.string("type")),
        muted = map["muted"] == true,
        locked = map["locked"] == true,
        clips = map.list("clips").map { readClip(it.asMap()) },
    )

    private fun readClip(map: Map<String, Any?>) = Clip(
        id = map.string("id"),
        startUs = map.long("startUs"),
        sourceInUs = map.long("inUs"),
        sourceOutUs = map.long("outUs"),
        volumePercent = map.int("volume", 100).coerceIn(0, MAX_VOLUME_PERCENT),
        fadeInUs = map.long("fadeInUs", 0).coerceAtLeast(0),
        fadeOutUs = map.long("fadeOutUs", 0).coerceAtLeast(0),
        rotationDegrees = ((map.int("rotation", 0) % 360 + 360) % 360) / 90 * 90,
        mirrored = map["mirrored"] == true,
        media = map["media"]?.asMap()?.let {
            MediaRef(
                uri = it.string("uri"),
                name = it.string("name"),
                kind = MediaKind.valueOf(it.string("kind")),
                durationUs = it.long("durationUs"),
                width = it.int("width", 0),
                height = it.int("height", 0),
                hasAudio = it["hasAudio"] == true,
            )
        },
        text = map["text"] as String?,
        textStyle = map["style"]?.asMap()?.let(::readStyle),
    )

    private fun readStyle(map: Map<String, Any?>): TextStyleSpec {
        val d = TextStyleSpec()
        return TextStyleSpec(
            font = map["font"] as? String ?: d.font,
            sizePermille = map.int("size", d.sizePermille).coerceIn(10, 400),
            colorArgb = map.long("color", d.colorArgb),
            bold = map["bold"] as? Boolean ?: d.bold,
            align = enumOr(map["align"], d.align),
            strokeColorArgb = map.long("strokeColor", d.strokeColorArgb),
            strokePermille = map.int("stroke", d.strokePermille).coerceIn(0, 300),
            shadow = map["shadow"] as? Boolean ?: d.shadow,
            backgroundArgb = map.long("background", d.backgroundArgb),
            opacityPercent = map.int("opacity", d.opacityPercent).coerceIn(0, 100),
            posXPermille = map.int("x", d.posXPermille).coerceIn(0, 1000),
            posYPermille = map.int("y", d.posYPermille).coerceIn(0, 1000),
            rotationDegrees = map.int("rotation", d.rotationDegrees).coerceIn(-180, 180),
            letterSpacingPermille = map.int("spacing", d.letterSpacingPermille).coerceIn(-100, 500),
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(value: Any?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: fallback

    @Suppress("UNCHECKED_CAST")
    private fun Any?.asMap(): Map<String, Any?> =
        this as? Map<String, Any?> ?: throw ProjectFormatException("Expected an object")

    private fun Map<String, Any?>.string(key: String): String =
        this[key] as? String ?: throw ProjectFormatException("Missing text field '$key'")

    private fun Map<String, Any?>.long(key: String, fallback: Long? = null): Long =
        this[key] as? Long ?: fallback ?: throw ProjectFormatException("Missing number field '$key'")

    private fun Map<String, Any?>.int(key: String, fallback: Int): Int = (this[key] as? Long)?.toInt() ?: fallback

    private fun Map<String, Any?>.list(key: String): List<Any?> =
        this[key] as? List<Any?> ?: throw ProjectFormatException("Missing list field '$key'")
}
