package com.montajpro.core.codec

import com.montajpro.core.grade.ColorCurves
import com.montajpro.core.grade.HslBand
import com.montajpro.core.grade.HslMix
import com.montajpro.core.grade.HslShift
import com.montajpro.core.grade.CurveChannel
import com.montajpro.core.grade.CurvePoint
import com.montajpro.core.grade.LutRef
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.AudioFx
import com.montajpro.core.model.EqPreset
import com.montajpro.core.model.VisualizerStyle
import com.montajpro.core.model.VoiceFx
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ClipSpeed
import com.montajpro.core.model.SpeedCurve
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.Curve
import com.montajpro.core.model.DEFAULT_TRANSITION_US
import com.montajpro.core.model.EFFECT_SPEED_RANGE
import com.montajpro.core.model.Easing
import com.montajpro.core.model.EffectPreset
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.Keyframe
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MAX_MOTION_US
import com.montajpro.core.model.MAX_TRANSITION_US
import com.montajpro.core.model.MAX_VOLUME_PERCENT
import com.montajpro.core.model.MIN_MOTION_US
import com.montajpro.core.model.MIN_TRANSITION_US
import com.montajpro.core.model.Matte
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.PinPoint
import com.montajpro.core.model.Pins
import com.montajpro.core.model.Project
import com.montajpro.core.model.StoryShot
import com.montajpro.core.model.ProjectLimits
import com.montajpro.core.model.TextAlignSpec
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.SavedTextStyle
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.VerseRef
import com.montajpro.core.model.VisualEffect

class ProjectFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Versioned project document. Bump [SCHEMA_VERSION] when it changes; older documents are read by
 * giving what they lack its default.
 *
 * 1: the first release. 2: effects, colour, movement, transitions and the wider caption styling.
 * 3: the settings of each effect, keyframes, and the position of clips.
 * 4: match graphics and the match they describe.
 * 5: clips that cover the frame.
 * 6: captions that show Quran text.
 * 7: tactical drawing.
 * 8: speed, colour curves and LUTs, masks, keyed backgrounds, followed objects and motion curves.
 */
object ProjectCodec {
    const val SCHEMA_VERSION = 8
    private const val MAX_SPEAKER = 40
    private const val MAX_MARKERS = ProjectLimits.MAX_MARKERS
    private const val MAX_NOTES = ProjectLimits.MAX_NOTES
    private const val MAX_SHOTS = ProjectLimits.MAX_SHOTS

    fun encode(project: Project): String = Json.write(
        buildMap<String, Any?> {
            put("schemaVersion", SCHEMA_VERSION)
            put("id", project.id)
            put("name", project.name)
            put("aspect", project.aspect.name)
            put("createdAtMs", project.createdAtMs)
            put("updatedAtMs", project.updatedAtMs)
            put("tracks", project.tracks.map(::track))
            put("match", GraphicCodec.match(project.match))
            if (project.markers.isNotEmpty()) put("markers", project.markers)
            if (project.notes.isNotEmpty()) put("notes", project.notes)
            if (project.storyboard.isNotEmpty()) {
                put("storyboard", project.storyboard.map { mapOf("text" to it.text, "done" to it.done) })
            }
            if (project.timeNotes.isNotEmpty()) {
                put("timeNotes", project.timeNotes.map { mapOf("at" to it.atUs, "text" to it.text) })
            }
            project.multicam?.let { cams ->
                put("multicam", cams.angles.map { mapOf("media" to mediaMap(it.media), "lag" to it.lagUs) })
            }
        },
    )

    /** Saved stacks of effects, as one document. */
    fun encodePresets(presets: List<EffectPreset>): String = Json.write(
        presets.map { preset ->
            mapOf("id" to preset.id, "name" to preset.name, "effects" to preset.effects.map(::effect))
        },
    )

    internal fun mediaMap(it: MediaRef): Map<String, Any?> = mapOf(
        "uri" to it.uri, "name" to it.name, "kind" to it.kind.name, "durationUs" to it.durationUs,
        "width" to it.width, "height" to it.height, "hasAudio" to it.hasAudio,
    )

    internal fun readMedia(it: Map<String, Any?>): MediaRef = MediaRef(
        uri = it.string("uri"),
        name = it.string("name"),
        kind = MediaKind.valueOf(it.string("kind")),
        durationUs = it.long("durationUs"),
        width = it.int("width", 0),
        height = it.int("height", 0),
        hasAudio = it["hasAudio"] == true,
    )

    /** Text looks the user kept under a name, as one document. */
    fun encodeTextStyles(styles: List<SavedTextStyle>): String = Json.write(
        styles.map { mapOf("name" to it.name, "style" to style(it.style)) },
    )

    /** A document that cannot be read gives no styles rather than an error. */
    fun decodeTextStyles(json: String): List<SavedTextStyle> = try {
        (Json.parse(json) as List<Any?>).mapNotNull { item ->
            val map = item.asMap()
            val name = map.string("name").trim().take(SavedTextStyle.MAX_NAME)
            if (name.isEmpty()) null else SavedTextStyle(name, readStyle(map["style"].asMap()))
        }.take(SavedTextStyle.MOST)
    } catch (e: Exception) {
        emptyList()
    }

    /** A document that cannot be read gives no presets rather than an error. */
    fun decodePresets(json: String): List<EffectPreset> = try {
        (Json.parse(json) as List<Any?>).mapNotNull { item ->
            val map = item.asMap()
            val effects = map.list("effects").mapNotNull { readEffect(it.asMap()) }.distinctBy { it.type }
            if (effects.isEmpty()) null else EffectPreset(map.string("id"), map.string("name"), effects)
        }
    } catch (e: Exception) {
        emptyList()
    }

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
            match = GraphicCodec.readMatch(root["match"]),
            markers = (root["markers"] as? List<Any?>).orEmpty()
                .mapNotNull { (it as? Number)?.toLong() }
                .filter { it >= 0 }
                .distinct()
                .sorted()
                .take(MAX_MARKERS),
            notes = (root["notes"] as? String).orEmpty().take(MAX_NOTES),
            storyboard = (root["storyboard"] as? List<Any?>).orEmpty().mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val text = map["text"] as? String ?: return@mapNotNull null
                StoryShot(text.take(MAX_NOTES), map["done"] == true)
            }.take(MAX_SHOTS),
            timeNotes = (root["timeNotes"] as? List<Any?>).orEmpty().mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val at = (map["at"] as? Number)?.toLong()?.takeIf { it >= 0 } ?: return@mapNotNull null
                val text = (map["text"] as? String)?.take(ProjectLimits.MAX_TIME_NOTE) ?: return@mapNotNull null
                com.montajpro.core.model.TimeNote(at, text)
            }.sortedBy { it.atUs }.take(ProjectLimits.MAX_TIME_NOTES),
            multicam = (root["multicam"] as? List<Any?>)?.mapNotNull { item ->
                val map = item as? Map<String, Any?> ?: return@mapNotNull null
                val media = runCatching { readMedia(map["media"].asMap()) }.getOrNull() ?: return@mapNotNull null
                com.montajpro.core.model.MulticamAngle(media, (map["lag"] as? Number)?.toLong() ?: 0L)
            }?.take(com.montajpro.core.model.Multicam.MOST)?.takeIf { it.size >= 2 }?.let { com.montajpro.core.model.Multicam(it) },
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
            if (track.type == TrackType.GRAPHIC) {
                require(track.clips.all { it.graphic != null }) { "Graphic clip without a design" }
            }
            if (track.type == TrackType.TACTIC) {
                require(track.clips.all { it.tactic != null }) { "Tactical layer without an element" }
            }
            if (track.type.isAudio) require(track.clips.all { it.media != null }) { "Audio clip without media" }
        }
    }

    private fun track(track: Track) = mapOf(
        "id" to track.id,
        "type" to track.type.name,
        "muted" to track.muted,
        "locked" to track.locked,
        "volume" to track.volumePercent,
        "solo" to track.solo,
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
        if (clip.fillFrame) put("fill", true)
        if (clip.speedPercent != ClipSpeed.NORMAL) put("speed", clip.speedPercent)
        if (!clip.keepPitch) put("keepPitch", false)
        if (clip.speedCurve != SpeedCurve.NONE) put("speedCurve", clip.speedCurve.name)
        if (clip.label != 0) put("label", clip.label)
        if (clip.matte != Matte()) put("matte", matte(clip.matte))
        if (clip.audio != AudioFx()) put("audio", audioFx(clip.audio))
        if (clip.pin.isNotEmpty()) put("pin", clip.pin.map { listOf(it.localUs, it.dx, it.dy) })
        if (clip.volumePoints.isNotEmpty()) put("volumePoints", clip.volumePoints.map { listOf(it.atUs, it.percent) })
        if (clip.aspectPlaces.isNotEmpty()) put("aspectPlaces", clip.aspectPlaces.mapKeys { it.key.name })
        clip.media?.let {
            put("media", mediaMap(it))
        }
        clip.text?.let { put("text", it) }
        clip.graphic?.let { put("graphic", GraphicCodec.spec(it)) }
        clip.tactic?.let { put("tactic", TacticCodec.spec(it)) }
        clip.textStyle?.let { put("style", style(it)) }
        clip.verse?.let { put("verse", mapOf("surah" to it.surah, "ayah" to it.ayah)) }
        if (clip.effects.isNotEmpty()) put("effects", clip.effects.map(::effect))
        if (clip.transform.isNotEmpty()) put("transform", clip.transform.mapKeys { it.key.name })
        if (clip.transformKeys.isNotEmpty()) put("transformKeys", keyTracks(clip.transformKeys))
        if (clip.color != ColorSpec()) {
            put(
                "color",
                mapOf(
                    "filter" to clip.color.filter.name,
                    "filterPercent" to clip.color.filterPercent,
                    "adjust" to clip.color.adjustments.mapKeys { it.key.name },
                ) + colorGrade(clip.color),
            )
        }
        if (clip.motion != MotionSpec()) {
            val m = clip.motion
            put(
                "motion",
                mapOf(
                    "enter" to m.enter.name, "enterUs" to m.enterUs, "exit" to m.exit.name, "exitUs" to m.exitUs,
                    "loop" to m.loop.name, "loopPercent" to m.loopPercent,
                ),
            )
        }
        if (clip.transition != TransitionSpec()) {
            put("transition", mapOf("kind" to clip.transition.kind.name, "durationUs" to clip.transition.durationUs))
        }
    }

    internal fun effect(e: ClipEffect) = buildMap<String, Any?> {
        val plain = e.reset()
        put("type", e.type.name)
        put("intensity", e.intensity)
        if (e.speedPercent != plain.speedPercent) put("speed", e.speedPercent)
        if (e.scalePercent != plain.scalePercent) put("scale", e.scalePercent)
        if (e.opacityPercent != plain.opacityPercent) put("opacity", e.opacityPercent)
        if (e.colorArgb != plain.colorArgb) put("color", e.colorArgb)
        if (e.angleDegrees != plain.angleDegrees) put("angle", e.angleDegrees)
        if (e.fromUs != plain.fromUs) put("fromUs", e.fromUs)
        if (e.toUs != plain.toUs) put("toUs", e.toUs)
        if (e.keys.isNotEmpty()) put("keys", keyTracks(e.keys))
    }

    private fun <K : Enum<K>> keyTracks(tracks: Map<K, List<Keyframe>>) = tracks.entries.associate { (value, keys) ->
        value.name to keys.map { key ->
            val base = mapOf("t" to key.timeUs, "v" to key.value, "ease" to key.easing.name)
            val curve = key.curve
            if (curve == null) base else base + ("curve" to listOf(curve.x1, curve.y1, curve.x2, curve.y2))
        }
    }

    internal fun style(s: TextStyleSpec) = mapOf(
        "font" to s.font, "size" to s.sizePermille, "color" to s.colorArgb, "bold" to s.bold,
        "align" to s.align.name, "strokeColor" to s.strokeColorArgb, "stroke" to s.strokePermille,
        "shadow" to s.shadow, "background" to s.backgroundArgb, "opacity" to s.opacityPercent,
        "x" to s.posXPermille, "y" to s.posYPermille, "rotation" to s.rotationDegrees,
        "spacing" to s.letterSpacingPermille,
        "gradient" to s.gradientArgb, "gradientVertical" to s.gradientVertical,
        "shadowColor" to s.shadowArgb, "shadowOpacity" to s.shadowOpacityPercent,
        "shadowBlur" to s.shadowBlurPermille, "shadowDistance" to s.shadowDistancePermille,
        "shadowAngle" to s.shadowAngleDegrees, "glow" to s.glowArgb, "glowSize" to s.glowPermille,
        "backgroundRadius" to s.backgroundRadiusPermille, "backgroundPadding" to s.backgroundPaddingPermille,
        "lineSpacing" to s.lineSpacingPercent, "maxWidth" to s.maxWidthPercent,
        "curve" to s.curvePercent, "speaker" to s.speaker, "speakerColor" to s.speakerArgb, "karaoke" to s.karaokeArgb,
    )

    private fun readTrack(map: Map<String, Any?>) = Track(
        id = map.string("id"),
        type = TrackType.valueOf(map.string("type")),
        muted = map["muted"] == true,
        locked = map["locked"] == true,
        volumePercent = map.int("volume", 100).coerceIn(0, MAX_VOLUME_PERCENT),
        solo = map["solo"] == true,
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
        fillFrame = map["fill"] == true,
        speedPercent = ClipSpeed.clamp(map.int("speed", ClipSpeed.NORMAL)),
        keepPitch = map["keepPitch"] != false,
        speedCurve = SpeedCurve.entries.firstOrNull { it.name == map["speedCurve"] } ?: SpeedCurve.NONE,
        label = map.int("label", 0).coerceIn(0, 6),
        matte = map["matte"]?.asMap()?.let(::readMatte) ?: Matte(),
        audio = map["audio"]?.asMap()?.let(::readAudioFx) ?: AudioFx(),
        pin = readPin(map["pin"]),
        volumePoints = (map["volumePoints"] as? List<Any?>).orEmpty().mapNotNull { item ->
            val pair = item as? List<*> ?: return@mapNotNull null
            val at = (pair.getOrNull(0) as? Number)?.toLong()?.takeIf { it >= 0 } ?: return@mapNotNull null
            val level = (pair.getOrNull(1) as? Number)?.toInt() ?: return@mapNotNull null
            com.montajpro.core.model.VolumePoint(at, level.coerceIn(0, MAX_VOLUME_PERCENT))
        }.sortedBy { it.atUs }.take(com.montajpro.core.model.MAX_VOLUME_POINTS),
        media = map["media"]?.asMap()?.let(::readMedia),
        aspectPlaces = (map["aspectPlaces"] as? Map<String, Any?>).orEmpty().mapNotNull { (key, value) ->
            val aspect = AspectRatio.entries.firstOrNull { it.name == key } ?: return@mapNotNull null
            val numbers = (value as? List<Any?>)?.mapNotNull { (it as? Number)?.toInt()?.coerceIn(-5000, 5000) }
                ?.take(3) ?: return@mapNotNull null
            aspect to numbers
        }.toMap(),
        text = map["text"] as String?,
        textStyle = map["style"]?.asMap()?.let(::readStyle),
        graphic = GraphicCodec.readSpec(map["graphic"]),
        tactic = TacticCodec.readSpec(map["tactic"]),
        effects = (map["effects"] as? List<Any?>).orEmpty()
            .mapNotNull { readEffect(it.asMap()) }
            .distinctBy { it.type },
        color = map["color"]?.asMap()?.let(::readColor) ?: ColorSpec(),
        motion = map["motion"]?.asMap()?.let(::readMotion) ?: MotionSpec(),
        transition = map["transition"]?.asMap()?.let(::readTransition) ?: TransitionSpec(),
        transform = map["transform"]?.asMap()?.let(::readTransform).orEmpty(),
        transformKeys = readKeyTracks<TransformValue>(map["transformKeys"]) { it.range },
        verse = map["verse"]?.asMap()?.let { VerseRef(it.int("surah", 0), it.int("ayah", 0)) },
    )

    private fun readTransform(map: Map<String, Any?>): Map<TransformValue, Int> =
        enumValues<TransformValue>().mapNotNull { value ->
            val stored = map.int(value.name, value.rest).coerceIn(value.range)
            if (stored == value.rest) null else value to stored
        }.toMap()

    private inline fun <reified K : Enum<K>> readKeyTracks(
        stored: Any?,
        range: (K) -> IntRange,
    ): Map<K, List<Keyframe>> {
        val map = stored?.asMap() ?: return emptyMap()
        return enumValues<K>().mapNotNull { value ->
            val list = map[value.name] as? List<Any?> ?: return@mapNotNull null
            val keys = list.map { item ->
                val key = item.asMap()
                Keyframe(
                    timeUs = key.long("t"),
                    value = key.int("v", range(value).first).coerceIn(range(value)),
                    easing = enumOr(key["ease"], Easing.LINEAR),
                    curve = readCurve(key["curve"]),
                ).let { if (it.easing == Easing.CURVE) it else it.copy(curve = null) }
            }.sortedBy { it.timeUs }.distinctBy { it.timeUs }
            if (keys.isEmpty()) null else value to keys
        }.toMap()
    }

    private fun readCurve(stored: Any?): Curve? {
        val numbers = (stored as? List<*>)?.map { (it as? Number)?.toFloat() ?: return null } ?: return null
        if (numbers.size != 4 || numbers.any { !it.isFinite() }) return null
        return Curve.of(numbers[0], numbers[1], numbers[2], numbers[3])
    }

    internal fun readEffect(map: Map<String, Any?>): ClipEffect? {
        // An effect this version does not know is left out rather than refusing the whole project.
        val type = enumValues<VisualEffect>().firstOrNull { it.name == map["type"] } ?: return null
        val plain = ClipEffect(type)
        val fromUs = map.long("fromUs", plain.fromUs)
        val read = ClipEffect(
            type = type,
            intensity = map.int("intensity", plain.intensity).coerceIn(EffectValue.STRENGTH.range),
            speedPercent = map.int("speed", plain.speedPercent).coerceIn(EFFECT_SPEED_RANGE),
            scalePercent = map.int("scale", plain.scalePercent).coerceIn(EffectValue.SCALE.range),
            opacityPercent = map.int("opacity", plain.opacityPercent).coerceIn(EffectValue.OPACITY.range),
            colorArgb = map.long("color", plain.colorArgb),
            angleDegrees = map.int("angle", plain.angleDegrees).coerceIn(EffectValue.ANGLE.range),
            fromUs = fromUs,
            toUs = map.long("toUs", plain.toUs),
        )
        val keys = readKeyTracks<EffectValue>(map["keys"]) { it.range }
        return read.copy(keys = keys.filterKeys(read::has))
    }

    private fun colorGrade(color: ColorSpec): Map<String, Any?> = buildMap {
        if (!color.curves.isNeutral) {
            put(
                "curves",
                color.curves.points.mapKeys { it.key.name }.mapValues { (_, pts) -> pts.flatMap { listOf(it.x, it.y) } },
            )
        }
        color.lut?.let { put("lut", mapOf("path" to it.path, "name" to it.name, "strength" to it.strengthPercent)) }
        if (!color.hsl.isNeutral) {
            put("hsl", color.hsl.shifts.entries.associate { (band, s) -> band.name to listOf(s.hue, s.saturation, s.lightness) })
        }
    }

    private fun readHsl(map: Map<*, *>?): HslMix {
        var mix = HslMix()
        map ?: return mix
        for (band in HslBand.entries) {
            val v = (map[band.name] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: continue
            if (v.size == 3) mix = mix.with(band, HslShift(v[0], v[1], v[2]))
        }
        return mix
    }

    private fun readCurves(map: Map<String, Any?>): ColorCurves {
        var curves = ColorCurves()
        for (channel in CurveChannel.entries) {
            val raw = (map[channel.name] as? List<*>)?.mapNotNull { (it as? Number)?.toInt()?.coerceIn(0, 255) } ?: continue
            curves = curves.with(channel, raw.chunked(2).filter { it.size == 2 }.map { CurvePoint(it[0], it[1]) })
        }
        return curves
    }

    private fun readLut(map: Map<String, Any?>?): LutRef? {
        map ?: return null
        val path = map["path"] as? String ?: return null
        return LutRef(path, map["name"] as? String ?: "", map.int("strength", 100).coerceIn(0, 100))
    }

    private fun readColor(map: Map<String, Any?>): ColorSpec {
        val adjust = map["adjust"]?.asMap().orEmpty()
        return ColorSpec(
            curves = (map["curves"] as? Map<*, *>)?.let { readCurves(it.mapKeys { k -> k.key.toString() }) } ?: ColorCurves(),
            lut = (map["lut"] as? Map<*, *>)?.let { readLut(it.mapKeys { k -> k.key.toString() }) },
            hsl = readHsl(map["hsl"] as? Map<*, *>),
            filter = enumOr(map["filter"], ColorFilter.NONE),
            filterPercent = map.int("filterPercent", 100).coerceIn(0, 100),
            adjustments = enumValues<ColorAdjustment>().mapNotNull { key ->
                val value = adjust.int(key.name, 0).coerceIn(-100, 100)
                if (value == 0) null else key to value
            }.toMap(),
        )
    }

    private fun readMotion(map: Map<String, Any?>): MotionSpec {
        val d = MotionSpec()
        return MotionSpec(
            enter = enumOr(map["enter"], d.enter),
            enterUs = map.long("enterUs", d.enterUs).coerceIn(MIN_MOTION_US, MAX_MOTION_US),
            exit = enumOr(map["exit"], d.exit),
            exitUs = map.long("exitUs", d.exitUs).coerceIn(MIN_MOTION_US, MAX_MOTION_US),
            loop = enumOr(map["loop"], d.loop),
            loopPercent = map.int("loopPercent", d.loopPercent).coerceIn(1, 100),
        )
    }

    private fun readTransition(map: Map<String, Any?>) = TransitionSpec(
        kind = enumOr(map["kind"], TransitionKind.NONE),
        durationUs = map.long("durationUs", DEFAULT_TRANSITION_US).coerceIn(MIN_TRANSITION_US, MAX_TRANSITION_US),
    )

    internal fun readStyle(map: Map<String, Any?>): TextStyleSpec {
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
            gradientArgb = map.long("gradient", d.gradientArgb),
            gradientVertical = map["gradientVertical"] as? Boolean ?: d.gradientVertical,
            shadowArgb = map.long("shadowColor", d.shadowArgb),
            shadowOpacityPercent = map.int("shadowOpacity", d.shadowOpacityPercent).coerceIn(0, 100),
            shadowBlurPermille = map.int("shadowBlur", d.shadowBlurPermille).coerceIn(0, 500),
            shadowDistancePermille = map.int("shadowDistance", d.shadowDistancePermille).coerceIn(0, 300),
            shadowAngleDegrees = map.int("shadowAngle", d.shadowAngleDegrees).coerceIn(0, 359),
            glowArgb = map.long("glow", d.glowArgb),
            glowPermille = map.int("glowSize", d.glowPermille).coerceIn(0, 600),
            backgroundRadiusPermille = map.int("backgroundRadius", d.backgroundRadiusPermille).coerceIn(0, 1000),
            backgroundPaddingPermille = map.int("backgroundPadding", d.backgroundPaddingPermille).coerceIn(0, 800),
            lineSpacingPercent = map.int("lineSpacing", d.lineSpacingPercent).coerceIn(60, 250),
            maxWidthPercent = map.int("maxWidth", d.maxWidthPercent).coerceIn(20, 100),
            curvePercent = map.int("curve", d.curvePercent).coerceIn(-100, 100),
            speaker = (map["speaker"] as? String).orEmpty().take(MAX_SPEAKER),
            speakerArgb = map.long("speakerColor", d.speakerArgb),
            karaokeArgb = map.long("karaoke", d.karaokeArgb),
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

    private fun readPin(value: Any?): List<PinPoint> =
        Pins.clean(
            (value as? List<*>).orEmpty().mapNotNull { row ->
                val n = (row as? List<*>)?.mapNotNull { it as? Number } ?: return@mapNotNull null
                if (n.size < 3) null else PinPoint(n[0].toLong(), n[1].toInt(), n[2].toInt())
            },
        )

    private fun matte(m: Matte) = mapOf(
        "key" to m.key.name, "keyColor" to m.keyColorArgb, "tolerance" to m.tolerance, "softness" to m.softness,
        "spill" to m.spill, "mask" to m.mask.name, "x" to m.maskX, "y" to m.maskY, "w" to m.maskWidth,
        "h" to m.maskHeight, "angle" to m.maskAngle, "feather" to m.feather, "invert" to m.invert,
        "fill" to m.fill.name, "fillColor" to m.fillColorArgb, "points" to m.points,
        "outline" to m.outline, "outlineColor" to m.outlineColorArgb,
        "text" to m.text, "textFont" to m.textFont, "corner" to m.cornerPercent,
        "border" to m.borderPermille, "borderColor" to m.borderArgb, "shadow" to m.shadow,
    )

    private fun audioFx(a: AudioFx) = mapOf(
        "eq" to a.eq.name, "voice" to a.voice.name, "pan" to a.pan, "denoise" to a.denoise, "dereverb" to a.dereverb,
        "ducks" to a.ducks, "duck" to a.duckPercent,
        "viz" to a.visualizer.name, "vizColor" to a.visualizerArgb, "vizY" to a.visualizerYPermille,
    )

    private fun readAudioFx(map: Map<String, Any?>): AudioFx = AudioFx(
        eq = enumOr(map["eq"], EqPreset.FLAT),
        voice = enumOr(map["voice"], VoiceFx.NONE),
        pan = map.int("pan", 0),
        denoise = map.int("denoise", 0),
        dereverb = map.int("dereverb", 0),
        ducks = (map["ducks"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toLong() },
        duckPercent = map.int("duck", 0),
        visualizer = enumOr(map["viz"], VisualizerStyle.NONE),
        visualizerArgb = map.long("vizColor", 0xFFFFFFFF),
        visualizerYPermille = map.int("vizY", 820),
    ).clamped()

    private fun readMatte(map: Map<String, Any?>): Matte {
        val d = Matte()
        return Matte(
            key = enumOr(map["key"], d.key),
            keyColorArgb = map.long("keyColor", d.keyColorArgb),
            tolerance = map.int("tolerance", d.tolerance),
            softness = map.int("softness", d.softness),
            spill = map.int("spill", d.spill),
            mask = enumOr(map["mask"], d.mask),
            maskX = map.int("x", d.maskX),
            maskY = map.int("y", d.maskY),
            maskWidth = map.int("w", d.maskWidth),
            maskHeight = map.int("h", d.maskHeight),
            maskAngle = map.int("angle", d.maskAngle),
            feather = map.int("feather", d.feather),
            invert = map["invert"] == true,
            fill = enumOr(map["fill"], d.fill),
            fillColorArgb = map.long("fillColor", d.fillColorArgb),
            points = (map["points"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() },
            outline = map.int("outline", d.outline),
            outlineColorArgb = map.long("outlineColor", d.outlineColorArgb),
            text = (map["text"] as? String).orEmpty(),
            textFont = (map["textFont"] as? String) ?: d.textFont,
            cornerPercent = map.int("corner", 0),
            borderPermille = map.int("border", 0),
            borderArgb = map.long("borderColor", d.borderArgb),
            shadow = map.int("shadow", 0),
        ).clamped()
    }

    private fun Map<String, Any?>.int(key: String, fallback: Int): Int = (this[key] as? Long)?.toInt() ?: fallback

    private fun Map<String, Any?>.list(key: String): List<Any?> =
        this[key] as? List<Any?> ?: throw ProjectFormatException("Missing list field '$key'")
}
