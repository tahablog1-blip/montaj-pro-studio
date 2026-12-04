import com.montajpro.core.codec.Json
import com.montajpro.core.effects.Shaders
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VisualEffect

/** Writes every shader as JSON, so that tools/shaders/render.py can compile and draw them. */
fun main() {
    val effects = VisualEffect.entries.associate { effect ->
        effect.name to Shaders.passes(effect).map {
            mapOf("fragment" to it.fragment, "x" to it.directionX.toInt(), "y" to it.directionY.toInt())
        }
    }
    println(
        Json.write(
            mapOf(
                "vertex" to Shaders.VERTEX,
                "copy" to Shaders.COPY,
                "color" to Shaders.color,
                "motion" to Shaders.motion,
                "transition" to Shaders.transition,
                "transitions" to TransitionKind.entries.drop(1).associate { it.name to Shaders.transitionCode(it) },
                "effects" to effects,
            ),
        ),
    )
}
