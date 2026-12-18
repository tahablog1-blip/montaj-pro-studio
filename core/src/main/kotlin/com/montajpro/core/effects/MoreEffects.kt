package com.montajpro.core.effects

import com.montajpro.core.model.VisualEffect

/**
 * The effects beyond the first set. Each body works on `uv`, `c` (the untouched colour there) and
 * `t` (seconds into the animation), and leaves its answer in `vec3 result`.
 */
internal object MoreEffects {

    private const val ROUND_BOX = """
// Distance from a box with rounded corners, negative inside, in pixels.
float roundBox(vec2 p, vec2 extent, float radius) {
  vec2 d = abs(p) - extent + radius;
  return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
}
"""

    private const val TOOLS = """
float noise(vec2 p) {
  vec2 i = floor(p);
  vec2 f = fract(p);
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
             mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float clouds(vec2 p) { return noise(p) * 0.6 + noise(p * 2.3) * 0.3 + noise(p * 5.1) * 0.1; }
// Centred coordinates in which one unit is the short side of the frame, and back again.
vec2 square(vec2 uv) { return (uv - 0.5) / shortSide(); }
vec2 unsquare(vec2 q) { return q * shortSide() + 0.5; }
vec2 mirrored(vec2 uv) { return 1.0 - abs(mod(uv, 2.0) - 1.0); }
vec2 turned(vec2 p, float angle) {
  float cosine = cos(angle);
  float sine = sin(angle);
  return vec2(cosine * p.x - sine * p.y, sine * p.x + cosine * p.y);
}
// How strong an edge passes through uv, about 0..1 and above for hard edges.
float edges(vec2 uv, float width) {
  vec2 s = shortSide() / 540.0 * 2.0 * width;
  float tl = luma(pick(uv + vec2(-s.x, s.y))), tc = luma(pick(uv + vec2(0.0, s.y))), tr = luma(pick(uv + s));
  float ml = luma(pick(uv + vec2(-s.x, 0.0))), mr = luma(pick(uv + vec2(s.x, 0.0)));
  float bl = luma(pick(uv - s)), bc = luma(pick(uv - vec2(0.0, s.y))), br = luma(pick(uv + vec2(s.x, -s.y)));
  float gx = tr + 2.0 * mr + br - tl - 2.0 * ml - bl;
  float gy = tl + 2.0 * tc + tr - bl - 2.0 * bc - br;
  return length(vec2(gx, gy));
}
// The colour the user chose, or else the effect's own.
vec3 chosen(vec3 own) { return mix(own, uColor, uColored); }
vec3 wheel(float hue) { return 0.5 + 0.5 * cos(6.2831853 * (hue + vec3(0.0, 0.33, 0.67))); }
float pixels() { return min(uResolution.x, uResolution.y); }
"""

    internal fun look(body: String, helpers: String = ""): String = Shaders.shader(
        "\nvoid effectMain() {\n  vec2 uv = vTexSamplingCoord;\n  vec3 c = pick(uv);\n  float t = mod(uTime, 600.0);\n" +
            body.trim('\n') +
            "\n  gl_FragColor = vec4(clamp(result, 0.0, 1.0), 1.0);\n}\n",
        TOOLS + helpers,
    )

    fun fragment(effect: VisualEffect): String = when (effect) {
        // Focus.
        VisualEffect.RADIAL_BLUR -> look(
            """
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 32; i++) sum += pick(0.5 + (uv - 0.5) * (1.0 - 0.18 * uIntensity * float(i) / 31.0));
  vec3 result = sum / 32.0;
""",
        )
        VisualEffect.SPIN_BLUR -> look(
            """
  vec2 q = square(uv);
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 32; i++) sum += pick(unsquare(turned(q, (float(i) / 31.0 - 0.5) * 0.35 * uIntensity)));
  vec3 result = sum / 32.0;
""",
        )
        VisualEffect.TILT_SHIFT -> look(
            """
  float amount = smoothstep(0.14 * uScale, 0.14 * uScale + 0.22, abs(uv.y - 0.5));
  vec3 soft = disk(uv, 0.05 * uIntensity * amount);
  vec3 result = mix(vec3(luma(soft)), soft, 1.0 + 0.45 * uIntensity);
""",
            Shaders.DISK_BLUR,
        )
        VisualEffect.BOKEH_BLUR -> look(
            """
  vec2 reach = shortSide() * 0.05 * uScale * (0.3 + uIntensity);
  vec3 sum = vec3(0.0);
  float total = 0.0;
  for (int i = 0; i < 64; i++) {
    float f = (float(i) + 0.5) / 64.0;
    float a = float(i) * 2.399963;
    vec3 s = pick(uv + vec2(cos(a), sin(a)) * sqrt(f) * reach);
    float weight = 1.0 + 12.0 * pow(luma(s), 4.0);
    sum += s * weight;
    total += weight;
  }
  vec3 result = mix(c, sum / total, min(1.0, uIntensity * 1.4));
""",
        )
        VisualEffect.EDGE_BLUR -> look(
            """
  float amount = smoothstep(0.18 * uScale, 0.45 * uScale + 0.2, length(square(uv)));
  vec3 result = disk(uv, 0.08 * uIntensity * amount) * (1.0 - 0.25 * amount * uIntensity);
""",
            Shaders.DISK_BLUR,
        )
        VisualEffect.CLARITY -> look(
            """
  vec3 around = disk(uv, 0.035 * uScale);
  vec3 result = c + (c - around) * 1.3 * uIntensity;
""",
            Shaders.DISK_BLUR,
        )

        // Light.
        VisualEffect.SUN_RAYS -> look(
            """
  vec2 sun = uDir * 0.55;
  vec2 stride = (unsquare(sun) - uv) / 32.0;
  vec2 at = uv;
  vec3 rays = vec3(0.0);
  for (int i = 0; i < 32; i++) {
    at += stride;
    vec3 s = pick(at);
    rays += s * smoothstep(0.55, 0.95, luma(s)) * (1.0 - float(i) / 32.0);
  }
  vec2 d = square(uv) - sun;
  float beams = pow(noise(vec2(atan(d.y, d.x) * 9.0, t * 0.5)), 3.0) * smoothstep(1.5, 0.0, length(d));
  float core = smoothstep(0.45, 0.0, length(d));
  vec3 light = chosen(vec3(1.0, 0.82, 0.5)) * (rays / 11.0 + beams * 1.3 + core * core);
  vec3 result = screenBlend(c, light * uIntensity);
""",
        )
        VisualEffect.LENS_FLARE -> look(
            """
  vec2 q = square(uv);
  vec2 source = vec2(0.2 + 0.18 * sin(t * 0.5), 0.5 + 0.1 * cos(t * 0.4));
  float d = length(q - source);
  vec3 warm = chosen(vec3(1.0, 0.72, 0.42));
  vec3 flare = warm * (0.07 * uScale / (d + 0.04 * uScale)) * smoothstep(1.3, 0.0, d);
  for (int i = 1; i < 5; i++) {
    float k = float(i);
    float r = (0.035 + 0.028 * k) * uScale;
    float ghost = smoothstep(r, r * 0.65, length(q + source * (k * 0.42 - 0.45)));
    flare += mix(warm, warm.bgr, k / 4.0) * ghost * 0.22;
  }
  flare += warm * smoothstep(0.012 * uScale, 0.0, abs(q.y - source.y)) * smoothstep(0.8, 0.0, abs(q.x - source.x));
  vec3 result = screenBlend(c, flare * uIntensity);
""",
        )
        VisualEffect.STROBE -> look(
            """
  float on = step(fract(t * 3.0), 0.45);
  vec3 dimmed = c * (1.0 - 0.4 * uIntensity);
  vec3 result = mix(dimmed, mix(c, chosen(vec3(1.0)), uIntensity), on);
""",
        )
        VisualEffect.SPOTLIGHT -> look(
            """
  vec2 at = vec2(0.22 * sin(t * 1.3), 0.3 * cos(t * 0.9));
  float lit = smoothstep(0.46 * uScale, 0.2 * uScale, length(square(uv) - at));
  vec3 result = mix(c, mix(c * 0.1, c * chosen(vec3(1.0)) * 1.2, lit), uIntensity);
""",
        )
        VisualEffect.RAINBOW -> look(
            """
  float along = dot(square(uv), uDir) / uScale - t * 0.25;
  vec3 result = screenBlend(c, wheel(along * 0.9) * 0.7 * uIntensity);
""",
        )
        VisualEffect.BOKEH_LIGHTS -> look(
            """
  vec2 q = square(uv) / uScale;
  vec3 light = vec3(0.0);
  for (int i = 0; i < 18; i++) {
    float k = float(i);
    vec2 seed = vec2(hash(vec2(k, 1.0)), hash(vec2(k, 2.0)));
    vec2 at = vec2(seed.x - 0.5, fract(seed.y + t * 0.06 * (0.5 + seed.x)) * 2.0 - 1.0);
    float r = 0.04 + 0.09 * hash(vec2(k, 3.0));
    float d = length(q - at);
    float ring = smoothstep(r, r * 0.8, d) * (0.5 + 0.5 * smoothstep(r * 0.4, r * 0.9, d));
    light += chosen(0.35 + 0.65 * wheel(hash(vec2(k, 4.0)))) * ring * 0.45;
  }
  vec3 result = screenBlend(c, light * uIntensity);
""",
        )
        VisualEffect.SPARKLE -> look(
            """
  vec2 grid = square(uv) * 8.0 / uScale;
  vec2 cell = floor(grid);
  float seed = hash(cell);
  vec2 d = fract(grid) - 0.5 - (vec2(hash(cell + 1.3), hash(cell + 2.9)) - 0.5) * 0.4;
  float size = sin(fract(t * 0.8 + seed * 7.0) * 3.14159);
  float arms = max(smoothstep(0.05, 0.0, abs(d.x)) * smoothstep(0.45 * size, 0.0, abs(d.y)),
                   smoothstep(0.05, 0.0, abs(d.y)) * smoothstep(0.45 * size, 0.0, abs(d.x)));
  float core = smoothstep(0.16 * size, 0.0, length(d));
  float star = (arms * 1.5 + core) * step(0.5, seed);
  vec3 result = screenBlend(c, chosen(vec3(1.0, 0.95, 0.75)) * star * 1.4 * uIntensity);
""",
        )
        VisualEffect.AURORA -> look(
            """
  float drift = t * 0.35;
  vec3 light = vec3(0.0);
  for (int i = 0; i < 3; i++) {
    float k = float(i);
    float foot = 0.58 + k * 0.09 + 0.07 * sin(uv.x * (4.0 + k * 1.7) / uScale + drift * (1.0 + k * 0.4))
               + 0.06 * noise(vec2(uv.x * 7.0 / uScale + drift, k));
    float above = uv.y - foot;
    float curtain = smoothstep(-0.015, 0.006, above) * exp(-max(above, 0.0) * 8.0 / uScale);
    float streaks = 0.55 + 0.45 * noise(vec2(uv.x * 45.0, drift * 2.0 + k));
    light += chosen(mix(vec3(0.1, 1.0, 0.5), vec3(0.6, 0.2, 1.0), k * 0.5)) * curtain * streaks * 0.7;
  }
  vec3 result = screenBlend(c * (1.0 - 0.2 * uIntensity), light * uIntensity);
""",
        )
        VisualEffect.LIGHT_RING -> look(
            """
  vec2 q = square(uv);
  float off = abs(length(q) - 0.34 * uScale);
  float ring = 0.014 / (off + 0.014);
  float arc = 0.35 + 0.65 * pow(0.5 + 0.5 * cos(atan(q.y, q.x) - t * 3.0), 3.0);
  vec3 result = screenBlend(c, chosen(vec3(0.45, 0.7, 1.0)) * ring * ring * arc * 1.8 * uIntensity);
""",
        )
        VisualEffect.ANAMORPHIC -> look(
            """
  vec3 streak = vec3(0.0);
  for (int i = -24; i <= 24; i++) {
    vec3 s = pick(uv + vec2(float(i) / 24.0 * 0.4 * uScale, 0.0));
    streak += s * smoothstep(0.65, 0.98, luma(s)) * (1.0 - abs(float(i)) / 25.0);
  }
  vec3 result = screenBlend(c, chosen(vec3(0.3, 0.55, 1.0)) * streak * 0.3 * uIntensity);
""",
        )
        VisualEffect.STARBURST -> look(
            """
  vec3 light = vec3(0.0);
  for (int k = 0; k < 4; k++) {
    float a = float(k) * 1.570796 + 0.785398;
    vec2 way = vec2(cos(a), sin(a)) * shortSide() * 0.016 * uScale;
    for (int i = 1; i <= 12; i++) {
      vec3 s = pick(uv + way * float(i));
      light += s * smoothstep(0.7, 0.98, luma(s)) * (1.0 - float(i) / 13.0);
    }
  }
  vec3 result = screenBlend(c, light * 0.16 * uIntensity);
""",
        )
        VisualEffect.PRISM -> look(
            """
  vec2 apart = uDir * shortSide() * 0.1;
  vec3 one = pick(uv + apart);
  vec3 two = pick(uv - apart);
  float where = smoothstep(-0.05, 0.4, dot(square(uv), uDir));
  vec3 split = (c + one * vec3(1.0, 0.35, 0.35) + two * vec3(0.35, 0.35, 1.0)) / vec3(2.1, 1.7, 2.1);
  split += wheel(dot(square(uv), vec2(-uDir.y, uDir.x)) * 1.6) * 0.28;
  vec3 result = mix(c, split, where * uIntensity);
""",
        )
        VisualEffect.DISCO -> look(
            """
  vec2 q = square(uv);
  vec3 light = vec3(0.0);
  for (int i = 0; i < 5; i++) {
    float k = float(i);
    vec2 at = vec2(0.45 * sin(t * (0.9 + k * 0.23) + k * 1.7), 0.7 * cos(t * (0.7 + k * 0.19) + k * 2.6));
    light += wheel(k / 5.0) * smoothstep(0.3 * uScale, 0.06 * uScale, length(q - at));
  }
  vec3 result = screenBlend(c * (1.0 - 0.4 * uIntensity), light * 0.85 * uIntensity);
""",
        )
        VisualEffect.LASER -> look(
            """
  vec2 q = square(uv) - vec2(0.0, -0.95);
  float a = atan(q.y, q.x);
  vec3 light = vec3(0.0);
  for (int i = 0; i < 5; i++) {
    float k = float(i);
    float beam = 1.5708 + 0.5 * sin(t * (1.1 + k * 0.3) + k * 2.1);
    float off = abs(a - beam) * length(q);
    light += chosen(wheel(k * 0.21 + 0.3)) * (0.006 / (off + 0.003));
  }
  vec3 result = screenBlend(c * (1.0 - 0.3 * uIntensity), light * uIntensity);
""",
        )
        VisualEffect.NEON_FRAME -> look(
            """
  vec2 q = uv * uResolution - uResolution * 0.5;
  vec2 d = abs(q) - (uResolution * 0.5 - pixels() * 0.08);
  float off = abs(length(max(d, 0.0)) + min(max(d.x, d.y), 0.0));
  float width = pixels() * 0.012 * uScale;
  float glow = width / (off + width * 0.25);
  vec3 hue = chosen(wheel(atan(q.y, q.x) / 6.2831853 - t * 0.4));
  vec3 result = screenBlend(c, hue * glow * glow * (0.8 + 0.2 * sin(t * 5.0)) * uIntensity);
""",
        )
        VisualEffect.WINDOW_SHADOW -> look(
            """
  float along = dot(square(uv), uDir) / (0.14 * uScale);
  float sunny = smoothstep(-0.2, 0.2, sin(along * 3.14159));
  vec3 result = mix(c, mix(c * 0.32, c * vec3(1.18, 1.05, 0.82), sunny), uIntensity);
""",
        )

        // Digital.
        VisualEffect.INVERT -> look("  vec3 result = mix(c, 1.0 - c, uIntensity);")
        VisualEffect.POSTERIZE -> look(
            """
  float levels = floor(mix(9.0, 2.0, uIntensity));
  vec3 result = floor(c * levels + 0.5) / levels;
""",
        )
        VisualEffect.THRESHOLD -> look(
            """
  vec3 hard = mix(chosen(vec3(0.0)), vec3(1.0), step(0.45, luma(c)));
  vec3 result = mix(c, hard, uIntensity);
""",
        )
        VisualEffect.THERMAL -> look(
            """
  float l = luma(c);
  vec3 heat = mix(vec3(0.0, 0.0, 0.4), vec3(0.65, 0.0, 0.65), smoothstep(0.0, 0.3, l));
  heat = mix(heat, vec3(1.0, 0.3, 0.0), smoothstep(0.3, 0.55, l));
  heat = mix(heat, vec3(1.0, 0.95, 0.2), smoothstep(0.55, 0.8, l));
  heat = mix(heat, vec3(1.0), smoothstep(0.8, 1.0, l));
  vec3 result = mix(c, heat, uIntensity);
""",
        )
        VisualEffect.NIGHT_VISION -> look(
            """
  float grain = hash(floor(uv * uResolution / 2.0) + floor(t * 24.0) * 1.7);
  vec3 green = vec3(0.12, 1.0, 0.28) * pow(luma(c), 0.7) * 1.3 + (grain - 0.5) * 0.28;
  green *= 1.0 - smoothstep(0.4, 0.85, length(square(uv)));
  vec3 result = mix(c, green, uIntensity);
""",
        )
        VisualEffect.DIGITAL_RAIN -> look(
            """
  vec2 grid = vec2(uv.x, 1.0 - uv.y) / (shortSide() / 30.0 * uScale);
  vec2 cell = floor(grid);
  vec2 inside = fract(grid);
  float column = hash(vec2(cell.x, 5.0));
  float behind = mod(t * (7.0 + column * 12.0) + column * 90.0 - cell.y, 34.0);
  float glyph = step(0.5, hash(floor(inside * vec2(4.0, 5.0)) + cell * 7.0 + floor(t * 6.0)))
              * step(0.12, inside.x) * step(inside.x, 0.88) * step(0.1, inside.y);
  vec3 code = chosen(vec3(0.15, 1.0, 0.35)) * glyph * exp(-behind * 0.14);
  vec3 result = screenBlend(c * (1.0 - 0.65 * uIntensity), code * 1.6 * uIntensity);
""",
        )
        VisualEffect.SCANLINES -> look(
            """
  float row = uv.y / shortSide().y * 90.0 / uScale - t * 5.0;
  vec3 result = c * (1.0 - uIntensity * 0.6 * step(0.5, fract(row)));
  result += uIntensity * 0.18 * smoothstep(0.09, 0.0, abs(uv.y - fract(1.0 - t * 0.25)));
""",
        )
        VisualEffect.CRT -> look(
            """
  vec2 q = uv * 2.0 - 1.0;
  q *= 1.0 + vec2(q.y * q.y, q.x * q.x) * 0.14 * uIntensity;
  vec2 w = q * 0.5 + 0.5;
  float inside = step(0.0, w.x) * step(w.x, 1.0) * step(0.0, w.y) * step(w.y, 1.0);
  vec2 apart = vec2(0.005 * uIntensity, 0.0);
  vec3 tube = vec3(pick(w + apart).r, pick(w).g, pick(w - apart).b);
  tube *= 1.0 - 0.3 * uIntensity * (0.5 + 0.5 * sin(w.y / shortSide().y * 110.0 / uScale * 6.2831853));
  float column = mod(floor(uv.x * uResolution.x / max(1.0, pixels() / 270.0 * uScale)), 3.0);
  vec3 mask = column < 0.5 ? vec3(1.25, 0.82, 0.82) : column < 1.5 ? vec3(0.82, 1.25, 0.82) : vec3(0.82, 0.82, 1.25);
  tube *= mix(vec3(1.0), mask, uIntensity);
  vec3 result = tube * inside * (1.0 - 0.35 * uIntensity * dot(uv - 0.5, uv - 0.5) * 2.0);
""",
        )
        VisualEffect.LED_SCREEN -> look(
            """
  float cell = max(3.0, floor(pixels() / 55.0 * uScale + 0.5));
  vec2 position = uv * uResolution;
  vec2 centre = (floor(position / cell) + 0.5) * cell;
  float lamp = smoothstep(0.52, 0.34, length(position - centre) / cell);
  vec3 result = mix(c, pick(centre / uResolution) * lamp * 1.35, uIntensity);
""",
        )
        VisualEffect.HEX_PIXEL -> look(
            """
  float size = pixels() * (0.012 + 0.07 * uIntensity);
  vec2 q = uv * uResolution / size;
  vec2 s = vec2(1.0, 1.7320508);
  vec2 a = mod(q, s) - s * 0.5;
  vec2 b = mod(q - s * 0.5, s) - s * 0.5;
  vec2 g = dot(a, a) < dot(b, b) ? a : b;
  float rim = max(dot(abs(g), s * 0.5), abs(g.x));
  vec3 result = pick((q - g) * size / uResolution) * (1.0 - 0.35 * smoothstep(0.42, 0.5, rim));
""",
        )
        VisualEffect.RING_PIXEL -> look(
            """
  vec2 q = uv * uResolution - uResolution * 0.5;
  float band = pixels() * (0.012 + 0.06 * uIntensity);
  float ring = floor(length(q) / band);
  float parts = max(6.0, floor((ring + 0.5) * 6.2831853));
  float sector = floor((atan(q.y, q.x) + 3.14159265) / 6.2831853 * parts);
  float a = (sector + 0.5) / parts * 6.2831853 - 3.14159265;
  vec2 centre = vec2(cos(a), sin(a)) * (ring + 0.5) * band;
  vec3 result = pick(centre / uResolution + 0.5);
""",
        )
        VisualEffect.BLOCK_SHIFT -> look(
            """
  float tick = floor(t * 8.0);
  vec2 block = floor(uv / (shortSide() * 0.1 * uScale));
  float picked = step(1.0 - 0.55 * uIntensity, hash(block + tick * 1.7));
  vec2 shift = (vec2(hash(block + tick), hash(block + tick + 9.0)) - 0.5) * 0.3 * picked;
  vec3 moved = pick(uv + shift);
  vec3 result = mix(moved, floor(moved.gbr * 4.0 + 0.5) / 4.0, picked * 0.6);
""",
        )
        VisualEffect.COLOR_SPLASH -> look(
            """
  vec3 keep = chosen(vec3(1.0, 0.15, 0.1));
  vec3 own = c - vec3(luma(c));
  vec3 wanted = keep - vec3(luma(keep));
  float alike = dot(own / max(length(own), 0.001), wanted / max(length(wanted), 0.001));
  float kept = smoothstep(0.72, 0.92, alike) * smoothstep(0.04, 0.14, length(own));
  vec3 result = mix(c, mix(vec3(luma(c)), c, kept), uIntensity);
""",
        )
        VisualEffect.PSYCHEDELIC -> look(
            """
  vec3 hue = wheel(luma(c) * 2.0 + t * 0.4 + length(square(uv)) * 0.8);
  vec3 result = mix(c, hue, uIntensity);
""",
        )
        VisualEffect.X_RAY -> look(
            """
  vec3 film = vec3(0.45, 0.75, 1.0) * (1.0 - luma(c)) * 0.7 + vec3(0.7, 0.9, 1.0) * edges(uv, 1.0);
  vec3 result = mix(c, film, uIntensity);
""",
        )
        VisualEffect.SOLARIZE -> look("  vec3 result = mix(c, 2.0 * min(c, 1.0 - c), uIntensity);")
        VisualEffect.HOLOGRAM -> look(
            """
  vec2 slot = vec2(floor(t * 14.0), floor(uv.y * 40.0));
  float jitter = (hash(slot) - 0.5) * step(0.88, hash(slot + 3.0)) * 0.1;
  float l = luma(pick(uv + vec2(jitter, 0.0)));
  float rows = 0.72 + 0.28 * sin(uv.y / shortSide().y * 420.0 - t * 12.0);
  vec3 holo = chosen(vec3(0.2, 0.85, 1.0)) * (l * 1.35 + 0.08) * rows * (0.9 + 0.1 * sin(t * 40.0));
  vec3 result = mix(c, holo, uIntensity);
""",
        )
        VisualEffect.HANDHELD -> look(
            """
  float cell = max(1.0, pixels() / 100.0);
  float l = luma(pick((floor(uv * uResolution / cell) + 0.5) * cell / uResolution));
  float level = floor(clamp(l * 4.2, 0.0, 3.0));
  vec3 shade = level < 0.5 ? vec3(0.06, 0.22, 0.06) : level < 1.5 ? vec3(0.19, 0.38, 0.19)
             : level < 2.5 ? vec3(0.55, 0.67, 0.06) : vec3(0.74, 0.86, 0.2);
  vec3 result = mix(c, shade, uIntensity);
""",
        )
        VisualEffect.DITHER -> look(
            """
  float cell = max(1.0, floor(pixels() / 180.0 * uScale + 0.5));
  vec2 place = floor(uv * uResolution / cell);
  vec2 tile = mod(place, 4.0);
  float limit = bayer(tile * 0.5) * 0.25 + bayer(tile);
  float on = step(limit + 0.03, luma(pick((place + 0.5) * cell / uResolution)));
  vec3 result = mix(c, mix(vec3(0.05), chosen(vec3(0.95)), on), uIntensity);
""",
            """
float bayer(vec2 p) {
  p = floor(p);
  return fract(p.x / 2.0 + p.y * p.y * 0.75);
}
""",
        )
        VisualEffect.VIEWFINDER -> look(
            """
  vec2 position = uv * uResolution;
  float unit = pixels() * 0.01 * uScale;
  float margin = pixels() * 0.07;
  vec2 d = min(position - margin, uResolution - margin - position);
  float marks = step(abs(d.x), unit * 0.7) * step(0.0, d.y) * step(d.y, unit * 15.0)
              + step(abs(d.y), unit * 0.7) * step(0.0, d.x) * step(d.x, unit * 15.0);
  vec2 m = abs(position - uResolution * 0.5);
  marks += step(m.x, unit * 0.4) * step(m.y, unit * 5.0) + step(m.y, unit * 0.4) * step(m.x, unit * 5.0);
  // The focusing square breathes while the camera looks for focus.
  float box = unit * (15.0 + 5.0 * sin(t * 4.0));
  marks += step(abs(max(m.x, m.y) - box), unit * 0.6) * step(box * 0.55, min(m.x, m.y));
  vec2 lamp = vec2(margin + unit * 6.0, uResolution.y - margin - unit * 6.0);
  float recording = step(length(position - lamp), unit * 3.0) * step(fract(t), 0.5);
  vec3 result = c * (1.0 - 0.12 * uIntensity);
  result = mix(result, chosen(vec3(1.0)), clamp(marks, 0.0, 1.0) * uIntensity);
  result = mix(result, vec3(1.0, 0.1, 0.1), recording * uIntensity);
""",
        )
        VisualEffect.SYNTH_GRID -> look(
            """
  float horizon = 0.4;
  vec3 neon = chosen(vec3(1.0, 0.2, 0.85));
  vec3 sky = screenBlend(c, vec3(0.45, 0.05, 0.45) * smoothstep(horizon, 1.0, uv.y));
  float depth = 0.16 / (max(horizon - uv.y, 0.0) + 0.03);
  float across = fract((uv.x - 0.5) * depth * 7.0);
  float away = fract(depth * 3.0 + t * 1.6);
  float wire = max(step(0.9, across), step(0.86, away));
  vec3 ground = c * 0.3 + neon * wire;
  vec3 result = mix(c, uv.y < horizon ? ground : sky, uIntensity);
""",
        )

        // Film.
        VisualEffect.LETTERBOX -> look(
            """
  float bar = 0.2 * uIntensity;
  float hidden = max(step(uv.y, bar), step(1.0 - bar, uv.y));
  vec3 result = mix(c, uColor * uColored, hidden);
""",
        )
        VisualEffect.DUST -> look(
            """
  float tick = floor(t * 14.0);
  vec2 grid = square(uv) * 12.0 / uScale;
  vec2 f = fract(grid) - 0.5;
  vec2 seed = floor(grid) + tick * vec2(3.7, 1.3);
  vec2 centre = (vec2(hash(seed + 2.0), hash(seed + 3.0)) - 0.5) * 0.6;
  float speck = step(1.0 - 0.16 * uIntensity, hash(seed))
              * smoothstep(0.2 * hash(seed + 1.0) + 0.07, 0.03, length(f - centre) + noise(f * 9.0 + seed) * 0.08);
  float hair = step(1.0 - 0.045 * uIntensity, hash(seed + 7.0))
             * smoothstep(0.04, 0.0, abs(f.x - 0.2 * sin(f.y * 7.0 + hash(seed) * 6.0)));
  vec3 result = mix(c, c * vec3(1.07, 1.0, 0.86), uIntensity);
  result = mix(result, vec3(0.04), speck);
  result = mix(result, vec3(0.94), hair * 0.85);
""",
        )
        VisualEffect.FILM_BURN -> look(
            """
  float n = clouds(square(uv) * 2.6 / uScale + vec2(t * 0.8, t * 0.4));
  float rim = smoothstep(0.15, 0.65, length(square(uv)));
  float burn = smoothstep(0.76 - 0.3 * uIntensity, 1.08 - 0.2 * uIntensity, n * 0.75 + rim * 0.45);
  vec3 result = screenBlend(c, vec3(1.0, 0.42, 0.06) * burn) + vec3(0.55, 0.42, 0.2) * burn * burn;
""",
        )
        VisualEffect.BLEACH -> look(
            """
  float grey = luma(c);
  vec3 hard = mix(2.0 * c * grey, 1.0 - 2.0 * (1.0 - c) * (1.0 - grey), step(0.5, grey));
  vec3 result = mix(c, mix(hard, vec3(luma(hard)), 0.35), uIntensity);
""",
        )
        VisualEffect.DUOTONE -> look(
            """
  vec3 light = chosen(vec3(1.0, 0.76, 0.32));
  vec3 two = mix(vec3(0.12, 0.05, 0.38), light, smoothstep(0.05, 0.9, luma(c)));
  vec3 result = mix(c, two, uIntensity);
""",
        )
        VisualEffect.FRAME_JUMP -> look(
            """
  float tick = floor(t * 9.0);
  float jump = (hash(vec2(tick, 1.0)) - 0.5) * 0.18 * step(0.4, hash(vec2(tick, 2.0)))
             + (hash(vec2(tick, 3.0)) - 0.5) * 0.015;
  float y = fract(uv.y + jump * uIntensity);
  float seam = max(step(y, 0.016 * uIntensity), step(1.0 - 0.016 * uIntensity, y));
  float flicker = 1.0 - 0.25 * uIntensity * hash(vec2(tick, 4.0));
  vec3 result = pick(vec2(uv.x, y)) * flicker * (1.0 - seam);
""",
        )
        VisualEffect.INSTANT_PHOTO -> look(
            """
  vec2 border = shortSide() * 0.055 * uScale;
  float inside = step(border.x, uv.x) * step(uv.x, 1.0 - border.x)
               * step(border.y * 3.2, uv.y) * step(uv.y, 1.0 - border.y);
  vec3 print = mix(c, c * vec3(1.1, 1.0, 0.86) * 0.9 + 0.07, uIntensity);
  vec3 paper = mix(c, vec3(0.96, 0.94, 0.9), uIntensity);
  vec3 result = mix(paper, print, inside);
""",
        )
        VisualEffect.FILM_STRIP -> look(
            """
  float band = 0.1 * uScale;
  float side = min(uv.x, 1.0 - uv.x);
  float row = fract(uv.y / shortSide().y * 8.0 + t * 2.5);
  float hole = step(0.28, row) * step(row, 0.72) * step(band * 0.25, side) * step(side, band * 0.75);
  vec3 strip = mix(vec3(0.02), vec3(0.92), hole);
  vec3 result = mix(c, side < band ? strip : c * vec3(1.05, 1.0, 0.9), uIntensity);
""",
        )

        // Art.
        VisualEffect.SKETCH -> look(
            """
  float paper = 0.94 + 0.06 * hash(floor(uv * uResolution / 2.0));
  float stroke = 1.0 - clamp(edges(uv, uScale) * 1.7, 0.0, 1.0);
  vec3 drawing = vec3(stroke * (0.7 + 0.3 * luma(c)) * paper);
  vec3 result = mix(c, drawing, uIntensity);
""",
        )
        VisualEffect.CARTOON -> look(
            """
  vec3 paint = floor(disk(uv, 0.008) * 4.0 + 0.5) / 4.0;
  paint = mix(vec3(luma(paint)), paint, 1.6);
  float ink = smoothstep(0.35, 0.7, edges(uv, 1.4 * uScale));
  vec3 result = mix(c, paint * (1.0 - ink), uIntensity);
""",
            Shaders.DISK_BLUR,
        )
        VisualEffect.HALFTONE -> look(
            """
  float angle = atan(uDir.y, uDir.x);
  float cell = max(3.0, pixels() / 50.0 * uScale);
  vec2 position = turned(uv * uResolution, angle);
  vec2 centre = (floor(position / cell) + 0.5) * cell;
  float l = luma(pick(turned(centre, -angle) / uResolution));
  float r = sqrt(1.0 - l) * cell * 0.68;
  float blot = smoothstep(r + 0.8, r - 0.8, length(position - centre));
  vec3 result = mix(c, mix(vec3(0.97, 0.95, 0.9), chosen(vec3(0.07)), blot), uIntensity);
""",
        )
        VisualEffect.CROSSHATCH -> look(
            """
  vec2 position = uv * uResolution;
  float gap = max(4.0, pixels() / 45.0 * uScale);
  float l = luma(c);
  float ink = step(mod(position.x + position.y, gap), gap * 0.22) * step(l, 0.8);
  ink = max(ink, step(mod(position.x - position.y, gap), gap * 0.22) * step(l, 0.58));
  ink = max(ink, step(mod(position.x + position.y + gap * 0.5, gap), gap * 0.22) * step(l, 0.38));
  ink = max(ink, step(mod(position.y, gap * 0.6), gap * 0.18) * step(l, 0.2));
  vec3 result = mix(c, mix(vec3(0.95, 0.92, 0.86), vec3(0.1, 0.1, 0.16), ink), uIntensity);
""",
        )
        VisualEffect.EMBOSS -> look(
            """
  vec2 apart = uDir * shortSide() * 0.006;
  float relief = luma(pick(uv - apart)) - luma(pick(uv + apart));
  vec3 result = mix(c, vec3(0.52 + relief * 2.4), uIntensity);
""",
        )
        VisualEffect.OIL_PAINT -> look(
            """
  vec2 wobble = (vec2(noise(uv * uResolution / 7.0), noise(uv * uResolution / 7.0 + 31.0)) - 0.5)
              * shortSide() * 0.016 * uScale;
  vec2 at = uv + wobble;
  vec2 stride = shortSide() * 0.0055 * uScale;
  vec3 m0 = vec3(0.0), m1 = vec3(0.0), m2 = vec3(0.0), m3 = vec3(0.0);
  vec3 s0 = vec3(0.0), s1 = vec3(0.0), s2 = vec3(0.0), s3 = vec3(0.0);
  for (int i = 0; i <= 4; i++) {
    for (int j = 0; j <= 4; j++) {
      vec2 o = vec2(float(i), float(j)) * stride;
      vec3 v = pick(at - o);
      m0 += v; s0 += v * v;
      v = pick(at + vec2(o.x, -o.y));
      m1 += v; s1 += v * v;
      v = pick(at + vec2(-o.x, o.y));
      m2 += v; s2 += v * v;
      v = pick(at + o);
      m3 += v; s3 += v * v;
    }
  }
  m0 /= 25.0; m1 /= 25.0; m2 /= 25.0; m3 /= 25.0;
  float best = dot(abs(s0 / 25.0 - m0 * m0), vec3(1.0));
  vec3 paint = m0;
  float spread = dot(abs(s1 / 25.0 - m1 * m1), vec3(1.0));
  if (spread < best) { best = spread; paint = m1; }
  spread = dot(abs(s2 / 25.0 - m2 * m2), vec3(1.0));
  if (spread < best) { best = spread; paint = m2; }
  spread = dot(abs(s3 / 25.0 - m3 * m3), vec3(1.0));
  if (spread < best) { best = spread; paint = m3; }
  paint = mix(vec3(luma(paint)), paint, 1.25) * (0.94 + 0.12 * noise(uv * uResolution / 3.0));
  vec3 result = mix(c, paint, uIntensity);
""",
        )
        VisualEffect.TRIANGLES -> look(
            """
  float size = pixels() * (0.02 + 0.09 * uIntensity);
  vec2 grid = uv * uResolution / size;
  vec2 f = fract(grid);
  float upper = step(1.0, f.x + f.y);
  vec3 result = pick((floor(grid) + mix(vec2(0.333), vec2(0.667), upper)) * size / uResolution) * (1.0 - 0.08 * upper);
""",
        )
        VisualEffect.STAINED_GLASS -> look(
            """
  vec2 size = shortSide() * 0.08 * uScale;
  vec2 grid = uv / size;
  vec2 base = floor(grid);
  float first = 8.0;
  float second = 8.0;
  vec2 site = grid;
  for (int y = -1; y <= 1; y++) {
    for (int x = -1; x <= 1; x++) {
      vec2 cell = base + vec2(float(x), float(y));
      vec2 seed = cell + vec2(hash(cell), hash(cell + 17.0));
      float d = distance(grid, seed);
      if (d < first) {
        second = first;
        first = d;
        site = seed;
      } else if (d < second) {
        second = d;
      }
    }
  }
  vec3 pane = pick(site * size);
  pane = mix(vec3(luma(pane)), pane, 1.5) * (0.85 + 0.3 * hash(site));
  vec3 result = mix(c, pane * smoothstep(0.02, 0.1, second - first), uIntensity);
""",
        )
        VisualEffect.POP_ART -> look(
            """
  float l = luma(c);
  vec3 flat_ = l < 0.25 ? vec3(0.1, 0.05, 0.35) : l < 0.5 ? vec3(0.92, 0.1, 0.45)
             : l < 0.72 ? vec3(0.08, 0.75, 0.85) : vec3(1.0, 0.9, 0.12);
  vec3 result = mix(c, flat_, uIntensity);
""",
        )
        VisualEffect.WATERCOLOR -> look(
            """
  vec2 place = uv * uResolution / (pixels() * 0.03 * uScale);
  vec2 bleed = (vec2(noise(place), noise(place + 7.0)) - 0.5) * shortSide() * 0.045 * uScale;
  vec3 wash = (pick(uv + bleed) + pick(uv + bleed * 2.0) + pick(uv - bleed) + pick(uv + bleed.yx)) * 0.25;
  wash = mix(floor(wash * 7.0 + 0.5) / 7.0, vec3(0.97, 0.95, 0.9), 0.2);
  wash *= 1.0 - 0.35 * clamp(edges(uv + bleed, 1.0), 0.0, 1.0);
  wash *= 0.92 + 0.14 * noise(uv * uResolution / 2.5);
  vec3 result = mix(c, wash, uIntensity);
""",
        )
        VisualEffect.BLUEPRINT -> look(
            """
  vec2 g = fract(uv / (shortSide() * 0.08));
  float ruled = max(step(g.x, 0.05), step(g.y, 0.05));
  vec3 paper = vec3(0.04, 0.2, 0.52) + ruled * 0.14 + luma(c) * 0.08;
  vec3 plan = mix(paper, vec3(0.9, 0.95, 1.0), clamp(edges(uv, 1.0) * 1.8, 0.0, 1.0));
  vec3 result = mix(c, plan, uIntensity);
""",
        )
        VisualEffect.CHALKBOARD -> look(
            """
  float grain = hash(floor(uv * uResolution / 2.0));
  vec3 board = vec3(0.08, 0.2, 0.13) + (grain - 0.5) * 0.08 + (noise(uv * 6.0) - 0.5) * 0.06;
  float chalk = smoothstep(0.1, 0.55, edges(uv, 1.6)) + smoothstep(0.55, 1.0, luma(c)) * step(0.55, grain) * 0.45;
  vec3 result = mix(c, board + vec3(0.85) * chalk * (0.55 + 0.75 * grain), uIntensity);
""",
        )
        VisualEffect.SPEED_LINES -> look(
            """
  vec2 q = square(uv);
  float spoke = floor(atan(q.y, q.x) * 45.0);
  float ray = hash(vec2(spoke, floor(t * 14.0)));
  float streak = step(1.0 - 0.45 * uIntensity, ray)
               * smoothstep(0.2, 0.65, length(q) + 0.16 * hash(vec2(spoke, 3.0)));
  vec3 result = mix(c, chosen(vec3(1.0)), streak * 0.88);
""",
        )

        // Movement and warping.
        VisualEffect.MIRROR -> look(
            """
  vec2 q = square(uv);
  float beyond = dot(q, uDir) - (uIntensity - 0.6) * 0.5;
  vec3 result = pick(unsquare(beyond > 0.0 ? q - 2.0 * beyond * uDir : q));
""",
        )
        VisualEffect.KALEIDOSCOPE -> look(
            """
  vec2 q = square(uv);
  float slice = 6.2831853 / floor(3.0 + 7.0 * uIntensity);
  float a = abs(mod(atan(q.y, q.x) + t * 0.35, slice) - slice * 0.5) + 1.2;
  vec3 result = pick(mirrored(unsquare(vec2(cos(a), sin(a)) * length(q) / uScale)));
""",
        )
        VisualEffect.LENS_FIX -> look(
            """
  // A wide lens squeezes the edges towards the middle; drawing each point from nearer the
  // centre spreads them out again. One unit is half the diagonal, so the corners stay inside.
  vec2 q = (uv - 0.5) * 2.0 * uResolution / length(uResolution);
  float r2 = dot(q, q);
  float k = 0.32 * uIntensity * uScale;
  vec2 from = q * (1.0 - k * r2) / (1.0 - k * 0.15);
  vec2 back = from * length(uResolution) / uResolution * 0.5 + 0.5;
  vec3 result = pick(clamp(back, 0.0, 1.0));
""",
        )
        VisualEffect.PHONE_FRAME -> look(
            """
  vec2 p = (uv - 0.5) * uResolution;
  float s = pixels();
  vec2 body = 0.5 * uResolution - s * 0.05 * uScale;
  vec2 screen = body - s * 0.035;
  float outer = roundBox(p, body, s * 0.09);
  float inner = roundBox(p, screen, s * 0.06);
  vec2 inside = p / max(screen * 2.0, vec2(1.0)) + 0.5;
  vec3 shown = pick(clamp(inside, 0.0, 1.0));
  // The camera notch, at the top whichever way the phone is held.
  vec2 notch = p - vec2(0.0, screen.y - s * 0.012);
  float camera = roundBox(notch, vec2(s * 0.1, s * 0.022), s * 0.022);
  vec3 phone = mix(vec3(0.05), shown, step(inner, 0.0));
  phone = mix(phone, vec3(0.05), step(camera, 0.0));
  phone = mix(phone, vec3(0.32), smoothstep(1.5, 0.0, abs(outer + 1.0)));
  vec3 framed = mix(chosen(vec3(0.86, 0.87, 0.9)), phone, step(outer, 0.0));
  vec3 result = mix(c, framed, uIntensity);
""",
            ROUND_BOX,
        )
        VisualEffect.TV_FRAME -> look(
            """
  vec2 p = (uv - 0.5) * uResolution;
  float s = pixels();
  vec2 body = 0.5 * uResolution - s * vec2(0.05, 0.09) * uScale;
  body.y = max(body.y, s * 0.1);
  vec2 screen = body - s * 0.05;
  float outer = roundBox(p, body, s * 0.04);
  float inner = roundBox(p, screen, s * 0.05);
  vec2 inside = p / max(screen * 2.0, vec2(1.0)) + 0.5;
  vec3 shown = pick(clamp(inside, 0.0, 1.0));
  shown *= 0.9 + 0.1 * sin(inside.y * screen.y * 2.0);
  shown += 0.08 * smoothstep(0.35, 0.0, abs(inside.x + inside.y - 0.55));
  vec3 tv = mix(mix(vec3(0.09, 0.08, 0.07), vec3(0.16, 0.14, 0.12), uv.y), shown, step(inner, 0.0));
  // Two short legs under the set.
  vec2 leg = vec2(abs(p.x) - body.x * 0.6, p.y + body.y + s * 0.03);
  float legs = step(abs(leg.x), s * 0.015) * step(abs(leg.y), s * 0.03);
  vec3 wall = chosen(vec3(0.78, 0.72, 0.62));
  vec3 framed = mix(mix(wall, vec3(0.08), legs), tv, step(outer, 0.0));
  vec3 result = mix(c, framed, uIntensity);
""",
            ROUND_BOX,
        )
        VisualEffect.FISHEYE -> look(
            """
  vec2 q = square(uv);
  float r = length(q) / 0.85;
  vec2 bent = r < 1.0 ? q * pow(max(r, 0.0001), 1.5 * uIntensity) : q;
  vec3 result = pick(unsquare(bent)) * (1.0 - 0.4 * uIntensity * smoothstep(0.75, 1.15, r));
""",
        )
        VisualEffect.SWIRL -> look(
            """
  vec2 q = square(uv);
  float a = uIntensity * 5.5 * smoothstep(0.55 * uScale, 0.0, length(q));
  vec3 result = pick(unsquare(turned(q, a)));
""",
        )
        VisualEffect.RIPPLE -> look(
            """
  vec2 q = square(uv);
  float r = length(q);
  float wave = sin(r * 42.0 / uScale - t * 8.0);
  vec2 moved = q + q / max(r, 0.001) * wave * 0.03 * uIntensity * smoothstep(0.0, 0.1, r);
  vec3 result = pick(unsquare(moved)) * (1.0 + 0.12 * wave * uIntensity);
""",
        )
        VisualEffect.HEAT_HAZE -> look(
            """
  vec2 shimmer = vec2(noise(uv * vec2(30.0, 20.0) / uScale + vec2(0.0, -t * 3.0)),
                      noise(uv * vec2(26.0, 24.0) / uScale + vec2(5.0, -t * 3.7))) - 0.5;
  float strong = 0.4 + 0.6 * (1.0 - smoothstep(0.2, 0.9, uv.y));
  vec3 result = pick(uv + shimmer * shortSide() * 0.09 * uIntensity * strong);
""",
        )
        VisualEffect.TILE -> look("  vec3 result = pick(fract(uv * floor(2.0 + 3.0 * uIntensity)));")
        VisualEffect.PANELS -> look(
            """
  float count = uIntensity > 0.45 ? 3.0 : 2.0;
  float inside = fract(uv.y * count);
  vec3 result = pick(vec2(uv.x, (inside - 0.5) / count + 0.5));
  result = mix(result, vec3(1.0), step(inside, 0.012) * step(0.5 / count, uv.y));
""",
        )
        VisualEffect.QUAD_MIRROR -> look(
            """
  vec2 reach = abs(uv - 0.5) / (1.0 + 0.6 * uIntensity);
  // The band around the middle, where the subject usually is.
  vec3 result = pick(vec2(0.5 - reach.x, 0.28 + reach.y));
""",
        )
        VisualEffect.SPHERE -> look(
            """
  vec2 q = square(uv) / mix(0.72, 0.47, uIntensity);
  float rr = dot(q, q);
  vec3 ball = c * 0.18;
  if (rr < 1.0) {
    float z = sqrt(1.0 - rr);
    vec2 skin = vec2((atan(q.x, z) + t * 0.8) / 3.14159 + 0.5, asin(clamp(q.y, -1.0, 1.0)) / 3.14159 + 0.5);
    ball = pick(mirrored(skin)) * (0.35 + 0.8 * z);
  }
  vec3 result = mix(c, ball, smoothstep(0.0, 0.45, uIntensity));
""",
        )
        VisualEffect.TUNNEL -> look(
            """
  vec2 q = square(uv);
  float r = max(length(q), 0.02);
  vec2 wall = vec2(atan(q.y, q.x) / 3.14159265 * 2.0, 0.22 * uScale / r + t * 0.4);
  vec3 result = mix(c, pick(mirrored(wall)) * smoothstep(0.02, 0.1 + 0.3 * uIntensity, r), smoothstep(0.0, 0.5, uIntensity));
""",
        )
        VisualEffect.GLASS_TILES -> look(
            """
  float size = pixels() * 0.1 * uScale;
  vec2 position = uv * uResolution;
  vec2 f = fract(position / size) - 0.5;
  vec3 glass = pick((position + f * f * f * size * 5.0 * uIntensity) / uResolution);
  float bevel = smoothstep(0.5, 0.4, max(abs(f.x), abs(f.y)));
  vec3 result = glass * mix(1.0, 0.65 + 0.35 * bevel, uIntensity) + (f.y - f.x) * 0.18 * uIntensity;
""",
        )
        VisualEffect.SHATTER -> look(
            """
  vec2 grid = square(uv) * 4.5 / uScale;
  vec2 base = floor(grid);
  float first = 8.0;
  float second = 8.0;
  vec2 shard = base;
  for (int y = -1; y <= 1; y++) {
    for (int x = -1; x <= 1; x++) {
      vec2 cell = base + vec2(float(x), float(y));
      float d = distance(grid, cell + vec2(hash(cell), hash(cell + 17.0)));
      if (d < first) {
        second = first;
        first = d;
        shard = cell;
      } else if (d < second) {
        second = d;
      }
    }
  }
  vec2 slip = (vec2(hash(shard + 5.0), hash(shard + 9.0)) - 0.5) * 0.12 * uIntensity;
  vec3 result = pick(uv + slip) * (1.0 + (hash(shard + 3.0) - 0.5) * 0.5 * uIntensity);
  result = mix(result, vec3(0.95), smoothstep(0.045, 0.0, second - first) * uIntensity);
""",
        )
        VisualEffect.TILT_3D -> look(
            """
  float a = sin(t * 2.0) * 0.75 * uIntensity;
  vec2 q = uv - 0.5;
  float x = q.x / cos(a);
  float depth = 1.0 + x * sin(a) * 0.9;
  vec2 w = vec2(x, q.y) * depth / (1.0 + 0.05 * uIntensity) + 0.5;
  float inside = step(0.0, w.x) * step(w.x, 1.0) * step(0.0, w.y) * step(w.y, 1.0);
  vec3 result = pick(w) * inside;
""",
        )
        VisualEffect.DOUBLE_VISION -> look(
            """
  vec2 apart = uDir * shortSide() * (0.065 + 0.025 * sin(t * 3.0)) * uIntensity;
  vec3 result = c * 0.4 + pick(uv + apart) * 0.3 + pick(uv - apart) * 0.3;
""",
        )
        VisualEffect.ECHO_ZOOM -> look(
            """
  float beat = fract(t * 0.9);
  vec3 result = c;
  for (int i = 1; i <= 4; i++) {
    float k = float(i) - 1.0 + beat;
    vec3 echo = pick((uv - 0.5) / (1.0 + k * 0.17) + 0.5);
    result = mix(result, echo, uIntensity * 0.55 * (1.0 - k / 4.2));
  }
""",
        )
        VisualEffect.ROLL -> look(
            """
  float y = fract(uv.y + t * 0.9 * uIntensity);
  vec3 result = pick(vec2(uv.x, y)) * step(0.018, y);
""",
        )
        VisualEffect.SQUASH -> look(
            """
  float beat = sin(t * 7.0) * 0.22 * uIntensity;
  vec2 foot = vec2(0.5, 0.0);
  vec3 result = pick((uv - foot) / vec2(1.0 + beat, 1.0 - beat) + foot);
""",
        )

        // Weather and things in the air.
        VisualEffect.RAIN -> look(
            """
  vec2 q = square(uv) / uScale;
  vec2 r = vec2(dot(q, vec2(-uDir.y, uDir.x)), dot(q, uDir));
  float streaks = 0.0;
  for (int i = 0; i < 3; i++) {
    float k = float(i);
    vec2 grid = vec2(r.x * (24.0 + k * 13.0), (r.y - t * (2.4 + k * 0.7)) * (2.6 + k));
    vec2 cell = floor(grid);
    vec2 f = fract(grid);
    float off = abs(f.x - 0.5 - (hash(cell + 2.0) - 0.5) * 0.5);
    streaks += step(0.66, hash(cell + k * 31.0)) * smoothstep(0.13, 0.0, off)
             * smoothstep(0.0, 0.5, f.y) * smoothstep(1.0, 0.75, f.y) * (1.0 - k * 0.2);
  }
  vec3 wet = c * (1.0 - 0.22 * uIntensity) + vec3(0.0, 0.01, 0.05) * uIntensity;
  vec3 result = screenBlend(wet, vec3(0.75, 0.82, 0.96) * streaks * uIntensity);
""",
        )
        VisualEffect.SNOW -> look(
            """
  float flakes = 0.0;
  for (int i = 0; i < 4; i++) {
    float k = float(i);
    vec2 grid = square(uv) * (6.0 + k * 4.5) / uScale;
    grid.y += t * (1.1 + k * 0.45);
    grid.x += sin(grid.y * 0.8 + k * 2.0) * 0.35 + k * 7.3;
    vec2 cell = floor(grid);
    vec2 jitter = (vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5) * 0.5;
    float size = 0.07 + 0.09 * hash(cell + 11.3);
    flakes += step(0.45, hash(cell + k * 13.0)) * smoothstep(size, size * 0.3, length(fract(grid) - 0.5 - jitter))
            * (1.0 - k * 0.18);
  }
  vec3 result = screenBlend(c, vec3(0.97, 0.98, 1.0) * flakes * uIntensity * 1.25);
""",
        )
        VisualEffect.FOG -> look(
            """
  float n = clouds(square(uv) * 2.4 / uScale + vec2(t * 0.22, t * 0.06));
  float low = 1.0 - smoothstep(0.1, 1.0, uv.y);
  float thick = clamp((n - 0.2) * 1.7, 0.0, 1.0) * (0.45 + 0.55 * low);
  vec3 result = mix(c, chosen(vec3(0.84, 0.87, 0.9)), thick * uIntensity);
""",
        )
        VisualEffect.LIGHTNING -> look(
            """
  float tick = floor(t * 3.0);
  float strike = step(0.25, hash(vec2(tick, 9.0)));
  float flash = strike * exp(-fract(t * 3.0) * 3.0);
  float path = 0.5 + (hash(vec2(tick, 1.0)) - 0.5) * 0.6 + (noise(vec2(uv.y * 9.0, tick)) - 0.5) * 0.24
             + (noise(vec2(uv.y * 31.0, tick + 3.0)) - 0.5) * 0.07;
  float bolt = 0.006 / (abs(uv.x - path) + 0.002) * smoothstep(0.12, 0.4, uv.y);
  vec3 light = chosen(vec3(0.68, 0.78, 1.0)) * (flash * 0.65 + bolt * strike * max(flash, 0.35));
  vec3 result = screenBlend(c * (1.0 - 0.38 * uIntensity), light * uIntensity);
""",
        )
        VisualEffect.FIRE -> look(
            """
  vec2 q = uv / shortSide();
  float n = clouds(q * vec2(6.0, 3.0) / uScale - vec2(0.0, t * 2.6));
  float flame = clamp((n * 2.0 - q.y / (0.62 * uScale)) * 1.5, 0.0, 1.0);
  vec3 fire = mix(vec3(0.8, 0.07, 0.0), vec3(1.0, 0.52, 0.02), smoothstep(0.1, 0.65, flame));
  fire = mix(fire, vec3(1.0, 0.9, 0.45), smoothstep(0.75, 1.0, flame));
  vec3 result = mix(c, fire, smoothstep(0.0, 0.45, flame) * uIntensity);
  result = screenBlend(result, vec3(0.45, 0.14, 0.0) * (1.0 - smoothstep(0.0, 0.75, q.y)) * uIntensity);
""",
        )
        VisualEffect.BUBBLES -> look(
            """
  vec2 q = square(uv);
  vec2 bend = vec2(0.0);
  float shine = 0.0;
  for (int i = 0; i < 22; i++) {
    float k = float(i);
    vec2 seed = vec2(hash(vec2(k, 1.0)), hash(vec2(k, 2.0)));
    vec2 at = vec2(seed.x - 0.5 + 0.04 * sin(t * 2.0 + k),
                   fract(seed.y + t * (0.12 + 0.1 * hash(vec2(k, 3.0)))) * 2.2 - 1.1);
    float r = (0.025 + 0.06 * hash(vec2(k, 4.0))) * uScale;
    vec2 d = q - at;
    float far_ = length(d);
    float inside = step(far_, r);
    bend += d * inside;
    shine += smoothstep(0.012, 0.0, abs(far_ - r)) * 0.8 + smoothstep(r * 0.35, 0.0, length(d - vec2(-r, r) * 0.4));
  }
  vec3 lens = pick(unsquare(q - bend * 0.55 * uIntensity));
  vec3 result = screenBlend(lens, vec3(0.85, 0.94, 1.0) * shine * uIntensity);
""",
        )
        VisualEffect.CONFETTI -> look(
            """
  vec3 result = c;
  for (int i = 0; i < 3; i++) {
    float k = float(i);
    vec2 grid = square(uv) * (7.0 + k * 3.5) / uScale;
    grid.y += t * (2.4 - k * 0.5);
    grid.x += k * 5.7;
    vec2 cell = floor(grid);
    float seed = hash(cell + k * 19.0);
    vec2 jitter = (vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5) * 0.4;
    vec2 local = turned(fract(grid) - 0.5 - jitter, t * 6.0 * (seed - 0.75) + seed * 20.0);
    local.x /= max(0.3, abs(sin(t * 5.0 + seed * 30.0)));
    float paper = step(abs(local.x), 0.2) * step(abs(local.y), 0.11) * step(0.5, seed);
    result = mix(result, 0.15 + 0.85 * wheel(hash(cell + 23.0)), paper * uIntensity);
  }
""",
        )
        VisualEffect.HEARTS -> look(
            """
  vec2 grid = square(uv) * 4.5 / uScale;
  grid.y -= t * 1.2;
  grid.x += sin(grid.y * 0.9) * 0.3;
  vec2 cell = floor(grid);
  float seed = hash(cell);
  vec2 jitter = (vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5) * 0.3;
  vec2 p = (fract(grid) - 0.5 - jitter) * (3.6 + 3.0 * hash(cell + 5.0));
  p.y += 0.15;
  float k = p.x * p.x + p.y * p.y - 1.0;
  float heart = step(k * k * k - p.x * p.x * p.y * p.y * p.y, 0.0) * step(0.45, seed);
  vec3 red = chosen(vec3(1.0, 0.18, 0.38)) * (0.85 + 0.3 * smoothstep(-0.8, 0.8, p.y));
  vec3 result = mix(c, red, heart * uIntensity);
""",
        )
        VisualEffect.FIREFLIES -> look(
            """
  vec2 q = square(uv);
  float glow = 0.0;
  for (int i = 0; i < 26; i++) {
    float k = float(i);
    vec2 at = vec2(0.45 * sin(t * (0.3 + 0.4 * hash(vec2(k, 1.0))) + hash(vec2(k, 2.0)) * 6.2831853),
                   0.8 * sin(t * (0.2 + 0.3 * hash(vec2(k, 4.0))) + hash(vec2(k, 5.0)) * 6.2831853));
    float pulse = 0.55 + 0.45 * sin(t * 3.0 + hash(vec2(k, 6.0)) * 20.0);
    glow += pow(0.014 / (length(q - at) / uScale + 0.006), 1.7) * pulse;
  }
  vec3 result = screenBlend(c * (1.0 - 0.3 * uIntensity), chosen(vec3(0.85, 1.0, 0.32)) * glow * uIntensity);
""",
        )
        VisualEffect.LEAVES -> look(
            """
  vec3 result = c;
  for (int i = 0; i < 2; i++) {
    float k = float(i);
    vec2 grid = square(uv) * (4.0 + k * 2.5) / uScale;
    grid.y += t * (1.0 - k * 0.25);
    grid.x += sin(grid.y * 1.3 + k) * 0.35 + k * 3.3;
    vec2 cell = floor(grid);
    float seed = hash(cell + k * 29.0);
    vec2 jitter = (vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5) * 0.3;
    vec2 p = turned(fract(grid) - 0.5 - jitter, seed * 20.0 + sin(t * 2.0 + seed * 9.0));
    float wide = 0.17 * (1.0 - p.x * p.x / 0.11);
    float leaf = step(abs(p.y), wide) * step(0.45, seed);
    vec3 autumn = mix(vec3(0.78, 0.2, 0.04), vec3(0.97, 0.68, 0.08), hash(cell + 13.0));
    vec3 body = chosen(autumn) * (1.0 - 0.4 * smoothstep(0.02, 0.0, abs(p.y)));
    result = mix(result, body, leaf * uIntensity);
  }
""",
        )
        VisualEffect.SMOKE -> look(
            """
  vec2 p = square(uv) * 3.0 / uScale;
  vec2 warp = vec2(clouds(p + vec2(0.0, -t * 0.45)), clouds(p + vec2(5.2, 1.3 - t * 0.35)));
  float n = clouds(p + warp * 2.2 + vec2(0.0, -t * 0.7));
  float puff = smoothstep(0.38, 0.72, n) * (1.0 - smoothstep(0.35, 0.95, uv.y));
  vec3 result = mix(c, chosen(vec3(0.76, 0.76, 0.79)), puff * uIntensity);
""",
        )
        VisualEffect.UNDERWATER -> look(
            """
  vec2 sway = vec2(sin(uv.y * 17.0 / uScale + t * 2.0), cos(uv.x * 13.0 / uScale + t * 1.7)) * 0.012 * uIntensity;
  vec2 p = square(uv) * 7.0 / uScale;
  float one = noise(p + vec2(t * 0.7, 0.0));
  float two = noise(p * 1.3 - vec2(0.0, t * 0.6) + 3.0);
  float caustic = pow(1.0 - abs(one - two), 12.0);
  vec3 water = pick(uv + sway) * vec3(0.4, 0.8, 1.0) + vec3(0.0, 0.05, 0.14)
             + vec3(0.6, 0.9, 1.0) * caustic * 0.5 * smoothstep(0.15, 1.0, uv.y);
  vec3 result = mix(c, water, uIntensity);
""",
        )
        VisualEffect.RAIN_ON_LENS -> look(
            """
  vec2 grid = square(uv) * 5.5 / uScale;
  grid.y += t * 0.35 * (0.4 + hash(vec2(floor(grid.x), 1.0)));
  vec2 cell = floor(grid);
  vec2 centre = (vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5) * 0.35;
  vec2 d = (fract(grid) - 0.5 - centre) * vec2(1.0, 0.85);
  float r = 0.14 + 0.2 * hash(cell + 11.0);
  float drop = step(0.45, hash(cell)) * step(length(d), r);
  vec3 misted = mix(c, disk(uv, 0.012), uIntensity);
  vec3 through = pick(uv - d * shortSide() * 0.45 * uIntensity);
  through *= 1.0 - 0.35 * uIntensity * smoothstep(r * 0.55, r, length(d));
  through += uIntensity * 0.6 * smoothstep(r * 0.28, 0.0, length(d - vec2(-r, r) * 0.42));
  vec3 result = mix(misted, through, drop);
""",
            Shaders.DISK_BLUR,
        )
        VisualEffect.FROST -> look(
            """
  vec2 q = square(uv);
  float n = clouds(q * 13.0 / uScale);
  float rim = smoothstep(0.2, 0.62, length(q * vec2(1.1, 0.75)) + (n - 0.5) * 0.45);
  float needles = pow(noise(q * 55.0 / uScale + n * 5.0), 3.0);
  vec2 bend = (vec2(n, noise(q * 21.0 / uScale)) - 0.5) * shortSide() * 0.07;
  vec3 ice = vec3(0.8, 0.9, 1.0) * (0.72 + 0.55 * needles);
  vec3 result = mix(pick(uv + bend * rim * uIntensity), ice, rim * uIntensity * 0.85);
""",
        )
        VisualEffect.GALAXY -> look(
            """
  vec2 q = square(uv);
  float one = clouds(q * 2.6 + vec2(t * 0.08, 0.0));
  float two = clouds(q * 4.0 - vec2(0.0, t * 0.1) + 4.0);
  vec3 nebula = vec3(0.45, 0.1, 0.75) * smoothstep(0.35, 0.8, one) + vec3(0.04, 0.4, 0.75) * smoothstep(0.45, 0.85, two);
  vec2 g = q * 28.0;
  float star = step(0.94, hash(floor(g))) * smoothstep(0.4, 0.0, length(fract(g) - 0.5))
             * (0.65 + 0.35 * sin(t * 3.0 + hash(floor(g) + 1.0) * 30.0));
  vec3 result = screenBlend(c * (1.0 - 0.4 * uIntensity), (nebula + vec3(star * 1.4)) * uIntensity);
""",
        )
        VisualEffect.SANDSTORM -> look(
            """
  vec2 p = square(uv) / uScale;
  float gust = clouds(vec2(p.x * 3.0 - t * 3.5, p.y * 13.0));
  float grit = step(0.78, noise(vec2(p.x * 50.0 - t * 32.0, p.y * 130.0)));
  vec3 sand = vec3(0.83, 0.62, 0.35);
  vec3 result = mix(c, sand, clamp(0.2 + (gust - 0.3) * 1.5, 0.0, 0.85) * uIntensity);
  result = mix(result, sand * 1.25, grit * uIntensity * 0.75);
""",
        )
        VisualEffect.FIREWORKS -> look(
            """
  vec2 q = square(uv);
  vec3 light = vec3(0.0);
  for (int b = 0; b < 3; b++) {
    float k = float(b);
    float time = t * 0.8 + k * 0.37 + 0.2;
    float burst = floor(time);
    float age = fract(time);
    vec2 at = vec2((hash(vec2(burst, k)) - 0.5) * 0.7, hash(vec2(burst, k + 3.0)) * 0.9 - 0.15);
    at.y -= age * age * 0.14;
    vec3 hue = chosen(0.3 + 0.7 * wheel(hash(vec2(burst, k + 7.0))));
    float reach = 0.34 * (1.0 - exp(-age * 5.0)) + 0.02;
    for (int i = 0; i < 24; i++) {
      float a = float(i) * 0.2617994;
      vec2 way = vec2(cos(a), sin(a));
      float far_ = reach * (0.75 + 0.25 * hash(vec2(float(i), burst)));
      float d = length(q - at - way * clamp(dot(q - at, way), far_ * 0.6, far_));
      light += hue * smoothstep(0.014, 0.0, d) * (1.0 - age * age);
      light += hue * (0.0007 / (d + 0.006)) * (1.0 - age);
    }
  }
  vec3 result = screenBlend(c * (1.0 - 0.45 * uIntensity), light * uIntensity);
""",
        )

        else -> ExtraEffects.fragment(effect)
    }
}
