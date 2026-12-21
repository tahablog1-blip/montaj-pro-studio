import com.montajpro.core.codec.Json
import com.montajpro.core.effects.ColorGrade
import com.montajpro.core.effects.ShaderUniforms
import com.montajpro.core.effects.Shaders
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.EffectOption
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VisualEffect

private const val WIDTH = 270
private const val HEIGHT = 480

/** Writes every shader as JSON, so that tools/shaders/render.py can compile and draw them. */
fun main() {
    // Each effect with its settings as first added, and with each of its settings changed in turn,
    // so that the check can tell a setting that reaches the shader from one that does not.
    val effects = VisualEffect.entries.associate { effect ->
        val plain = ClipEffect(effect, intensity = 70)
        val variants = buildMap {
            put("plain", plain)
            put("strength", plain.copy(intensity = 20))
            put("opacity", plain.copy(opacityPercent = 40))
            if (EffectOption.SPEED in effect.options) put("speed", plain.copy(speedPercent = 230))
            if (EffectOption.SCALE in effect.options) put("scale", plain.copy(scalePercent = 250))
            if (EffectOption.COLOR in effect.options) put("color", plain.copy(colorArgb = 0xFF00E5FF))
            if (EffectOption.ANGLE in effect.options) {
                put("angle", plain.copy(angleDegrees = (effect.defaultAngle + 115) % 360))
            }
        }
        effect.name to mapOf(
            "fragment" to Shaders.effect(effect),
            "variants" to variants.mapValues { (_, variant) ->
                listOf(0.6f, 0.13f, 1.37f).map { seconds ->
                    ShaderUniforms.effect(variant, WIDTH, HEIGHT, seconds).mapValues { it.value.toList() }
                }
            },
        )
    }
    println(
        Json.write(
            mapOf(
                "vertex" to Shaders.VERTEX,
                "copy" to Shaders.COPY,
                "color" to Shaders.color,
                "motion" to Shaders.motion,
                "transitions" to TransitionKind.entries.drop(1).filterNot { it.mixes }
                    .associate { it.name to Shaders.transition(it) },
                "mixes" to TransitionKind.entries.filter { it.mixes }.associate { it.name to Shaders.transition(it) },
                "effects" to effects,
                "filters" to ColorFilter.entries.drop(1).associate { filter ->
                    val uniforms = ShaderUniforms.color(ColorGrade.uniforms(ColorSpec(filter)), WIDTH, HEIGHT)
                    filter.name to uniforms.mapValues { it.value.toList() }
                },
            ),
        ),
    )
}
