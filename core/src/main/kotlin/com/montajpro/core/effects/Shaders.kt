package com.montajpro.core.effects

import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VisualEffect

/**
 * GLSL ES 1.00 sources, written for this app. They are plain text here so that the video pipeline,
 * the thumbnails in the editor and the desktop check (tools/shaders/run.sh) run the same code.
 *
 * Texture coordinates start at the bottom left, so "up" on screen is a growing y.
 * Sizes are fractions of the frame, so a small preview and a large export look alike.
 */
object Shaders {

    const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
}
"""

    internal const val HEADER = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform vec2 uResolution;
uniform float uTime;
uniform float uIntensity;
varying vec2 vTexSamplingCoord;

// One short side of the frame, expressed in texture coordinates on each axis.
vec2 shortSide() { return vec2(min(uResolution.x, uResolution.y)) / uResolution; }
float hash(vec2 p) {
  p = fract(p * vec2(123.34, 456.21));
  p += dot(p, p + 45.32);
  return fract(p.x * p.y);
}
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
vec3 pick(vec2 uv) { return texture2D(uTexSampler, clamp(uv, 0.0, 1.0)).rgb; }
vec3 screenBlend(vec3 a, vec3 b) { return 1.0 - (1.0 - a) * (1.0 - clamp(b, 0.0, 1.0)); }
"""

    internal const val DISK_BLUR = """
vec3 disk(vec2 uv, float radius) {
  vec3 sum = pick(uv);
  vec2 unit = shortSide() * radius;
  for (int i = 1; i < 40; i++) {
    float f = float(i) / 40.0;
    float a = float(i) * 2.399963;
    sum += pick(uv + vec2(cos(a), sin(a)) * sqrt(f) * unit);
  }
  return sum / 40.0;
}
"""

    /** Draws the input unchanged; used while an effect is not active. */
    const val COPY = """
precision mediump float;
uniform sampler2D uTexSampler;
varying vec2 vTexSamplingCoord;
void main() { gl_FragColor = texture2D(uTexSampler, vTexSamplingCoord); }
"""

    /*
     * What every effect is given besides the common values. uDir points the way the user chose, in
     * texture coordinates; uColored is 0 when the effect should keep its own colours.
     */
    private const val SETTINGS = """
uniform float uScale;
uniform float uOpacity;
uniform vec3 uColor;
uniform float uColored;
uniform vec2 uDir;
"""

    /** Every effect writes its result in effectMain, which is then laid over the input at uOpacity. */
    private const val OVERLAY = """
void main() {
  effectMain();
  vec3 original = texture2D(uTexSampler, vTexSamplingCoord).rgb;
  gl_FragColor = vec4(mix(original, gl_FragColor.rgb, uOpacity), 1.0);
}
"""

    internal fun shader(body: String, helpers: String = ""): String = HEADER + SETTINGS + helpers + body + OVERLAY

    /** The fragment shader of an effect. */
    fun effect(effect: VisualEffect): String = when (effect) {
        VisualEffect.BLUR -> shader(
            """
void effectMain() {
  gl_FragColor = vec4(disk(vTexSamplingCoord, 0.045 * uIntensity), 1.0);
}
""",
            DISK_BLUR,
        )

        // Samples spread on a spiral and weighted by a bell curve.
        VisualEffect.GAUSSIAN -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 unit = shortSide() * 0.06 * uIntensity;
  vec3 sum = pick(uv);
  float total = 1.0;
  for (int i = 1; i < 72; i++) {
    float r = sqrt(float(i) / 72.0);
    float a = float(i) * 2.399963;
    float weight = exp(-3.0 * r * r);
    sum += pick(uv + vec2(cos(a), sin(a)) * r * unit) * weight;
    total += weight;
  }
  gl_FragColor = vec4(sum / total, 1.0);
}
""",
        )

        VisualEffect.MOTION_BLUR -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 span = uDir * shortSide() * 0.16 * uIntensity;
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 32; i++) {
    sum += pick(uv + (float(i) / 31.0 - 0.5) * span);
  }
  gl_FragColor = vec4(sum / 32.0, 1.0);
}
""",
        )

        VisualEffect.SHARPEN -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 texel = shortSide() / 540.0 * 1.5 * uScale;
  vec3 c = pick(uv);
  vec3 around = pick(uv + vec2(texel.x, 0.0)) + pick(uv - vec2(texel.x, 0.0))
              + pick(uv + vec2(0.0, texel.y)) + pick(uv - vec2(0.0, texel.y));
  float amount = 2.0 * uIntensity;
  gl_FragColor = vec4(clamp(c * (1.0 + 4.0 * amount) - around * amount, 0.0, 1.0), 1.0);
}
""",
        )

        VisualEffect.PIXELATE -> shader(
            """
void effectMain() {
  float cell = max(1.0, min(uResolution.x, uResolution.y) * 0.06 * uIntensity);
  vec2 position = vTexSamplingCoord * uResolution;
  vec2 centre = (floor((position - uResolution * 0.5) / cell) + 0.5) * cell + uResolution * 0.5;
  gl_FragColor = vec4(pick(centre / uResolution), 1.0);
}
""",
        )

        VisualEffect.GLOW -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 unit = shortSide() * 0.06 * uScale;
  vec3 halo = vec3(0.0);
  for (int i = 0; i < 64; i++) {
    float f = (float(i) + 0.5) / 64.0;
    float a = float(i) * 2.399963;
    vec3 s = pick(uv + vec2(cos(a), sin(a)) * sqrt(f) * unit);
    halo += s * smoothstep(0.35, 0.9, luma(s));
  }
  halo *= mix(vec3(1.0), uColor, uColored) / 64.0;
  vec3 c = pick(uv);
  vec3 lit = screenBlend(c, halo * 2.4);
  lit = screenBlend(lit, c * smoothstep(0.55, 1.0, luma(c)) * 0.5);
  gl_FragColor = vec4(mix(c, lit, uIntensity), 1.0);
}
""",
        )

        VisualEffect.NEON -> shader(
            """
float light(vec2 uv) { return luma(pick(uv)); }
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 s = shortSide() / 540.0 * 2.0 * uScale;
  float tl = light(uv + vec2(-s.x, s.y)), tc = light(uv + vec2(0.0, s.y)), tr = light(uv + s);
  float ml = light(uv + vec2(-s.x, 0.0)), mr = light(uv + vec2(s.x, 0.0));
  float bl = light(uv - s), bc = light(uv - vec2(0.0, s.y)), br = light(uv + vec2(s.x, -s.y));
  float gx = tr + 2.0 * mr + br - tl - 2.0 * ml - bl;
  float gy = tl + 2.0 * tc + tr - bl - 2.0 * bc - br;
  float edge = clamp(length(vec2(gx, gy)) * 1.6, 0.0, 1.0);
  vec3 hue = 0.5 + 0.5 * cos(6.2831853 * (uv.x * 0.6 + uv.y * 0.4 + uTime * 0.15) + vec3(0.0, 2.1, 4.2));
  hue = mix(hue, uColor, uColored);
  vec3 c = pick(uv);
  vec3 neon = c * 0.22 + hue * edge * 1.4;
  gl_FragColor = vec4(clamp(mix(c, neon, uIntensity), 0.0, 1.0), 1.0);
}
""",
        )

        VisualEffect.LIGHT_LEAK -> shader(
            """
float blob(vec2 uv, vec2 centre, float radius) {
  vec2 d = (uv - centre) / shortSide();
  return smoothstep(radius, 0.0, length(d));
}
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  float t = uTime;
  vec2 first = vec2(0.05 + 0.15 * sin(t * 0.9), 0.75 + 0.15 * cos(t * 0.7));
  vec2 second = vec2(0.95 + 0.12 * cos(t * 0.6), 0.25 + 0.2 * sin(t * 0.8));
  vec3 warm = mix(vec3(1.0, 0.45, 0.12), uColor, uColored);
  vec3 cool = mix(vec3(1.0, 0.18, 0.45), uColor * 0.8, uColored);
  vec3 leak = warm * blob(uv, first, 0.95 * uScale) + cool * blob(uv, second, 0.8 * uScale);
  gl_FragColor = vec4(screenBlend(pick(uv), leak * uIntensity), 1.0);
}
""",
        )

        VisualEffect.PARTICLES -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 p = uv / shortSide() / uScale;
  vec2 across = vec2(uDir.y, -uDir.x);
  float t = mod(uTime, 600.0);
  float glow = 0.0;
  for (int layer = 0; layer < 3; layer++) {
    float l = float(layer);
    float density = 6.0 + l * 4.0;
    // The grid slides the way the particles travel, swaying across it.
    vec2 q = p * density - across * (sin(t * 0.4 + l) * 0.5) - uDir * (t * (0.5 + 0.25 * l));
    vec2 cell = floor(q);
    vec2 inside = fract(q) - 0.5;
    float seed = hash(cell + l * 17.0);
    vec2 jitter = vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5;
    float d = length(inside - jitter * 0.6);
    float size = 0.05 + 0.09 * hash(cell + 11.3);
    float twinkle = 0.65 + 0.35 * sin(t * 3.0 + seed * 40.0);
    glow += step(0.62, seed) * smoothstep(size, 0.0, d) * twinkle;
  }
  vec3 c = pick(uv);
  vec3 tone = mix(vec3(1.0, 0.92, 0.7), uColor, uColored);
  gl_FragColor = vec4(screenBlend(c, tone * glow * 1.4 * uIntensity), 1.0);
}
""",
        )

        VisualEffect.COLOR_SHIFT -> shader(
            """
void effectMain() {
  vec3 c = pick(vTexSamplingCoord);
  float angle = uTime * 2.2 + 1.6;
  float cosA = cos(angle);
  float sinA = sin(angle);
  vec3 axis = vec3(0.57735);
  vec3 turned = c * cosA + cross(axis, c) * sinA + axis * dot(axis, c) * (1.0 - cosA);
  gl_FragColor = vec4(clamp(mix(c, turned, uIntensity), 0.0, 1.0), 1.0);
}
""",
        )

        VisualEffect.RGB_SPLIT -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 offset = uDir * 0.031 * uIntensity;
  gl_FragColor = vec4(pick(uv + offset).r, pick(uv).g, pick(uv - offset).b, 1.0);
}
""",
        )

        VisualEffect.CHROMATIC -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 away = uv - 0.5;
  vec2 offset = away * dot(away, away) * 0.22 * uIntensity + away * 0.012 * uIntensity;
  gl_FragColor = vec4(pick(uv - offset).r, pick(uv).g, pick(uv + offset).b, 1.0);
}
""",
        )

        VisualEffect.GLITCH -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  float tick = floor(mod(uTime, 60.0) * 12.0);
  float band = floor(uv.y * 18.0 / uScale + hash(vec2(tick, 1.0)) * 7.0);
  float chosen = step(1.0 - 0.45 * uIntensity, hash(vec2(band, tick)));
  float shift = (hash(vec2(band + 5.0, tick)) - 0.5) * 0.22 * uIntensity * chosen;
  vec2 moved = vec2(fract(uv.x + shift), uv.y);
  float split = (0.006 + 0.02 * chosen) * uIntensity;
  vec3 c = vec3(pick(moved + vec2(split, 0.0)).r, pick(moved).g, pick(moved - vec2(split, 0.0)).b);
  float line = step(0.985, hash(vec2(floor(uv.y * 240.0 / uScale), tick)));
  c = mix(c, vec3(1.0) - c, line * uIntensity);
  gl_FragColor = vec4(c, 1.0);
}
""",
        )

        VisualEffect.DISTORTION -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  float t = mod(uTime, 62.8318);
  uv.x += sin(uv.y * 22.0 / uScale + t * 5.0) * 0.025 * uIntensity;
  uv.y += sin(uv.x * 19.0 / uScale + t * 4.0) * 0.014 * uIntensity;
  gl_FragColor = vec4(pick(uv), 1.0);
}
""",
        )

        VisualEffect.SHAKE -> shader(
            """
void effectMain() {
  float t = mod(uTime, 62.8318);
  vec2 offset = vec2(sin(t * 47.0) + 0.5 * sin(t * 83.0), cos(t * 53.0) + 0.5 * sin(t * 71.0));
  float zoom = 1.0 + 0.09 * uIntensity;
  vec2 uv = (vTexSamplingCoord - 0.5) / zoom + 0.5 + offset * 0.022 * uIntensity;
  gl_FragColor = vec4(pick(uv), 1.0);
}
""",
        )

        VisualEffect.ZOOM_PULSE -> shader(
            """
void effectMain() {
  float beat = pow(abs(sin(mod(uTime, 100.0) * 4.1)), 6.0);
  float zoom = 1.0 + (0.04 + 0.22 * beat) * uIntensity;
  gl_FragColor = vec4(pick((vTexSamplingCoord - 0.5) / zoom + 0.5), 1.0);
}
""",
        )

        VisualEffect.VHS -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  float t = mod(uTime, 60.0);
  float tracking = smoothstep(0.06, 0.0, abs(uv.y - fract(1.0 - t * 0.23)));
  uv.x += (sin(uv.y * 90.0 / uScale + t * 9.0) * 0.0025 + tracking * (hash(vec2(floor(uv.y * 300.0), t)) - 0.5) * 0.05)
          * uIntensity;
  float bleed = 0.012 * uIntensity;
  vec3 c = vec3(pick(uv + vec2(bleed, 0.0)).r, pick(uv).g, pick(uv - vec2(bleed * 0.6, 0.0)).b);
  c = mix(c, vec3(luma(c)), 0.25 * uIntensity);
  c = c * (1.0 - 0.12 * uIntensity) + 0.07 * uIntensity;
  float scan = 0.5 + 0.5 * sin(uv.y * 270.0 / uScale * 6.2831853 / 2.0);
  c *= 1.0 - 0.22 * uIntensity * scan;
  vec2 cell = floor(vTexSamplingCoord / (shortSide() / 360.0 * uScale));
  c += (hash(cell + floor(t * 30.0)) - 0.5) * 0.18 * uIntensity;
  c += tracking * 0.18 * uIntensity;
  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
""",
        )

        VisualEffect.NOISE -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 cell = floor(uv / (shortSide() / 270.0 * uScale));
  float frame = floor(mod(uTime, 60.0) * 24.0);
  vec3 n = vec3(hash(cell + frame), hash(cell + frame + 19.0), hash(cell + frame + 37.0)) - 0.5;
  gl_FragColor = vec4(clamp(pick(uv) + n * 0.7 * uIntensity, 0.0, 1.0), 1.0);
}
""",
        )

        VisualEffect.GRAIN -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  vec2 cell = floor(uv / (shortSide() / 540.0 * uScale));
  float n = hash(cell + floor(mod(uTime, 60.0) * 24.0) * 1.7) - 0.5;
  vec3 c = pick(uv);
  float midtones = 1.0 - abs(luma(c) - 0.5) * 1.2;
  gl_FragColor = vec4(clamp(c + n * 0.42 * uIntensity * midtones, 0.0, 1.0), 1.0);
}
""",
        )

        VisualEffect.RETRO -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  float t = floor(mod(uTime, 60.0) * 18.0);
  vec3 c = pick(uv);
  vec3 tone = mix(vec3(1.12, 0.96, 0.72), uColor * 1.15, uColored);
  vec3 old = vec3(luma(c)) * tone + vec3(0.06, 0.03, 0.0);
  old = mix(old, floor(old * 9.0 + 0.5) / 9.0, 0.35);
  float column = floor(uv.x * 220.0);
  float scratch = step(0.992, hash(vec2(column, t))) * step(0.3, hash(vec2(floor(uv.y * 6.0), t + column)));
  old += scratch * 0.35;
  old *= 0.92 + 0.14 * hash(vec2(t, 3.0));
  vec2 d = uv - 0.5;
  old *= 1.0 - smoothstep(0.18, 0.55, dot(d, d)) * 0.6;
  gl_FragColor = vec4(clamp(mix(c, old, uIntensity), 0.0, 1.0), 1.0);
}
""",
        )

        VisualEffect.VIGNETTE -> shader(
            """
void effectMain() {
  vec2 uv = vTexSamplingCoord;
  float edge = length((uv - 0.5) * 2.0) / 1.41421;
  float shade = smoothstep(0.35 * uScale, 0.95 * uScale, edge) * uIntensity;
  gl_FragColor = vec4(mix(pick(uv), uColor * uColored, shade), 1.0);
}
""",
        )

        else -> MoreEffects.fragment(effect)
    }

    /** Colour grading; its uniforms are the fields of [ColorUniforms]. */
    /**
     * Removes part of a clip: a colour key with spill taken out, then a shape mask. What is removed
     * shows [uFill], or the clip itself blurred when uFillBlur is 1.
     */
    val matte: String = HEADER + DISK_BLUR + """
uniform float uKeyOn;
uniform vec3 uKey;
uniform float uTolerance;
uniform float uSoftness;
uniform float uSpill;
uniform float uMaskKind;
uniform vec2 uCenter;
uniform vec2 uHalf;
uniform float uAngle;
uniform float uFeather;
uniform float uInvert;
uniform float uFillBlur;
uniform vec3 uFill;
uniform vec4 uP0;
uniform vec4 uP1;
uniform vec4 uP2;
uniform vec4 uP3;
uniform vec4 uP4;
uniform vec4 uP5;

// One edge of the drawn outline: flips [odd] when a ray from p crosses it, and keeps the nearest distance.
void edge(vec2 a, vec2 b, vec2 p, vec2 scale, inout float odd, inout float near) {
  if ((a.y > p.y) != (b.y > p.y)) {
    float x = (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x;
    if (p.x < x) odd = 1.0 - odd;
  }
  vec2 pa = (p - a) * scale;
  vec2 ba = (b - a) * scale;
  float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.000001), 0.0, 1.0);
  near = min(near, length(pa - ba * h));
}

vec2 chroma(vec3 c) {
  return vec2(-0.1687 * c.r - 0.3313 * c.g + 0.5 * c.b, 0.5 * c.r - 0.4187 * c.g - 0.0813 * c.b);
}

// Distance from a heart with its point at the bottom and its top at about 1.1, negative inside.
float heartDistance(vec2 p) {
  p.x = abs(p.x);
  if (p.y + p.x > 1.0) return length(p - vec2(0.25, 0.75)) - 0.35355339;
  vec2 a = p - vec2(0.0, 1.0);
  vec2 b = p - 0.5 * max(p.x + p.y, 0.0);
  return sqrt(min(dot(a, a), dot(b, b))) * sign(p.x - p.y);
}

// Distance from a five-pointed star with a point at the top, one unit out, negative inside.
float starDistance(vec2 p) {
  vec2 k1 = vec2(0.809016994, -0.587785252);
  vec2 k2 = vec2(-0.809016994, -0.587785252);
  p.x = abs(p.x);
  p -= 2.0 * max(dot(k1, p), 0.0) * k1;
  p -= 2.0 * max(dot(k2, p), 0.0) * k2;
  p.x = abs(p.x);
  p.y -= 1.0;
  vec2 ba = 0.45 * vec2(-k1.y, k1.x) - vec2(0.0, 1.0);
  float h = clamp(dot(p, ba) / dot(ba, ba), 0.0, 1.0);
  return length(p - ba * h) * sign(p.y * ba.x - p.x * ba.y);
}

// A point given in the mask's own turned frame, back in texture coordinates.
vec2 maskToUv(vec2 r, vec2 scale) {
  float s = sin(uAngle);
  float k = cos(uAngle);
  return uCenter + vec2(k * r.x + s * r.y, -s * r.x + k * r.y) / scale;
}

// Fills the shape from the picture just outside it: across from the two sides, and from above and
// below, each weighted by how near its own edges are.
vec3 patchFill(vec2 uv) {
  vec2 scale = uResolution / min(uResolution.x, uResolution.y);
  vec2 p = (uv - uCenter) * scale;
  float s = sin(uAngle);
  float k = cos(uAngle);
  vec2 q = vec2(k * p.x - s * p.y, s * p.x + k * p.y);
  vec2 h = max(uHalf, vec2(0.001)) * (1.06 + uFeather);
  vec3 left = pick(maskToUv(vec2(-h.x, q.y), scale));
  vec3 right = pick(maskToUv(vec2(h.x, q.y), scale));
  vec3 top = pick(maskToUv(vec2(q.x, -h.y), scale));
  vec3 bottom = pick(maskToUv(vec2(q.x, h.y), scale));
  float tx = clamp((q.x + h.x) / (2.0 * h.x), 0.0, 1.0);
  float ty = clamp((q.y + h.y) / (2.0 * h.y), 0.0, 1.0);
  vec3 across = mix(left, right, tx);
  vec3 down = mix(top, bottom, ty);
  float dx = min(tx, 1.0 - tx);
  float dy = min(ty, 1.0 - ty);
  return mix(down, across, dy / (dx + dy + 0.0001));
}

void main() {
  vec2 uv = vTexSamplingCoord;
  vec3 c = texture2D(uTexSampler, uv).rgb;
  float keep = 1.0;
  if (uKeyOn > 0.5) {
    float d = distance(chroma(c), chroma(uKey));
    keep = smoothstep(uTolerance, uTolerance + uSoftness + 0.001, d);
    // Near the key colour the edges keep a tint of it; grey them towards their own brightness.
    float near = 1.0 - smoothstep(uTolerance, uTolerance + uSoftness + 0.2, d);
    c = mix(c, vec3(luma(c)), uSpill * near);
  }
  if (uMaskKind > 3.5 && uMaskKind < 4.5) {
    vec2 scale = uResolution / min(uResolution.x, uResolution.y);
    float odd = 0.0;
    float near = 10.0;
    edge(uP0.xy, uP0.zw, uv, scale, odd, near);
    edge(uP0.zw, uP1.xy, uv, scale, odd, near);
    edge(uP1.xy, uP1.zw, uv, scale, odd, near);
    edge(uP1.zw, uP2.xy, uv, scale, odd, near);
    edge(uP2.xy, uP2.zw, uv, scale, odd, near);
    edge(uP2.zw, uP3.xy, uv, scale, odd, near);
    edge(uP3.xy, uP3.zw, uv, scale, odd, near);
    edge(uP3.zw, uP4.xy, uv, scale, odd, near);
    edge(uP4.xy, uP4.zw, uv, scale, odd, near);
    edge(uP4.zw, uP5.xy, uv, scale, odd, near);
    edge(uP5.xy, uP5.zw, uv, scale, odd, near);
    edge(uP5.zw, uP0.xy, uv, scale, odd, near);
    float signedDist = odd > 0.5 ? -near : near;
    float f = uFeather * 0.2 + 0.001;
    float inside = 1.0 - smoothstep(-f, f, signedDist);
    if (uInvert > 0.5) inside = 1.0 - inside;
    keep *= inside;
  } else if (uMaskKind > 0.5) {
    vec2 p = (uv - uCenter) * uResolution / min(uResolution.x, uResolution.y);
    float s = sin(uAngle);
    float k = cos(uAngle);
    p = vec2(k * p.x - s * p.y, s * p.x + k * p.y);
    float inside;
    if (uMaskKind < 1.5) {
      vec2 q = abs(p) / max(uHalf, vec2(0.001));
      float edge = max(q.x, q.y);
      inside = 1.0 - smoothstep(1.0 - uFeather, 1.0 + uFeather + 0.001, edge);
    } else if (uMaskKind < 2.5) {
      float edge = length(p / max(uHalf, vec2(0.001)));
      inside = 1.0 - smoothstep(1.0 - uFeather, 1.0 + uFeather + 0.001, edge);
    } else if (uMaskKind < 3.5) {
      inside = 1.0 - smoothstep(-uFeather * 0.5, uFeather * 0.5 + 0.001, p.y);
    } else {
      vec2 q = p / max(uHalf, vec2(0.001));
      float d = uMaskKind < 5.5
        ? heartDistance(vec2(q.x * 0.604, (q.y + 1.0) * 0.552)) / 0.552
        : starDistance(q);
      inside = 1.0 - smoothstep(-uFeather * 0.5, uFeather * 0.5 + 0.001, d);
    }
    if (uInvert > 0.5) inside = 1.0 - inside;
    keep *= inside;
  }
  vec3 fill = uFill;
  if (uFillBlur > 1.5 && uMaskKind > 0.5 && uMaskKind < 2.5) fill = patchFill(uv);
  else if (uFillBlur > 0.5) fill = disk(uv, 0.08);
  gl_FragColor = vec4(mix(fill, c, keep), 1.0);
}
"""

    /** Keeps the person that [uMask] marks (1 where they are, rows from the bottom like the frame). */
    val person: String = HEADER + DISK_BLUR + """
uniform sampler2D uMask;
uniform float uFillBlur;
uniform vec3 uFill;
uniform vec2 uOutline;
uniform vec3 uOutlineColor;

void main() {
  vec2 uv = vTexSamplingCoord;
  vec3 c = texture2D(uTexSampler, uv).rgb;
  float keep = smoothstep(0.3, 0.7, texture2D(uMask, uv).r);
  vec3 fill = uFillBlur > 0.5 ? disk(uv, 0.08) : uFill;
  if (uOutline.x > 0.0) {
    // The mask grown outwards: a solid ring close to the person and a softer glow beyond it.
    float ring = 0.0;
    float glow = 0.0;
    for (int i = 0; i < 16; i++) {
      float a = float(i) * 0.3927;
      vec2 d = vec2(cos(a), sin(a)) * uOutline;
      ring = max(ring, texture2D(uMask, uv + d).r);
      glow = max(glow, texture2D(uMask, uv + d * 2.2).r);
    }
    float line = smoothstep(0.3, 0.7, ring);
    float halo = smoothstep(0.3, 0.7, glow) * 0.45;
    fill = mix(fill, uOutlineColor, max(line, halo) * (1.0 - keep));
  }
  gl_FragColor = vec4(mix(fill, c, keep), 1.0);
}
"""

    val color: String = HEADER + """
uniform float uExposure;
uniform float uBrightness;
uniform float uContrast;
uniform float uSaturation;
uniform float uTemperature;
uniform float uTint;
uniform float uHighlights;
uniform float uShadows;
uniform float uSepia;
uniform float uFade;
uniform float uTeal;
uniform float uGamma;
uniform float uHue;
uniform float uMono;
uniform vec3 uMonoWeights;
uniform vec3 uShadowTint;
uniform vec3 uHighlightTint;
void main() {
  vec3 c = pick(vTexSamplingCoord);
  c *= pow(2.0, uExposure);
  c += uBrightness;
  c = pow(max(c, 0.0), vec3(uGamma));
  c = (c - 0.5) * uContrast + 0.5;
  c.r += 0.14 * uTemperature;
  c.b -= 0.14 * uTemperature;
  c.g -= 0.11 * uTint;
  c = clamp(c, 0.0, 1.0);
  float l = luma(c);
  c += uHighlights * 0.28 * smoothstep(0.45, 1.0, l);
  c += uShadows * 0.28 * (1.0 - smoothstep(0.0, 0.55, l));
  // Turning the colour about the grey axis changes hue and leaves greys alone.
  vec3 axis = vec3(0.57735);
  c = c * cos(uHue) + cross(axis, c) * sin(uHue) + axis * dot(axis, c) * (1.0 - cos(uHue));
  c = mix(vec3(luma(c)), c, uSaturation);
  c = mix(c, vec3(dot(c, uMonoWeights)), uMono);
  vec3 split = mix(vec3(-0.09, 0.03, 0.09), vec3(0.11, 0.025, -0.09), smoothstep(0.2, 0.8, l));
  c += split * uTeal;
  c += uShadowTint * (1.0 - smoothstep(0.0, 0.65, l)) + uHighlightTint * smoothstep(0.35, 1.0, l);
  vec3 sepia = vec3(dot(c, vec3(0.393, 0.769, 0.189)), dot(c, vec3(0.349, 0.686, 0.168)),
                    dot(c, vec3(0.272, 0.534, 0.131)));
  c = mix(c, sepia, uSepia);
  c = mix(c, c * 0.78 + 0.13, uFade);
  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
"""

    /**
     * Moves, scales, turns and fades the whole picture. uOffset is in texture coordinates with y
     * upwards, uAngle is clockwise in radians.
     */
    val motion: String = HEADER + """
uniform vec2 uOffset;
uniform float uScale;
uniform float uAngle;
uniform float uAlpha;
void main() {
  vec2 p = (vTexSamplingCoord - 0.5 - uOffset) * uResolution;
  float c = cos(uAngle);
  float s = sin(uAngle);
  p = vec2(c * p.x - s * p.y, s * p.x + c * p.y) / max(uScale, 0.001);
  vec2 source = p / uResolution + 0.5;
  float inside = step(0.0, source.x) * step(source.x, 1.0) * step(0.0, source.y) * step(source.y, 1.0);
  gl_FragColor = vec4(pick(source) * inside * uAlpha, 1.0);
}
"""

    /** The fragment shader of a change between clips; each kind has its own. */
    fun transition(kind: TransitionKind): String = TransitionShaders.fragment(kind)
}
