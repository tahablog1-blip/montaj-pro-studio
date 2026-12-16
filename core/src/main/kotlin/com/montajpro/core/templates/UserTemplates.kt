package com.montajpro.core.templates

import com.montajpro.core.codec.Json
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.US_PER_MS

/**
 * Templates the user makes from a project of their own, and the file they travel in, so that
 * a template can be kept on the phone, sent to someone and opened again with "import".
 */
object UserTemplates {
    /** The start of every id, so that the user's templates never collide with the built-in ones. */
    const val ID_PREFIX = "mine-"
    const val FILE_EXTENSION = "montajtemplate"
    private const val FORMAT = "montaj-template"
    private const val VERSION = 1L
    const val MOST_SHOTS = 60
    const val MOST_TEXTS = 40
    private const val MOST_NAME = 60

    /**
     * Takes the cuts, changes, motion, colour and effects of every shot on the main track, and every
     * line of text with its look and its place in time. The pictures themselves are not kept.
     * Null when the project has no shots.
     */
    fun fromProject(project: Project, id: String, name: String): MontageTemplate? {
        val shots = project.mainTrack.clips.take(MOST_SHOTS)
        if (shots.isEmpty()) return null
        val styles = shots.map { clip ->
            ShotStyle(
                durationMs = (clip.durationUs / US_PER_MS).toInt().coerceAtLeast(MIN_SHOT_MS),
                transition = clip.transition.kind,
                transitionMs = if (clip.transition.kind == TransitionKind.NONE) 500 else (clip.transition.durationUs / US_PER_MS).toInt(),
                loop = clip.motion.loop,
                loopPercent = if (clip.motion.loop == LoopMotion.NONE) 40 else clip.motion.loopPercent,
                filter = clip.color.filter,
                filterPercent = if (clip.color.filter == ColorFilter.NONE) 100 else clip.color.filterPercent,
                effects = clip.effects,
            )
        }
        val lines = project.tracks.filter { it.type == TrackType.TEXT }
            .flatMap { it.clips }
            .filter { !it.text.isNullOrBlank() && it.textStyle != null }
            .sortedBy { it.startUs }
            .take(MOST_TEXTS)
        val texts = lines.mapIndexed { index, clip ->
            val shot = shots.indexOfLast { it.startUs <= clip.startUs }.coerceAtLeast(0)
            val words = clip.text!!.trim()
            val wholeFilm = clip.startUs <= shots.first().startUs + WHOLE_SLACK_US &&
                clip.endUs >= project.durationUs - WHOLE_SLACK_US && shots.size > 1
            TextSlot(
                id = "t$index",
                label = Said("سطر ${index + 1}", "Line ${index + 1}"),
                sample = Said(words, words),
                moment = if (wholeFilm) Moment.Whole else Moment.Shot(shot),
                style = clip.textStyle!!,
                enter = clip.motion.enter,
                exit = clip.motion.exit,
                loop = clip.motion.loop,
                delayMs = if (wholeFilm) 0 else ((clip.startUs - shots[shot].startUs) / US_PER_MS).toInt().coerceAtLeast(0),
            )
        }
        return MontageTemplate(
            id = id,
            category = TemplateCategory.MINE,
            name = name.trim().take(MOST_NAME).ifEmpty { "—" }.let { Said(it, it) },
            about = Said("${shots.size} لقطة، ${texts.size} سطر", "${shots.size} shots, ${texts.size} lines"),
            aspect = project.aspect,
            minShots = 1,
            maxShots = shots.size,
            styles = styles,
            texts = texts,
            topArgb = 0xFF2A2F45,
            bottomArgb = 0xFF0E1018,
        )
    }

    fun encode(template: MontageTemplate): String = Json.write(
        mapOf(
            "format" to FORMAT,
            "version" to VERSION,
            "name" to template.name.ar,
            "aspect" to template.aspect.name,
            "maxShots" to template.maxShots.toLong(),
            "shots" to template.styles.map { s ->
                buildMap<String, Any?> {
                    put("ms", s.durationMs.toLong())
                    if (s.transition != TransitionKind.NONE) {
                        put("transition", s.transition.name)
                        put("transitionMs", s.transitionMs.toLong())
                    }
                    if (s.loop != LoopMotion.NONE) {
                        put("loop", s.loop.name)
                        put("loopPercent", s.loopPercent.toLong())
                    }
                    if (s.filter != ColorFilter.NONE) {
                        put("filter", s.filter.name)
                        put("filterPercent", s.filterPercent.toLong())
                    }
                    if (s.effects.isNotEmpty()) put("effects", s.effects.map(ProjectCodec::effect))
                }
            },
            "texts" to template.texts.map { t ->
                mapOf(
                    "text" to t.sample.ar,
                    "shot" to ((t.moment as? Moment.Shot)?.index?.toLong() ?: -1L),
                    "style" to ProjectCodec.style(t.style),
                    "enter" to t.enter.name,
                    "exit" to t.exit.name,
                    "loop" to t.loop.name,
                    "delayMs" to t.delayMs.toLong(),
                )
            },
        ),
    )

    /** Reads a template file. Throws [IllegalArgumentException] when the file is not one. */
    fun decode(text: String, id: String): MontageTemplate {
        val root = runCatching { Json.parse(text) }.getOrNull() as? Map<*, *>
            ?: throw IllegalArgumentException("Not a template file")
        require(root["format"] == FORMAT) { "Not a template file" }
        val name = (root["name"] as? String).orEmpty().trim().take(MOST_NAME).ifEmpty { "—" }
        val styles = (root["shots"] as? List<*>).orEmpty().take(MOST_SHOTS).mapNotNull { item ->
            val m = item.stringKeys() ?: return@mapNotNull null
            ShotStyle(
                durationMs = m.int("ms", 2000).coerceIn(MIN_SHOT_MS, MAX_SHOT_MS),
                transition = enumOr(m["transition"], TransitionKind.NONE),
                transitionMs = m.int("transitionMs", 500).coerceIn(100, 3000),
                loop = enumOr(m["loop"], LoopMotion.NONE),
                loopPercent = m.int("loopPercent", 40).coerceIn(1, 100),
                filter = enumOr(m["filter"], ColorFilter.NONE),
                filterPercent = m.int("filterPercent", 100).coerceIn(0, 100),
                effects = (m["effects"] as? List<*>).orEmpty().mapNotNull { e ->
                    e.stringKeys()?.let { runCatching { ProjectCodec.readEffect(it) }.getOrNull() }
                },
            )
        }
        require(styles.isNotEmpty()) { "The template has no shots" }
        val texts = (root["texts"] as? List<*>).orEmpty().take(MOST_TEXTS).mapIndexedNotNull { index, item ->
            val m = item.stringKeys() ?: return@mapIndexedNotNull null
            val words = (m["text"] as? String)?.trim()?.take(MOST_WORDS)?.takeIf { it.isNotEmpty() }
                ?: return@mapIndexedNotNull null
            val style = m["style"].stringKeys()?.let { runCatching { ProjectCodec.readStyle(it) }.getOrNull() }
                ?: return@mapIndexedNotNull null
            val shot = m.int("shot", -1)
            TextSlot(
                id = "t$index",
                label = Said("سطر ${index + 1}", "Line ${index + 1}"),
                sample = Said(words, words),
                moment = if (shot < 0) Moment.Whole else Moment.Shot(shot.coerceAtMost(styles.size - 1)),
                style = style,
                enter = enumOr(m["enter"], EdgeMotion.FADE),
                exit = enumOr(m["exit"], EdgeMotion.FADE),
                loop = enumOr(m["loop"], LoopMotion.NONE),
                delayMs = m.int("delayMs", 0).coerceIn(0, MAX_SHOT_MS),
            )
        }
        return MontageTemplate(
            id = id,
            category = TemplateCategory.MINE,
            name = Said(name, name),
            about = Said("${styles.size} لقطة، ${texts.size} سطر", "${styles.size} shots, ${texts.size} lines"),
            aspect = enumOr(root["aspect"], AspectRatio.R9_16),
            minShots = 1,
            maxShots = styles.size,
            styles = styles,
            texts = texts,
            topArgb = 0xFF2A2F45,
            bottomArgb = 0xFF0E1018,
        )
    }

    /** A name the user can read and the phone can store. */
    fun fileName(template: MontageTemplate): String {
        val safe = template.name.ar.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_').take(40).ifEmpty { "template" }
        return "$safe.$FILE_EXTENSION"
    }

    private const val MIN_SHOT_MS = 300
    private const val MAX_SHOT_MS = 120_000
    private const val MOST_WORDS = 400
    private const val WHOLE_SLACK_US = 250_000L

    private fun Any?.stringKeys(): Map<String, Any?>? =
        (this as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }

    private fun Map<String, Any?>.int(key: String, fallback: Int): Int = (this[key] as? Number)?.toInt() ?: fallback

    private inline fun <reified T : Enum<T>> enumOr(value: Any?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: fallback
}
