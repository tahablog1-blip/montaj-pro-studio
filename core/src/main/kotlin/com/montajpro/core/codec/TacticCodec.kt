package com.montajpro.core.codec

import com.montajpro.core.model.Easing
import com.montajpro.core.tactics.ArrowHead
import com.montajpro.core.tactics.ArrowPath
import com.montajpro.core.tactics.LabelLook
import com.montajpro.core.tactics.MarkerGlyph
import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.RingStyle
import com.montajpro.core.tactics.TacticEnter
import com.montajpro.core.tactics.TacticExit
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticLoop
import com.montajpro.core.tactics.TacticMotion
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.TacticStyle
import com.montajpro.core.tactics.ZoneForm
import com.montajpro.core.tactics.accepts
import com.montajpro.core.tactics.sanitised

/** Tactical elements inside a project file. Settings left at their defaults are read back as those. */
internal object TacticCodec {
    fun spec(s: TacticSpec): Map<String, Any?> = buildMap {
        val plain = TacticSpec(s.kind, s.points)
        put("kind", s.kind.name)
        put("points", s.points)
        put(
            "style",
            mapOf(
                "color" to s.style.color, "color2" to s.style.color2, "gradient" to s.style.gradient,
                "width" to s.style.widthPermille, "opacity" to s.style.opacityPercent,
                "fill" to s.style.fillPercent, "glow" to s.style.glowPercent, "dashed" to s.style.dashed,
            ),
        )
        put(
            "motion",
            mapOf(
                "enter" to s.motion.enter.name, "enterUs" to s.motion.enterUs,
                "exit" to s.motion.exit.name, "exitUs" to s.motion.exitUs, "delayUs" to s.motion.delayUs,
                "loop" to s.motion.loop.name, "speed" to s.motion.speedPercent, "easing" to s.motion.easing.name,
            ),
        )
        if (s.sizePermille != plain.sizePermille) put("size", s.sizePermille)
        if (s.flattenPercent != plain.flattenPercent) put("flatten", s.flattenPercent)
        if (s.ring != plain.ring) put("ring", s.ring.name)
        if (s.bendPercent != plain.bendPercent) put("bend", s.bendPercent)
        if (s.tail != plain.tail) put("tail", s.tail.name)
        if (s.head != plain.head) put("head", s.head.name)
        if (s.headPercent != plain.headPercent) put("headSize", s.headPercent)
        if (s.twin) put("twin", true)
        if (s.taper) put("taper", true)
        if (s.smooth) put("smooth", true)
        if (!s.dots) put("dots", false)
        if (s.zone != plain.zone) put("zone", s.zone.name)
        if (s.text.isNotEmpty()) put("text", s.text)
        if (s.number.isNotEmpty()) put("number", s.number)
        s.directionDegrees?.let { put("direction", it) }
        if (s.dimPercent != plain.dimPercent) put("dim", s.dimPercent)
        if (s.glyph != plain.glyph) put("glyph", s.glyph.name)
        if (s.path != plain.path) put("path", s.path.name)
        if (s.look != plain.look) put("look", s.look.name)
        if (s.spreadDegrees != plain.spreadDegrees) put("spread", s.spreadDegrees)
        if (s.scaleMetres != plain.scaleMetres) put("metres", s.scaleMetres)
        if (s.columns != plain.columns) put("columns", s.columns)
        if (s.rows != plain.rows) put("rows", s.rows)
        if (s.rotationDegrees != plain.rotationDegrees) put("rotation", s.rotationDegrees)
        if (s.textPercent != plain.textPercent) put("textSize", s.textPercent)
        if (s.outline) put("outline", true)
        if (s.lineHead) put("lineHead", true)
        if (s.spanTenths != plain.spanTenths) put("span", s.spanTenths)
        if (s.trail) put("trail", true)
        if (s.ends) put("ends", true)
        if (s.keys.isNotEmpty()) {
            put("keys", s.keys.map { mapOf("at" to it.atUs, "points" to it.points, "easing" to it.easing.name) })
        }
    }

    /** Null when the clip carries no element; an element that cannot be drawn is an error. */
    fun readSpec(value: Any?): TacticSpec? {
        val map = value.asMap() ?: return null
        val kind = enumOrNull<TacticKind>(map["kind"]) ?: throw ProjectFormatException("Unknown tactical element")
        val points = points(map["points"])
        if (!kind.accepts(points)) throw ProjectFormatException("Tactical element with the wrong number of points")
        val plain = TacticSpec(kind, points)
        val style = map["style"].asMap().orEmpty()
        val motion = map["motion"].asMap().orEmpty()
        val s = TacticStyle()
        val m = TacticMotion()
        return TacticSpec(
            kind = kind,
            points = points,
            style = TacticStyle(
                color = style.int("color", s.color),
                color2 = style.int("color2", s.color2),
                gradient = style["gradient"] == true,
                widthPermille = style.int("width", s.widthPermille),
                opacityPercent = style.int("opacity", s.opacityPercent),
                fillPercent = style.int("fill", s.fillPercent),
                glowPercent = style.int("glow", s.glowPercent),
                dashed = style["dashed"] == true,
            ),
            motion = TacticMotion(
                enter = enumOr(motion["enter"], m.enter),
                enterUs = motion.long("enterUs", m.enterUs),
                exit = enumOr(motion["exit"], m.exit),
                exitUs = motion.long("exitUs", m.exitUs),
                delayUs = motion.long("delayUs", m.delayUs),
                loop = enumOr<TacticLoop>(motion["loop"], m.loop),
                speedPercent = motion.int("speed", m.speedPercent),
                easing = enumOr(motion["easing"], m.easing),
            ),
            sizePermille = map.int("size", plain.sizePermille),
            flattenPercent = map.int("flatten", plain.flattenPercent),
            ring = enumOr(map["ring"], RingStyle.SOLID),
            bendPercent = map.int("bend", 0),
            tail = enumOr(map["tail"], ArrowHead.NONE),
            head = enumOr(map["head"], ArrowHead.TRIANGLE),
            headPercent = map.int("headSize", plain.headPercent),
            twin = map["twin"] == true,
            taper = map["taper"] == true,
            smooth = map["smooth"] == true,
            dots = map["dots"] != false,
            zone = enumOr(map["zone"], ZoneForm.RECT),
            text = map["text"] as? String ?: "",
            number = map["number"] as? String ?: "",
            directionDegrees = (map["direction"] as? Long)?.toInt(),
            dimPercent = map.int("dim", plain.dimPercent),
            keys = (map["keys"] as? List<Any?>).orEmpty().mapNotNull { item ->
                val key = item.asMap() ?: return@mapNotNull null
                val at = key["at"] as? Long ?: return@mapNotNull null
                GeometryKey(at, points(key["points"]), enumOr(key["easing"], Easing.LINEAR))
            },
            glyph = enumOr(map["glyph"], plain.glyph),
            path = enumOr(map["path"], plain.path),
            look = enumOr(map["look"], plain.look),
            spreadDegrees = map.int("spread", plain.spreadDegrees),
            scaleMetres = map.int("metres", plain.scaleMetres),
            columns = map.int("columns", plain.columns),
            rows = map.int("rows", plain.rows),
            rotationDegrees = map.int("rotation", plain.rotationDegrees),
            textPercent = map.int("textSize", plain.textPercent),
            outline = map["outline"] == true,
            lineHead = map["lineHead"] == true,
            spanTenths = map.int("span", plain.spanTenths),
            trail = map["trail"] == true,
            ends = map["ends"] == true,
        ).sanitised()
    }

    private fun points(value: Any?): List<Float> =
        (value as? List<Any?>).orEmpty().map {
            (it as? Number)?.toFloat() ?: throw ProjectFormatException("A position that is not a number")
        }

    private inline fun <reified T : Enum<T>> enumOrNull(value: Any?): T? = enumValues<T>().firstOrNull { it.name == value }

    private inline fun <reified T : Enum<T>> enumOr(value: Any?, fallback: T): T = enumOrNull<T>(value) ?: fallback

    @Suppress("UNCHECKED_CAST")
    private fun Any?.asMap(): Map<String, Any?>? = this as? Map<String, Any?>

    private fun Map<String, Any?>.int(key: String, fallback: Int): Int = (this[key] as? Long)?.toInt() ?: fallback

    private fun Map<String, Any?>.long(key: String, fallback: Long): Long = this[key] as? Long ?: fallback
}
