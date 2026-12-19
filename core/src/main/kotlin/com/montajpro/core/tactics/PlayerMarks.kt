package com.montajpro.core.tactics

/** How a followed player is marked: a ring that pulses, a light on him, a turning ring, or a still ring. */
enum class PlayerMark { PULSE, SPOTLIGHT, SPIN, PLAIN }

object PlayerMarks {
    /** [spec] marked the [mark] way, keeping its colour, size and place. */
    fun apply(spec: TacticSpec, mark: PlayerMark): TacticSpec {
        if (spec.kind != TacticKind.CIRCLE) return spec
        val style = spec.style
        val motion = spec.motion
        return when (mark) {
            PlayerMark.PULSE -> spec.copy(
                ring = RingStyle.SOLID,
                style = style.copy(dashed = false, glowPercent = maxOf(style.glowPercent, 60)),
                motion = motion.copy(loop = TacticLoop.PULSE),
            )
            PlayerMark.SPOTLIGHT -> spec.copy(
                ring = RingStyle.SPOTLIGHT,
                style = style.copy(dashed = false, glowPercent = maxOf(style.glowPercent, 50)),
                motion = motion.copy(loop = TacticLoop.GLOW),
            )
            PlayerMark.SPIN -> spec.copy(
                ring = RingStyle.DASHED,
                style = style.copy(glowPercent = maxOf(style.glowPercent, 50)),
                motion = motion.copy(loop = TacticLoop.SPIN),
            )
            PlayerMark.PLAIN -> spec.copy(
                ring = RingStyle.SOLID,
                style = style.copy(dashed = false),
                motion = motion.copy(loop = TacticLoop.NONE),
            )
        }
    }

    /** Which of the marks [spec] is, or null when it has been made some other way. */
    fun of(spec: TacticSpec): PlayerMark? = when {
        spec.kind != TacticKind.CIRCLE -> null
        spec.ring == RingStyle.SPOTLIGHT -> PlayerMark.SPOTLIGHT
        spec.motion.loop == TacticLoop.SPIN -> PlayerMark.SPIN
        spec.motion.loop == TacticLoop.PULSE && spec.ring == RingStyle.SOLID -> PlayerMark.PULSE
        spec.motion.loop == TacticLoop.NONE && spec.ring == RingStyle.SOLID && !spec.style.dashed -> PlayerMark.PLAIN
        else -> null
    }
}
