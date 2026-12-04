package com.montajpro.core.effects

import com.montajpro.core.model.TransitionKind

/**
 * One fragment shader per transition. Each defines `change(uv, p)`: the picture [p] of the way out,
 * where 0 is the untouched frame and 1 is the middle of the change. uSide is +1 on the outgoing
 * clip and -1 on the incoming one, so that a movement carries on in the same direction.
 *
 * These never mix the two clips, so at p = 1 both halves must look alike (usually one flat colour)
 * or be so distorted that the cut is hidden.
 *
 * The mixing changes are the other kind: `change(uv, p)` draws the incoming clip (`pick`) over the
 * last picture of the outgoing one (`previous`); p = 0 is exactly the old picture and p = 1 exactly
 * the new one.
 */
internal object TransitionShaders {

    private const val COMMON = """
uniform float uProgress;
uniform float uSide;

vec2 fromCentre(vec2 uv) { return (uv - 0.5) * uResolution; }
float halfDiagonal() { return length(uResolution) * 0.5; }
float shortPixels() { return min(uResolution.x, uResolution.y); }
float inFrame(vec2 uv) { return step(0.0, uv.x) * step(uv.x, 1.0) * step(0.0, uv.y) * step(uv.y, 1.0); }
vec3 framed(vec2 uv) { return pick(uv) * inFrame(uv); }
float late(float p) { return 1.0 - smoothstep(0.7, 1.0, p); }

// Places are covered in the order of their coordinate (0..1) on the way out, and uncovered in the
// same order on the way in.
float covered(float coordinate, float p) {
  return uSide > 0.0 ? step(coordinate, p * 1.002 - 0.001) : step(1.001 - p * 1.002, coordinate);
}

float noise(vec2 p) {
  vec2 i = floor(p);
  vec2 f = fract(p);
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
             mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float clouds(vec2 p) { return noise(p) * 0.6 + noise(p * 2.3) * 0.3 + noise(p * 5.1) * 0.1; }
"""

    private const val MAIN = """
void main() {
  vec2 uv = vTexSamplingCoord;
  float p = clamp(uProgress, 0.0, 1.0);
  if (p <= 0.0) {
    gl_FragColor = vec4(pick(uv), 1.0);
    return;
  }
  gl_FragColor = vec4(clamp(change(uv, p), 0.0, 1.0), 1.0);
}
"""

    private fun shader(change: String, helpers: String = ""): String =
        Shaders.HEADER + COMMON + helpers + "\nvec3 change(vec2 uv, float p) {\n" + change + "\n}\n" + MAIN

    private const val MIXING = """
uniform sampler2D uPrevious;
uniform float uProgress;
vec3 previous(vec2 uv) { return texture2D(uPrevious, clamp(uv, 0.0, 1.0)).rgb; }
"""

    private const val MIXING_MAIN = """
void main() {
  float p = smoothstep(0.0, 1.0, clamp(uProgress, 0.0, 1.0));
  gl_FragColor = vec4(clamp(change(vTexSamplingCoord, p), 0.0, 1.0), 1.0);
}
"""

    private fun mixing(change: String): String =
        Shaders.HEADER + MIXING + "\nvec3 change(vec2 uv, float p) {\n" + change + "\n}\n" + MIXING_MAIN

    fun fragment(kind: TransitionKind): String = when (kind) {
        TransitionKind.NONE -> Shaders.COPY

        // Both pictures at once.
        TransitionKind.MIX_DISSOLVE -> mixing("  return mix(previous(uv), pick(uv), p);")
        TransitionKind.MIX_PUSH_LEFT -> mixing(
            """
  float x = uv.x + p;
  if (x < 1.0) return previous(vec2(x, uv.y));
  return pick(vec2(x - 1.0, uv.y));
""",
        )
        TransitionKind.MIX_PUSH_UP -> mixing(
            """
  float y = uv.y - p;
  if (y > 0.0) return previous(vec2(uv.x, y));
  return pick(vec2(uv.x, y + 1.0));
""",
        )
        TransitionKind.MIX_COVER -> mixing(
            """
  float edge = 1.0 - p;
  if (uv.x > edge) return pick(vec2(uv.x - edge, uv.y));
  float shadow = 0.35 * p + 0.25 * smoothstep(edge - 0.06, edge, uv.x) * step(0.001, p);
  return previous(uv) * (1.0 - shadow);
""",
        )
        TransitionKind.MIX_WIPE -> mixing(
            """
  float edge = p * 1.2 - 0.1;
  float shown = 1.0 - smoothstep(edge - 0.1, edge + 0.1, uv.x);
  return mix(previous(uv), pick(uv), shown);
""",
        )
        TransitionKind.MIX_CIRCLE -> mixing(
            """
  float soft = min(uResolution.x, uResolution.y) * 0.02;
  float reach = p * (length(uResolution) * 0.5 + soft * 2.0) - soft;
  float shown = 1.0 - smoothstep(reach - soft, reach + soft, length((uv - 0.5) * uResolution));
  return mix(previous(uv), pick(uv), shown);
""",
        )
        TransitionKind.MIX_ZOOM -> mixing(
            """
  vec2 leaving = (uv - 0.5) / (1.0 + 0.7 * p) + 0.5;
  vec2 arriving = (uv - 0.5) / (1.4 - 0.4 * p) + 0.5;
  return mix(previous(leaving), pick(arriving), p);
""",
        )
        TransitionKind.MIX_DOORS -> mixing(
            """
  float gap = 0.5 * p;
  if (uv.x < 0.5 - gap) return previous(vec2(uv.x + gap, uv.y));
  if (uv.x > 0.5 + gap) return previous(vec2(uv.x - gap, uv.y));
  return pick((uv - 0.5) / (0.9 + 0.1 * p) + 0.5);
""",
        )
        TransitionKind.MIX_BLINDS -> mixing(
            """
  float start = floor(uv.x * 8.0) / 16.0;
  float done = clamp((p - start) / 0.5, 0.0, 1.0);
  if (fract(uv.x * 8.0) < done) return pick(uv);
  return previous(uv);
""",
        )
        TransitionKind.MIX_BLOCKS -> mixing(
            """
  vec2 cell = floor(uv * uResolution / (min(uResolution.x, uResolution.y) / 10.0));
  if (p > hash(cell) * 0.998 + 0.001) return pick(uv);
  return previous(uv);
""",
        )

        // Fades, colour and light.
        TransitionKind.FADE_BLACK -> shader("  return pick(uv) * (1.0 - p);")
        TransitionKind.FLASH -> shader("  return mix(pick(uv), vec3(1.0), p * p);")
        TransitionKind.FADE_GREY -> shader(
            """
  vec3 c = pick(uv);
  c = mix(c, vec3(luma(c)), min(p * 2.0, 1.0));
  return c * (1.0 - max(p * 2.0 - 1.0, 0.0));
""",
        )
        TransitionKind.NEGATIVE -> shader(
            """
  vec3 c = pick(uv);
  c = mix(c, 1.0 - c, smoothstep(0.0, 0.5, p));
  return c * (1.0 - smoothstep(0.6, 1.0, p));
""",
        )
        TransitionKind.FILM_BURN -> shader(
            """
  float n = clouds(uv * uResolution / shortPixels() * 3.0 + vec2(0.0, mod(uTime, 10.0)));
  float burn = clamp((n - 0.9 + p * 1.4) * 2.0, 0.0, 1.0);
  vec3 c = screenBlend(pick(uv), vec3(1.0, 0.5, 0.1) * burn);
  c += vec3(0.6, 0.5, 0.3) * burn * burn * p;
  return mix(c, vec3(1.0, 0.86, 0.62), smoothstep(0.7, 1.0, p));
""",
        )
        TransitionKind.NOISE_DISSOLVE -> shader(
            """
  vec2 cell = floor(uv * uResolution / max(1.0, shortPixels() / 240.0));
  return pick(uv) * step(p * 1.001, hash(cell));
""",
        )
        TransitionKind.LUMA_FADE -> shader(
            """
  vec3 c = pick(uv);
  return c * smoothstep(p * 1.2 - 0.2, p * 1.2, luma(c));
""",
        )
        TransitionKind.LIGHT_SWEEP -> shader(
            """
  float coordinate = uv.x * 0.75 + (1.0 - uv.y) * 0.25;
  float edge = uSide > 0.0 ? p : 1.0 - p;
  float glow = exp(-abs(coordinate - edge) * 18.0) * min(p * 5.0, 1.0);
  vec3 lit = pick(uv) + vec3(1.0, 0.9, 0.7) * glow;
  return mix(lit, vec3(1.0), covered(coordinate, p));
""",
        )

        // Wipes and shapes.
        TransitionKind.WIPE -> shader(
            """
  float hidden = uSide > 0.0 ? step(1.0 - p, uv.x) : step(uv.x, p);
  return pick(uv) * (1.0 - hidden);
""",
        )
        TransitionKind.WIPE_DOWN -> shader("  return pick(uv) * (1.0 - covered(1.0 - uv.y, p));")
        TransitionKind.WIPE_DIAGONAL -> shader("  return pick(uv) * (1.0 - covered((uv.x + 1.0 - uv.y) * 0.5, p));")
        TransitionKind.BARN_DOORS -> shader("  return pick(uv) * step(abs(uv.x - 0.5), 0.5 * (1.0 - p) - 0.0005);")
        TransitionKind.SHUTTER -> shader("  return pick(uv) * step(abs(uv.y - 0.5), 0.5 * (1.0 - p) - 0.0005);")
        TransitionKind.BLINDS -> shader("  return pick(uv) * (1.0 - covered(fract(uv.y * 9.0), p));")
        TransitionKind.BLINDS_VERTICAL -> shader("  return pick(uv) * (1.0 - covered(fract(uv.x * 6.0), p));")
        TransitionKind.CHECKERBOARD -> shader(
            """
  vec2 grid = uv * uResolution / (shortPixels() / 6.0);
  float parity = mod(floor(grid.x) + floor(grid.y), 2.0);
  return pick(uv) * (1.0 - covered((parity + fract(grid.x)) * 0.5, p));
""",
        )
        TransitionKind.BLOCKS -> shader(
            """
  vec2 cell = floor(uv * uResolution / (shortPixels() / 9.0));
  return pick(uv) * step(p * 1.001, hash(cell));
""",
        )
        TransitionKind.STRIPES -> shader(
            """
  float band = floor(uv.x * 8.0);
  float coordinate = mod(band, 2.0) < 0.5 ? 1.0 - uv.y : uv.y;
  return pick(uv) * (1.0 - covered(coordinate, p));
""",
        )
        TransitionKind.CIRCLE -> shader(
            """
  float reach = (1.0 - p) * halfDiagonal();
  return pick(uv) * (1.0 - smoothstep(reach - 2.0, reach, length(fromCentre(uv))));
""",
        )
        TransitionKind.DIAMOND -> shader(
            """
  vec2 q = abs(fromCentre(uv));
  float reach = (1.0 - p) * (uResolution.x + uResolution.y) * 0.5;
  return pick(uv) * (1.0 - step(reach, q.x + q.y));
""",
        )
        TransitionKind.SQUARE -> shader(
            """
  vec2 q = abs(uv - 0.5) * 2.0;
  return pick(uv) * (1.0 - step(1.0 - p, max(q.x, q.y)));
""",
        )
        TransitionKind.STAR -> shader(
            """
  vec2 q = fromCentre(uv);
  float tip = abs(fract(atan(q.x, q.y) * 5.0 / 6.2831853) - 0.5) * 2.0;
  float reach = (1.0 - p) * halfDiagonal() * 2.0 * mix(0.5, 1.0, tip * tip);
  return pick(uv) * (1.0 - step(reach, length(q)));
""",
        )
        TransitionKind.HEART -> shader(
            """
  float size = (1.0 - p) * halfDiagonal() / 0.7;
  vec2 q = fromCentre(uv) / max(size, 0.001);
  q.y += 0.1;
  float t = q.x * q.x + q.y * q.y - 1.0;
  return pick(uv) * step(t * t * t - q.x * q.x * q.y * q.y * q.y, 0.0);
""",
        )
        TransitionKind.CLOCK -> shader(
            """
  vec2 q = fromCentre(uv);
  return pick(uv) * (1.0 - covered(fract(atan(q.x, q.y) / 6.2831853 + 1.0), p));
""",
        )
        TransitionKind.DOTS -> shader(
            """
  float cell = shortPixels() / 8.0;
  vec2 local = mod(uv * uResolution, cell) - cell * 0.5;
  return pick(uv) * step(p * cell * 0.72, length(local));
""",
        )
        TransitionKind.HEXAGONS -> shader(
            """
  float d = hexDistance(uv * uResolution / (shortPixels() / 7.0));
  return pick(uv) * step(p * 1.002, d);
""",
            """
// 0 in the middle of a cell of a honeycomb, 1 on its edge.
float hexDistance(vec2 q) {
  vec2 s = vec2(1.0, 1.7320508);
  vec2 a = mod(q, s) - s * 0.5;
  vec2 b = mod(q - s * 0.5, s) - s * 0.5;
  vec2 g = abs(dot(a, a) < dot(b, b) ? a : b);
  return max(dot(g, s * 0.5), g.x) * 2.0;
}
""",
        )
        TransitionKind.SPIRAL -> shader(
            """
  vec2 q = fromCentre(uv);
  float turn = fract(atan(q.x, q.y) / 6.2831853 + 1.0);
  return pick(uv) * (1.0 - covered(fract(length(q) / halfDiagonal() * 3.5 + turn), p));
""",
        )
        TransitionKind.RINGS -> shader(
            "  return pick(uv) * (1.0 - covered(fract(length(fromCentre(uv)) / halfDiagonal() * 6.0), p));",
        )
        TransitionKind.ZIGZAG -> shader(
            """
  float teeth = abs(fract(uv.y * 5.0) - 0.5) * 2.0;
  return pick(uv) * (1.0 - covered((1.0 - uv.x + teeth * 0.45) / 1.45, p));
""",
        )
        TransitionKind.INK -> shader(
            """
  float n = clamp((clouds(uv * uResolution / shortPixels() * 4.0) - 0.15) / 0.7, 0.0, 0.999);
  return pick(uv) * smoothstep(p * 1.05 - 0.04, p * 1.05, n);
""",
        )
        TransitionKind.CURTAIN -> shader(
            """
  float fromSide = 0.5 - abs(uv.x - 0.5);
  float reach = 0.5 * p;
  if (fromSide > reach) return pick(uv);
  float folds = 0.58 + 0.42 * sin((reach - fromSide) * 75.0);
  return vec3(0.56, 0.04, 0.09) * folds;
""",
        )

        // Movement.
        TransitionKind.SLIDE -> shader("  return framed(vec2(uv.x + uSide * p * 1.001, uv.y));")
        TransitionKind.SLIDE_UP -> shader("  return framed(vec2(uv.x, uv.y - uSide * p * 1.001));")
        TransitionKind.SLIDE_DOWN -> shader("  return framed(vec2(uv.x, uv.y + uSide * p * 1.001));")
        TransitionKind.ZOOM -> shader(
            """
  float zoom = 1.0 + 1.6 * p * p;
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 12; i++) {
    float z = zoom * (1.0 + float(i) * 0.012 * p);
    sum += pick((uv - 0.5) / z + 0.5);
  }
  return sum / 12.0 * late(p);
""",
        )
        TransitionKind.ZOOM_OUT -> shader(
            "  return framed((uv - 0.5) / max(1.0 - p, 0.001) + 0.5) * (1.0 - p * p);",
        )
        TransitionKind.SPIN -> shader(
            """
  float angle = uSide * p * 3.14159;
  vec2 q = fromCentre(uv);
  q = vec2(cos(angle) * q.x - sin(angle) * q.y, sin(angle) * q.x + cos(angle) * q.y) / (1.0 - 0.85 * p);
  return framed(q / uResolution + 0.5) * (1.0 - smoothstep(0.6, 1.0, p));
""",
        )
        TransitionKind.SWIRL -> shader(
            """
  vec2 q = fromCentre(uv);
  float angle = uSide * p * p * 9.0 * (1.0 - 0.8 * length(q) / halfDiagonal());
  q = vec2(cos(angle) * q.x - sin(angle) * q.y, sin(angle) * q.x + cos(angle) * q.y);
  return pick(q / uResolution + 0.5) * late(p);
""",
        )
        TransitionKind.FLIP -> shader(
            """
  float angle = p * 1.5707963;
  float x = (uv.x - 0.5) / max(cos(angle), 0.0001);
  float y = (uv.y - 0.5) * (1.0 + sin(angle) * x * uSide * 0.7);
  return framed(vec2(x, y) + 0.5) * (1.0 - 0.6 * p * p) * (1.0 - smoothstep(0.9, 1.0, p));
""",
        )
        TransitionKind.FLIP_VERTICAL -> shader(
            """
  float angle = p * 1.5707963;
  float y = (uv.y - 0.5) / max(cos(angle), 0.0001);
  float x = (uv.x - 0.5) * (1.0 + sin(angle) * y * uSide * 0.7);
  return framed(vec2(x, y) + 0.5) * (1.0 - 0.6 * p * p) * (1.0 - smoothstep(0.9, 1.0, p));
""",
        )
        TransitionKind.DOOR -> shader(
            """
  float width = 1.0 - p;
  float fromHinge = uSide > 0.0 ? uv.x : 1.0 - uv.x;
  float u = fromHinge / max(width, 0.0001);
  float y = (uv.y - 0.5) * (1.0 + p * u * 0.9) + 0.5;
  vec2 q = vec2(uSide > 0.0 ? u : 1.0 - u, y);
  return framed(q) * (1.0 - 0.6 * p * u) * step(0.001, width);
""",
        )
        TransitionKind.SHAKE -> shader(
            """
  vec2 jolt = vec2(sin(uTime * 91.0), cos(uTime * 73.0)) * 0.1 * p;
  vec2 q = (uv - 0.5) / (1.0 + 0.5 * p) + 0.5 + jolt;
  return (pick(q) + pick(q + jolt * 0.3) + pick(q - jolt * 0.3)) / 3.0 * late(p);
""",
        )
        TransitionKind.WHIP_PAN -> shader(
            """
  float shift = uSide * p * p * 0.8;
  float spread = 2.0 * p * p * p;
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 48; i++) {
    float x = uv.x + shift * (1.0 - p * p) + (float(i) / 48.0 - 0.5) * spread;
    sum += pick(vec2(1.0 - abs(mod(x, 2.0) - 1.0), uv.y));
  }
  return sum / 48.0;
""",
        )
        TransitionKind.STRETCH -> shader(
            "  return pick(vec2((uv.x - 0.5) / (1.0 + 10.0 * p * p) + 0.5, uv.y)) * late(p);",
        )
        TransitionKind.TV_OFF -> shader(
            """
  float height = max(1.0 - p / 0.7, 0.004);
  float width = 1.0 - clamp((p - 0.7) / 0.3, 0.0, 1.0);
  vec2 q = (uv - 0.5) / vec2(max(width, 0.001), height) + 0.5;
  vec3 c = framed(q) + (1.0 - height) * 0.9 * inFrame(q);
  return c * step(0.001, width);
""",
        )
        TransitionKind.DROP -> shader(
            """
  vec2 q = fromCentre(uv);
  q.y += uSide * p * p * 1.25 * uResolution.y;
  float angle = p * 0.5;
  q = vec2(cos(angle) * q.x - sin(angle) * q.y, sin(angle) * q.x + cos(angle) * q.y);
  return framed(q / uResolution + 0.5) * (1.0 - smoothstep(0.85, 1.0, p));
""",
        )
        TransitionKind.SPLIT_SLIDE -> shader(
            """
  float way = uv.y > 0.5 ? 1.0 : -1.0;
  return framed(vec2(uv.x + way * uSide * p * 1.001, uv.y));
""",
        )
        TransitionKind.SLICES -> shader(
            """
  float row = floor(uv.y * 7.0);
  float start = hash(vec2(row, 3.0)) * 0.6;
  float gone = clamp(p * 1.65 - start, 0.0, 1.001);
  float way = mod(row, 2.0) < 0.5 ? 1.0 : -1.0;
  return framed(vec2(uv.x + way * uSide * gone, uv.y));
""",
        )

        // Distortion and style.
        TransitionKind.BLUR -> shader(
            "  return disk(uv, 0.12 * p) * (1.0 - 0.7 * smoothstep(0.6, 1.0, p));",
            Shaders.DISK_BLUR,
        )
        TransitionKind.GLITCH -> shader(
            """
  float tick = floor(mod(uTime, 60.0) * 20.0);
  float shift = (hash(vec2(floor(uv.y * 14.0), tick)) - 0.5) * 0.5 * p;
  vec2 moved = vec2(fract(uv.x + shift), uv.y);
  float split = 0.04 * p;
  vec3 c = vec3(pick(moved + vec2(split, 0.0)).r, pick(moved).g, pick(moved - vec2(split, 0.0)).b);
  return c * (1.0 - smoothstep(0.75, 1.0, p));
""",
        )
        TransitionKind.PIXELATE -> shader(
            """
  float cell = 1.0 + p * p * shortPixels() * 0.3;
  vec2 block = floor(fromCentre(uv) / cell);
  vec3 c = pick((block + 0.5) * cell / uResolution + 0.5);
  return c * (1.0 + (hash(block) - 0.5) * 0.9 * p) * late(p);
""",
        )
        TransitionKind.RIPPLE -> shader(
            """
  vec2 q = fromCentre(uv);
  float wave = sin(length(q) / halfDiagonal() * 34.0 - p * 22.0);
  return pick(uv + normalize(q + vec2(0.001)) * wave * shortSide() * 0.09 * p) * late(p);
""",
        )
        TransitionKind.WAVE -> shader(
            "  return framed(vec2(uv.x + sin(uv.y * 18.0 + p * 12.0) * 0.2 * p, uv.y)) * late(p);",
        )
        TransitionKind.RGB_SPLIT -> shader(
            """
  float apart = p * p * 1.05;
  return vec3(framed(uv + vec2(apart, 0.0)).r, framed(uv - vec2(0.0, apart)).g, framed(uv - vec2(apart, 0.0)).b);
""",
        )
        TransitionKind.SCANLINES -> shader(
            """
  float row = uv.y * 48.0;
  float shift = (hash(vec2(floor(row), 2.0)) - 0.5) * 0.2 * p;
  return pick(vec2(uv.x + shift, uv.y)) * step(p * 1.001, fract(row));
""",
        )
        TransitionKind.STATIC -> shader(
            """
  float tick = floor(mod(uTime, 10.0) * 30.0);
  vec2 cell = floor(uv * uResolution / max(1.0, shortPixels() / 160.0));
  float snow = hash(cell + vec2(tick * 1.7, tick * 3.1));
  float tear = step(0.75, noise(vec2(uv.y * 14.0, tick)));
  return mix(pick(vec2(uv.x + tear * 0.08 * p, uv.y)), vec3(snow), smoothstep(0.0, 0.6, p));
""",
        )
        TransitionKind.KALEIDOSCOPE -> shader(
            """
  vec2 q = fromCentre(uv);
  float slice = 6.2831853 / 8.0;
  float angle = abs(mod(atan(q.y, q.x) + p * 3.0, slice) - slice * 0.5) + 1.1 + p;
  vec2 folded = vec2(cos(angle), sin(angle)) * length(q) / uResolution + 0.5;
  vec2 mirrored = 1.0 - abs(mod(folded, 2.0) - 1.0);
  return pick(mix(uv, mirrored, smoothstep(0.0, 0.4, p))) * late(p);
""",
        )
        TransitionKind.FISHEYE -> shader(
            """
  vec2 q = fromCentre(uv) / halfDiagonal();
  float r = max(length(q), 0.0001);
  vec2 bent = q * pow(r, 3.0 * p * p) * halfDiagonal();
  float rim = smoothstep(1.0 - p, 1.25 - p, r) * p;
  return pick(bent / uResolution + 0.5) * (1.0 - rim) * late(p);
""",
        )
        TransitionKind.MELT -> shader(
            """
  float column = floor(uv.x * 36.0);
  float drip = p * p * (1.35 + hash(vec2(column, 1.0)) * 0.6);
  return framed(vec2(uv.x, uv.y + uSide * drip));
""",
        )
        TransitionKind.FILM_ROLL -> shader(
            """
  float place = fract(uv.y + uSide * p * p * 3.0);
  float gap = step(place, 0.07 * min(p * 4.0, 1.0));
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 10; i++) {
    sum += pick(vec2(uv.x, fract(place + float(i) * 0.012 * p)));
  }
  return sum / 10.0 * (1.0 - gap) * late(p);
""",
        )
        TransitionKind.CRYSTAL -> shader(
            """
  vec2 size = shortSide() * (0.02 + 0.22 * p * p);
  vec2 grid = uv / size;
  vec2 base = floor(grid);
  float best = 8.0;
  vec2 site = grid;
  for (int y = -1; y <= 1; y++) {
    for (int x = -1; x <= 1; x++) {
      vec2 cell = base + vec2(float(x), float(y));
      vec2 seed = cell + vec2(hash(cell), hash(cell + 17.0));
      float d = distance(grid, seed);
      if (d < best) {
        best = d;
        site = seed;
      }
    }
  }
  float facet = 1.0 + (hash(site) - 0.5) * 1.1 * p;
  return pick(site * size) * facet * late(p);
""",
        )
        TransitionKind.FROSTED -> shader(
            """
  vec2 grain = floor(uv * uResolution / max(1.0, shortPixels() / 360.0));
  vec2 jitter = vec2(hash(grain), hash(grain + 5.0)) - 0.5;
  vec3 c = pick(uv + jitter * shortSide() * 0.25 * p);
  return mix(c, vec3(1.0), smoothstep(0.5, 1.0, p));
""",
        )
    }
}
