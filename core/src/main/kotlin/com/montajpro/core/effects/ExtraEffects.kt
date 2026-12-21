package com.montajpro.core.effects

import com.montajpro.core.model.VisualEffect

/** The colour looks and the effects added with them; they share the helpers of [MoreEffects]. */
internal object ExtraEffects {

    fun fragment(effect: VisualEffect): String = when (effect) {
        VisualEffect.TEAL_ORANGE -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 graded = mix(vec3(0.0, 0.32, 0.38), vec3(1.0, 0.62, 0.3), smoothstep(0.1, 0.9, l));
  graded = mix(c, graded * (0.55 + l), 0.55);
  vec3 result = mix(c, graded, uIntensity);
""",
        )
        VisualEffect.SEPIA_TONE -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 sepia = vec3(l * 1.07 + 0.06, l * 0.86 + 0.03, l * 0.62);
  vec3 result = mix(c, sepia, uIntensity);
""",
        )
        VisualEffect.CROSS_PROCESS -> MoreEffects.look(
            """
  vec3 x = vec3(smoothstep(0.05, 0.95, c.r), c.g * 1.12 - 0.04, c.b * 0.7 + 0.15);
  vec3 result = mix(c, x, uIntensity);
""",
        )
        VisualEffect.FADED_FILM -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 faded = mix(vec3(l), c, 0.6) * 0.82 + vec3(0.13, 0.12, 0.14);
  vec3 result = mix(c, faded, uIntensity);
""",
        )
        VisualEffect.KODAK_WARM -> MoreEffects.look(
            """
  vec3 warm = c * vec3(1.1, 1.0, 0.82) + vec3(0.03, 0.01, -0.02);
  warm = mix(vec3(luma(warm)), warm, 1.15);
  vec3 result = mix(c, warm, uIntensity);
""",
        )
        VisualEffect.FUJI_GREEN -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 green = vec3(c.r * 0.92, c.g * 1.06 + 0.02, c.b * 0.96 + 0.03);
  green = mix(green, green * vec3(0.9, 1.05, 1.0), smoothstep(0.5, 0.0, l));
  vec3 result = mix(c, green, uIntensity);
""",
        )
        VisualEffect.CYBERPUNK -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 cyber = mix(vec3(0.1, 0.05, 0.35), vec3(1.0, 0.25, 0.75), l);
  cyber = mix(cyber, vec3(0.2, 1.0, 1.0), smoothstep(0.75, 1.0, l));
  vec3 result = mix(c, mix(c, cyber, 0.75), uIntensity);
""",
        )
        VisualEffect.MATRIX_GREEN -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 green = vec3(l * 0.35, pow(l, 0.8) * 1.05, l * 0.3);
  vec3 result = mix(c, green, uIntensity);
""",
        )
        VisualEffect.GOLDEN_HOUR -> MoreEffects.look(
            """
  vec2 q = uv - vec2(0.85, 0.15);
  float sun = exp(-dot(q, q) * 4.0);
  vec3 gold = c * vec3(1.12, 0.98, 0.78) + vec3(0.18, 0.1, 0.0) * sun;
  vec3 result = mix(c, gold, uIntensity);
""",
        )
        VisualEffect.MOONLIGHT -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 moon = mix(vec3(l), c, 0.3) * vec3(0.7, 0.82, 1.1) * 0.8;
  vec3 result = mix(c, moon, uIntensity);
""",
        )
        VisualEffect.NOIR -> MoreEffects.look(
            """
  float l = smoothstep(0.15, 0.85, luma(c));
  vec3 result = mix(c, vec3(l * l * (3.0 - 2.0 * l)), uIntensity);
""",
        )
        VisualEffect.INFRARED -> MoreEffects.look(
            """
  vec3 ir = vec3(c.g * 1.1 + 0.1, c.r * 0.6 + c.b * 0.3, c.b * 0.9 + c.g * 0.25);
  vec3 result = mix(c, ir, uIntensity);
""",
        )
        VisualEffect.SPLIT_TONE -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 shadows = chosen(vec3(0.15, 0.3, 0.6));
  vec3 lights = vec3(1.0, 0.85, 0.6);
  vec3 toned = mix(c * mix(vec3(1.0), shadows * 1.6, 1.0 - l), c * lights * 1.15, smoothstep(0.4, 1.0, l));
  vec3 result = mix(c, toned, uIntensity);
""",
        )
        VisualEffect.HUE_CYCLE -> MoreEffects.look(
            """
  float angle = t * 1.4;
  float s = sin(angle);
  float k = cos(angle);
  mat3 turn = mat3(0.299 + 0.701 * k + 0.168 * s, 0.299 - 0.299 * k - 0.328 * s, 0.299 - 0.3 * k + 1.25 * s,
                   0.587 - 0.587 * k + 0.33 * s, 0.587 + 0.413 * k + 0.035 * s, 0.587 - 0.588 * k - 1.05 * s,
                   0.114 - 0.114 * k - 0.497 * s, 0.114 - 0.114 * k + 0.292 * s, 0.114 + 0.886 * k - 0.203 * s);
  vec3 result = mix(c, turn * c, uIntensity);
""",
        )
        VisualEffect.PASTEL -> MoreEffects.look(
            """
  vec3 soft = mix(c, vec3(1.0), 0.3);
  soft = mix(vec3(luma(soft)), soft, 0.8) + vec3(0.03, 0.0, 0.05);
  vec3 result = mix(c, soft, uIntensity);
""",
        )
        VisualEffect.HIGH_KEY -> MoreEffects.look(
            """
  vec3 bright = 1.0 - pow(1.0 - c, vec3(2.2));
  vec3 result = mix(c, mix(bright, vec3(1.0), 0.08), uIntensity);
""",
        )
        VisualEffect.LOW_KEY -> MoreEffects.look(
            """
  vec3 dark = pow(c, vec3(1.9)) * 0.9;
  vec3 result = mix(c, dark, uIntensity);
""",
        )
        VisualEffect.VIBRANCE -> MoreEffects.look(
            """
  float l = luma(c);
  float most = max(c.r, max(c.g, c.b));
  float least = min(c.r, min(c.g, c.b));
  float dull = 1.0 - (most - least);
  vec3 vivid = mix(vec3(l), c, 1.0 + dull * 1.4);
  vec3 result = mix(c, vivid, uIntensity);
""",
        )
        VisualEffect.GRADIENT_MAP -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 low = vec3(0.12, 0.02, 0.3);
  vec3 high = chosen(vec3(1.0, 0.75, 0.25));
  vec3 mapped = mix(low, high, l);
  vec3 result = mix(c, mapped, uIntensity);
""",
        )
        VisualEffect.SUNSET_GRADIENT -> MoreEffects.look(
            """
  vec3 sky = mix(vec3(1.0, 0.55, 0.2), vec3(0.45, 0.15, 0.55), uv.y);
  vec3 lit = mix(c * sky * 1.6, screenBlend(c, sky * 0.5), 0.5);
  vec3 result = mix(c, lit, uIntensity);
""",
        )
        VisualEffect.COLOR_WASH -> MoreEffects.look(
            """
  vec3 tint = chosen(vec3(0.2, 0.55, 1.0));
  vec3 washed = luma(c) * tint * 1.6 + c * 0.25;
  vec3 result = mix(c, washed, uIntensity);
""",
        )
        VisualEffect.TECHNICOLOR -> MoreEffects.look(
            """
  vec3 tc = vec3(c.r - (c.g + c.b) * 0.25, c.g - (c.r + c.b) * 0.25, c.b - (c.r + c.g) * 0.25) * 1.5 + luma(c) * 0.4;
  vec3 result = mix(c, tc, uIntensity);
""",
        )
        VisualEffect.CHROME -> MoreEffects.look(
            """
  vec3 punchy = smoothstep(0.08, 0.92, c);
  punchy = mix(vec3(luma(punchy)), punchy, 1.3);
  vec3 result = mix(c, punchy, uIntensity);
""",
        )
        VisualEffect.AUTUMN -> MoreEffects.look(
            """
  float greenish = clamp((c.g - max(c.r, c.b)) * 3.0, 0.0, 1.0);
  vec3 fall = mix(c, vec3(c.g * 1.1, c.g * 0.6, c.b * 0.4), greenish);
  fall *= vec3(1.08, 0.97, 0.85);
  vec3 result = mix(c, fall, uIntensity);
""",
        )
        VisualEffect.WINTER -> MoreEffects.look(
            """
  vec3 cold = mix(vec3(luma(c)), c, 0.45) * vec3(0.9, 1.0, 1.15) + vec3(0.04, 0.06, 0.1);
  vec3 result = mix(c, cold, uIntensity);
""",
        )
        VisualEffect.SPRING -> MoreEffects.look(
            """
  vec3 fresh = c * vec3(1.0, 1.1, 0.95) + vec3(0.02, 0.05, 0.0);
  fresh = mix(vec3(luma(fresh)), fresh, 1.25);
  vec3 result = mix(c, fresh, uIntensity);
""",
        )
        VisualEffect.NEON_NIGHTS -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 night = c * vec3(0.8, 0.6, 1.2);
  night += vec3(0.9, 0.1, 0.8) * smoothstep(0.6, 1.0, l) * 0.5;
  night = mix(night, night * vec3(0.3, 0.4, 0.9), smoothstep(0.4, 0.0, l));
  vec3 result = mix(c, night, uIntensity);
""",
        )
        VisualEffect.LOMO -> MoreEffects.look(
            """
  vec2 d = uv - 0.5;
  float edge = dot(d, d) * 2.6;
  vec3 lomo = mix(vec3(luma(c)), c, 1.5);
  lomo = vec3(smoothstep(0.0, 1.0, lomo.r), lomo.g, lomo.b * 0.85 + 0.08);
  lomo *= 1.0 - edge * 0.9;
  vec3 result = mix(c, lomo, uIntensity);
""",
        )
        VisualEffect.AQUA -> MoreEffects.look(
            """
  vec3 aqua = vec3(c.r * 0.7, c.g * 1.05 + 0.04, c.b * 1.1 + 0.08);
  vec3 result = mix(c, aqua, uIntensity);
""",
        )
        VisualEffect.RED_ALERT -> MoreEffects.look(
            """
  float pulse = 0.5 + 0.5 * sin(t * 6.0);
  vec3 red = vec3(luma(c) * 1.4, luma(c) * 0.2, luma(c) * 0.15);
  vec3 alert = mix(c, red, 0.55 + 0.45 * pulse);
  vec3 result = mix(c, alert, uIntensity);
""",
        )
        VisualEffect.LIGHT_SWEEP -> MoreEffects.look(
            """
  float along = dot(square(uv), uDir);
  float place = mod(t * 0.7, 2.4) - 1.2;
  float off = (along - place) / (0.08 * uScale);
  float band = exp(-off * off);
  vec3 result = screenBlend(c, chosen(vec3(1.0, 0.97, 0.9)) * band * uIntensity);
""",
        )
        VisualEffect.PULSE_GLOW -> MoreEffects.look(
            """
  float pulse = pow(0.5 + 0.5 * sin(t * 5.0), 3.0);
  vec3 glow = screenBlend(c, chosen(c) * pulse * 0.8);
  vec3 result = mix(c, glow, uIntensity);
""",
        )
        VisualEffect.FLASH -> MoreEffects.look(
            """
  float beat = fract(t * 0.8);
  float flash = exp(-beat * 9.0);
  vec3 result = mix(c, chosen(vec3(1.0)), flash * uIntensity);
""",
        )
        VisualEffect.HALO -> MoreEffects.look(
            """
  vec3 sum = vec3(0.0);
  vec2 unit = shortSide() * 0.03 * uScale;
  for (int i = 0; i < 16; i++) {
    float a = float(i) * 0.3926991;
    vec3 near_ = pick(uv + vec2(cos(a), sin(a)) * unit);
    sum += max(near_ - 0.6, 0.0);
  }
  vec3 result = screenBlend(c, chosen(vec3(1.0, 0.95, 0.85)) * luma(sum / 16.0) * 6.0 * uIntensity);
""",
        )
        VisualEffect.DREAMY -> MoreEffects.look(
            """
  vec3 sum = vec3(0.0);
  vec2 unit = shortSide() * 0.02 * uScale;
  for (int i = 0; i < 12; i++) {
    float a = float(i) * 2.399963;
    sum += pick(uv + vec2(cos(a), sin(a)) * sqrt(float(i + 1) / 12.0) * unit);
  }
  vec3 soft = screenBlend(c, sum / 12.0 * 0.7);
  vec3 result = mix(c, soft, uIntensity);
""",
        )
        VisualEffect.STAGE_LIGHTS -> MoreEffects.look(
            """
  vec3 light = vec3(0.0);
  for (int i = 0; i < 3; i++) {
    float k = float(i);
    vec2 origin = vec2(0.2 + k * 0.3, -0.05);
    float swing = sin(t * (0.9 + k * 0.3) + k * 2.0) * 0.5;
    vec2 d = uv - origin;
    float a = atan(d.x, d.y) - swing;
    float beam = smoothstep(0.16, 0.0, abs(a)) * smoothstep(1.3, 0.2, length(d));
    light += beam * chosen(wheel(k * 0.33 + 0.05));
  }
  vec3 result = screenBlend(c * (1.0 - 0.35 * uIntensity), light * uIntensity);
""",
        )
        VisualEffect.CAUSTICS -> MoreEffects.look(
            """
  vec2 p = square(uv) * 7.0 / uScale;
  float w = 0.0;
  for (int i = 0; i < 3; i++) {
    float k = float(i) + 1.0;
    w += abs(sin(p.x * k + t * k * 0.7 + sin(p.y * k * 0.8 - t)) + sin(p.y * k - t * 0.9 + sin(p.x * k * 1.3 + t)));
  }
  float bright = pow(max(0.0, 1.0 - w / 4.0), 3.0);
  vec3 result = screenBlend(c, vec3(0.7, 0.95, 1.0) * bright * 1.5 * uIntensity);
""",
        )
        VisualEffect.TWINKLE -> MoreEffects.look(
            """
  vec2 grid = square(uv) * 18.0 / uScale;
  vec2 cell = floor(grid);
  vec2 inside = fract(grid) - 0.5;
  float has = step(0.75, hash(cell));
  vec2 spot = (vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5) * 0.6;
  float d = length(inside - spot);
  float blink = 0.5 + 0.5 * sin(t * 4.0 + hash(cell + 1.3) * 6.28);
  float star = has * blink * (smoothstep(0.12, 0.0, d) + 0.04 / (d + 0.02) * 0.4);
  vec3 result = screenBlend(c, chosen(vec3(1.0, 0.95, 0.8)) * star * uIntensity);
""",
        )
        VisualEffect.ORBS -> MoreEffects.look(
            """
  vec2 q = square(uv);
  vec3 light = vec3(0.0);
  for (int i = 0; i < 9; i++) {
    float k = float(i);
    vec2 at = vec2(sin(t * 0.3 + k * 1.7) * 0.6, cos(t * 0.23 + k * 2.3) * 0.4);
    float size = (0.05 + 0.06 * hash(vec2(k, 2.0))) * uScale;
    float d = length(q - at);
    light += smoothstep(size, size * 0.3, d) * chosen(wheel(k * 0.13 + 0.55)) * 0.5;
  }
  vec3 result = screenBlend(c, light * uIntensity);
""",
        )
        VisualEffect.EDGE_GLOW -> MoreEffects.look(
            """
  float e = edges(uv, uScale);
  vec3 glow = chosen(vec3(0.2, 0.9, 1.0)) * smoothstep(0.15, 0.8, e);
  vec3 result = screenBlend(c * (1.0 - 0.3 * uIntensity), glow * uIntensity);
""",
        )
        VisualEffect.COLOR_LIGHT -> MoreEffects.look(
            """
  vec2 q = square(uv) / uScale;
  float hue = q.x * 0.4 + q.y * 0.25 + t * 0.15;
  vec3 light = wheel(hue);
  vec3 result = mix(c, c * (0.55 + light * 0.9), uIntensity);
""",
        )
        VisualEffect.SHIMMER -> MoreEffects.look(
            """
  float l = luma(c);
  vec2 cell = floor(uv * pixels() / (3.0 * uScale));
  float sparkle = step(0.985, hash(cell + floor(t * 12.0))) * smoothstep(0.55, 0.9, l);
  vec3 result = c + vec3(sparkle) * 0.9 * uIntensity + smoothstep(0.7, 1.0, l) * 0.12 * uIntensity;
""",
        )
        VisualEffect.DATAMOSH -> MoreEffects.look(
            """
  vec2 block = floor(uv * vec2(16.0, 9.0) / uScale);
  float time = floor(t * 6.0);
  float moved = step(0.6, hash(block + time));
  vec2 push = (vec2(hash(block + time + 1.0), hash(block + time + 2.0)) - 0.5) * 0.12 * moved;
  vec3 smear = pick(uv + push);
  smear = mix(smear, smear.gbr, moved * step(0.85, hash(block - time)));
  vec3 result = mix(c, smear, uIntensity);
""",
        )
        VisualEffect.PIXEL_SORT -> MoreEffects.look(
            """
  vec3 best = c;
  float step_ = 0.012 * uScale;
  for (int i = 1; i < 14; i++) {
    vec3 above = pick(uv + vec2(0.0, step_ * float(i)));
    if (luma(above) > luma(best) && luma(above) > 0.45) best = above;
  }
  vec3 result = mix(c, best, uIntensity);
""",
        )
        VisualEffect.BIT_CRUSH -> MoreEffects.look(
            """
  float levels = max(2.0, floor(5.0 / uScale));
  vec2 p = floor(uv * pixels() * 0.5);
  float dither = (hash(p) - 0.5) / levels;
  vec3 crushed = floor((c + dither) * levels + 0.5) / levels;
  vec3 result = mix(c, crushed, uIntensity);
""",
        )
        VisualEffect.GAMEBOY -> MoreEffects.look(
            """
  vec2 grid = vec2(160.0, 144.0) / uScale;
  vec2 cell = (floor(uv * grid) + 0.5) / grid;
  float l = luma(pick(cell));
  float level = floor(l * 3.99);
  vec3 tone = level < 1.0 ? vec3(0.06, 0.22, 0.06) : level < 2.0 ? vec3(0.19, 0.38, 0.19) : level < 3.0 ? vec3(0.55, 0.67, 0.06) : vec3(0.61, 0.74, 0.06);
  vec3 result = mix(c, tone, uIntensity);
""",
        )
        VisualEffect.EIGHT_BIT -> MoreEffects.look(
            """
  vec2 grid = vec2(96.0) / uScale / shortSide();
  vec2 cell = (floor(uv * grid) + 0.5) / grid;
  vec3 colour = floor(pick(cell) * vec3(7.0, 7.0, 3.0) + 0.5) / vec3(7.0, 7.0, 3.0);
  vec3 result = mix(c, colour, uIntensity);
""",
        )
        VisualEffect.SIGNAL_LOSS -> MoreEffects.look(
            """
  float row = floor(uv.y * 60.0);
  float time = floor(t * 10.0);
  float torn = step(0.82, hash(vec2(row, time)));
  vec2 at = uv + vec2((hash(vec2(row, time + 1.0)) - 0.5) * 0.25 * torn, 0.0);
  vec3 lost = pick(at);
  float snow = hash(uv * pixels() + time);
  lost = mix(lost, vec3(snow), torn * 0.6);
  vec3 result = mix(c, lost, uIntensity);
""",
        )
        VisualEffect.INTERLACE -> MoreEffects.look(
            """
  float line = mod(floor(uv.y * uResolution.y / (2.0 * uScale)), 2.0);
  vec3 shifted = pick(uv + vec2(0.01 * sin(t * 3.0) + 0.006, 0.0));
  vec3 laced = mix(c, shifted * 0.85, line);
  vec3 result = mix(c, laced, uIntensity);
""",
        )
        VisualEffect.TV_STATIC -> MoreEffects.look(
            """
  vec2 p = floor(uv * pixels() / (2.0 * uScale));
  float snow = hash(p + floor(t * 30.0) * 17.0);
  vec3 result = mix(c, vec3(snow), 0.55 * uIntensity);
""",
        )
        VisualEffect.RGB_WAVE -> MoreEffects.look(
            """
  float wave = sin(uv.y * 30.0 / uScale + t * 4.0) * 0.012;
  vec3 split = vec3(pick(uv + vec2(wave, 0.0)).r, c.g, pick(uv - vec2(wave, 0.0)).b);
  vec3 result = mix(c, split, uIntensity);
""",
        )
        VisualEffect.NEGATIVE_FLASH -> MoreEffects.look(
            """
  float on = 0.5 + 0.5 * sign(sin(t * 9.0));
  vec3 result = mix(c, 1.0 - c, on * uIntensity);
""",
        )
        VisualEffect.SPECTRUM -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 band = wheel(l * 0.85 + t * 0.1);
  vec3 result = mix(c, band * (0.35 + l), uIntensity);
""",
        )
        VisualEffect.BINARY -> MoreEffects.look(
            """
  vec2 p = floor(uv * pixels() / (2.0 * uScale));
  float pattern = mod(p.x + p.y * 2.0, 4.0) / 4.0 + 0.125;
  float on = step(pattern, luma(c));
  vec3 two = mix(vec3(0.05, 0.05, 0.12), chosen(vec3(0.95, 0.92, 0.8)), on);
  vec3 result = mix(c, two, uIntensity);
""",
        )
        VisualEffect.SUPER8 -> MoreEffects.look(
            """
  float time = floor(t * 18.0);
  vec2 jump = (vec2(hash(vec2(time, 1.0)), hash(vec2(time, 2.0))) - 0.5) * 0.006;
  vec3 film = pick(uv + jump) * vec3(1.1, 0.98, 0.78) + vec3(0.05, 0.03, 0.0);
  film += (hash(uv * pixels() + time) - 0.5) * 0.12 * uScale;
  vec2 d = uv - 0.5;
  film *= 1.0 - dot(d, d) * 1.4;
  vec3 result = mix(c, film, uIntensity);
""",
        )
        VisualEffect.SILENT_FILM -> MoreEffects.look(
            """
  float time = floor(t * 16.0);
  float l = luma(c);
  float flicker = 0.88 + 0.14 * hash(vec2(time, 9.0));
  float scratch = step(0.995, hash(vec2(floor(uv.x * 300.0), time))) * 0.4;
  float old = (l * 1.1 - 0.03) * flicker + scratch;
  vec2 d = uv - 0.5;
  old *= 1.0 - dot(d, d) * 1.8;
  vec3 result = mix(c, vec3(old), uIntensity);
""",
        )
        VisualEffect.FILM_FLICKER -> MoreEffects.look(
            """
  float time = floor(t * 14.0);
  float chance = hash(vec2(time, 5.0));
  float level = mix(0.65, 1.3, step(0.5, chance)) + (chance - 0.5) * 0.1;
  vec3 result = mix(c, c * level, uIntensity);
""",
        )
        VisualEffect.OLD_TV -> MoreEffects.look(
            """
  vec2 d = uv - 0.5;
  vec2 bent = 0.5 + d * (1.0 + dot(d, d) * 0.35);
  float inside = step(0.0, bent.x) * step(bent.x, 1.0) * step(0.0, bent.y) * step(bent.y, 1.0);
  float l = luma(pick(bent));
  float lines = 0.85 + 0.15 * sin(bent.y * uResolution.y * 1.5);
  float roll = 0.9 + 0.1 * sin(bent.y * 3.0 - t * 2.0);
  vec3 tv = vec3(l * lines * roll) * inside * (1.0 - dot(d, d) * 1.2);
  vec3 result = mix(c, tv, uIntensity);
""",
        )
        VisualEffect.FILM_GATE -> MoreEffects.look(
            """
  float time = floor(t * 12.0);
  float slip = step(0.85, hash(vec2(time, 3.0))) * 0.08 + (hash(vec2(time, 6.0)) - 0.5) * 0.008;
  vec2 at = vec2(uv.x + (hash(vec2(time, 8.0)) - 0.5) * 0.004, fract(uv.y + slip));
  float y = fract(uv.y + slip);
  float seam = smoothstep(0.0, 0.015, y) * smoothstep(1.0, 0.985, y);
  vec3 gate = pick(at) * (0.1 + 0.9 * seam);
  vec3 result = mix(c, gate, uIntensity);
""",
        )
        VisualEffect.HALATION -> MoreEffects.look(
            """
  vec3 sum = vec3(0.0);
  vec2 unit = shortSide() * 0.022 * uScale;
  for (int i = 0; i < 16; i++) {
    float a = float(i) * 2.399963;
    vec3 near_ = pick(uv + vec2(cos(a), sin(a)) * sqrt(float(i + 1) / 16.0) * unit);
    sum += smoothstep(0.55, 1.0, near_);
  }
  float glow = luma(sum / 16.0);
  vec3 result = screenBlend(c, vec3(1.0, 0.28, 0.1) * glow * 1.6 * uIntensity);
""",
        )
        VisualEffect.OVEREXPOSED -> MoreEffects.look(
            """
  vec3 blown = 1.0 - exp(-c * 2.6);
  blown = mix(blown, vec3(1.0, 0.98, 0.95), smoothstep(0.75, 1.0, luma(blown)) * 0.6);
  vec3 result = mix(c, blown, uIntensity);
""",
        )
        VisualEffect.DAGUERREOTYPE -> MoreEffects.look(
            """
  float l = luma(c);
  vec3 silver = vec3(l * 0.95 + 0.05, l * 0.97 + 0.04, l + 0.06) * (0.9 + 0.1 * clouds(uv * 18.0 + t * 0.1));
  vec2 d = uv - 0.5;
  silver *= 1.0 - smoothstep(0.1, 0.42, dot(d, d)) * 0.85;
  vec3 result = mix(c, silver, uIntensity);
""",
        )
        VisualEffect.COLOR_PENCIL -> MoreEffects.look(
            """
  float e = edges(uv, uScale);
  float paper = 0.92 + 0.08 * noise(uv * pixels() * 0.35);
  vec3 lines = mix(vec3(1.0), c * 0.85, smoothstep(0.08, 0.5, e));
  vec3 shade = mix(lines, mix(vec3(1.0), c, 0.35), 0.3) * paper;
  vec3 result = mix(c, shade, uIntensity);
""",
        )
        VisualEffect.INK -> MoreEffects.look(
            """
  float e = edges(uv, uScale);
  float l = luma(c);
  float ink = smoothstep(0.35, 0.25, l) * 0.8 + smoothstep(0.15, 0.45, e);
  vec3 page = vec3(0.97, 0.95, 0.9) * (1.0 - clamp(ink, 0.0, 1.0));
  vec3 result = mix(c, page, uIntensity);
""",
        )
        VisualEffect.COMIC -> MoreEffects.look(
            """
  vec3 flat_ = floor(c * 4.0 + 0.5) / 4.0;
  vec2 grid = fract(uv * pixels() / (6.0 * uScale)) - 0.5;
  float dot_ = step(length(grid), (1.0 - luma(c)) * 0.55);
  flat_ *= 1.0 - dot_ * 0.25;
  flat_ *= 1.0 - smoothstep(0.2, 0.55, edges(uv, uScale));
  vec3 result = mix(c, flat_, uIntensity);
""",
        )
        VisualEffect.NEON_EDGES -> MoreEffects.look(
            """
  float e = smoothstep(0.08, 0.6, edges(uv, uScale));
  vec3 neon = e * chosen(wheel(uv.x * 0.5 + uv.y * 0.3));
  vec3 result = mix(c, neon, uIntensity);
""",
        )
        VisualEffect.MOSAIC_TILES -> MoreEffects.look(
            """
  vec2 grid = vec2(40.0) / uScale / shortSide();
  vec2 cell = floor(uv * grid);
  vec2 inside = fract(uv * grid);
  vec3 tile = pick((cell + 0.5) / grid);
  float grout = step(0.08, inside.x) * step(0.08, inside.y);
  vec3 laid = mix(vec3(0.85, 0.83, 0.78), tile * (0.9 + 0.2 * hash(cell)), grout);
  vec3 result = mix(c, laid, uIntensity);
""",
        )
        VisualEffect.CROSS_STITCH -> MoreEffects.look(
            """
  vec2 grid = vec2(70.0) / uScale / shortSide();
  vec2 cell = floor(uv * grid);
  vec2 inside = fract(uv * grid) - 0.5;
  vec3 thread = pick((cell + 0.5) / grid);
  float x = min(abs(inside.x - inside.y), abs(inside.x + inside.y));
  float stitch = smoothstep(0.2, 0.08, x);
  vec3 cloth = mix(vec3(0.94, 0.92, 0.86), thread, stitch);
  vec3 result = mix(c, cloth, uIntensity);
""",
        )
        VisualEffect.CHARCOAL -> MoreEffects.look(
            """
  float l = luma(c);
  float e = edges(uv, uScale);
  float grain = noise(uv * pixels() * vec2(0.25, 0.9));
  float dark = clamp((1.0 - l) * 0.9 + e * 0.6, 0.0, 1.0) * (0.75 + 0.5 * grain);
  vec3 result = mix(c, vec3(0.96, 0.95, 0.92) * (1.0 - clamp(dark, 0.0, 1.0)), uIntensity);
""",
        )
        VisualEffect.PAPER -> MoreEffects.look(
            """
  float fibre = clouds(uv * pixels() * 0.04 / uScale);
  vec3 page = mix(vec3(luma(c)), c, 0.5) * (0.82 + 0.25 * fibre) * vec3(1.0, 0.97, 0.9);
  vec3 result = mix(c, page, uIntensity);
""",
        )
        VisualEffect.PAINT_DABS -> MoreEffects.look(
            """
  vec2 grid = vec2(55.0) / uScale / shortSide();
  vec2 p = uv * grid;
  vec2 cell = floor(p);
  vec3 best = c;
  float nearest = 9.0;
  for (int y = -1; y <= 1; y++) {
    for (int x = -1; x <= 1; x++) {
      vec2 other = cell + vec2(float(x), float(y));
      vec2 spot = other + vec2(hash(other), hash(other + 5.3));
      float d = length((p - spot) * vec2(1.0, 0.6));
      if (d < nearest) {
        nearest = d;
        best = pick(spot / grid);
      }
    }
  }
  vec3 result = mix(c, best * (0.92 + 0.1 * (1.0 - nearest)), uIntensity);
""",
        )
        VisualEffect.CELLS -> MoreEffects.look(
            """
  vec2 grid = vec2(26.0) / uScale / shortSide();
  vec2 p = uv * grid;
  vec2 cell = floor(p);
  float first = 9.0;
  float second = 9.0;
  vec3 colour = c;
  for (int y = -1; y <= 1; y++) {
    for (int x = -1; x <= 1; x++) {
      vec2 other = cell + vec2(float(x), float(y));
      vec2 spot = other + vec2(hash(other + 1.7), hash(other + 9.1));
      float d = length(p - spot);
      if (d < first) {
        second = first;
        first = d;
        colour = pick(spot / grid);
      } else if (d < second) {
        second = d;
      }
    }
  }
  float wall = smoothstep(0.02, 0.08, second - first);
  vec3 result = mix(c, colour * wall, uIntensity);
""",
        )
        VisualEffect.LINO_CUT -> MoreEffects.look(
            """
  float l = luma(c) + (noise(uv * pixels() * 0.06 / uScale) - 0.5) * 0.25;
  float cut = step(0.45, l);
  vec3 print_ = mix(chosen(vec3(0.1, 0.08, 0.1)), vec3(0.95, 0.93, 0.86), cut);
  vec3 result = mix(c, print_, uIntensity);
""",
        )
        VisualEffect.WAVE -> MoreEffects.look(
            """
  vec2 at = uv + vec2(sin(uv.y * 14.0 / uScale + t * 3.0), cos(uv.x * 10.0 / uScale + t * 2.0) * 0.5) * 0.02 * uIntensity;
  vec3 result = pick(mirrored(at));
""",
        )
        VisualEffect.PINCH -> MoreEffects.look(
            """
  vec2 q = square(uv);
  float r = length(q);
  float reach = 0.6 * uScale;
  float pull = r < reach ? pow(r / reach, 1.0 / (1.0 + uIntensity * 0.9)) * reach / max(r, 0.0001) : 1.0;
  vec3 result = pick(unsquare(q * pull));
""",
        )
        VisualEffect.BULGE -> MoreEffects.look(
            """
  vec2 q = square(uv);
  float r = length(q);
  float reach = 0.5 * uScale;
  float push = r < reach ? pow(r / reach, 1.0 + uIntensity) * reach / max(r, 0.0001) : 1.0;
  vec3 result = pick(unsquare(q * push));
""",
        )
        VisualEffect.SLOW_ZOOM -> MoreEffects.look(
            """
  float zoom = 1.0 + (0.12 + 0.1 * sin(t * 0.8)) * uIntensity;
  vec3 result = pick(0.5 + (uv - 0.5) / zoom);
""",
        )
        VisualEffect.DRIFT -> MoreEffects.look(
            """
  float zoom = 1.0 + 0.15 * uIntensity;
  vec2 move = uDir * sin(t * 0.9) * 0.06 * uIntensity;
  vec3 result = pick(0.5 + (uv - 0.5) / zoom + move);
""",
        )
        VisualEffect.VORTEX -> MoreEffects.look(
            """
  vec2 q = square(uv);
  float r = length(q);
  float twist = (1.0 - smoothstep(0.0, 0.7 * uScale, r)) * 3.0 * uIntensity * sin(t * 1.3);
  vec3 result = pick(unsquare(turned(q, twist)));
""",
        )
        VisualEffect.TRIPLE -> MoreEffects.look(
            """
  float part = floor(uv.x * 3.0);
  vec2 at = vec2(fract(uv.x * 3.0) / 3.0 + 1.0 / 3.0, uv.y);
  vec3 copy_ = pick(at) * (part == 1.0 ? 1.0 : 0.85);
  vec3 result = mix(c, copy_, uIntensity);
""",
        )
        VisualEffect.POLAR -> MoreEffects.look(
            """
  vec2 q = square(uv);
  float a = atan(q.y, q.x) / 6.2831853 + 0.5;
  float r = length(q) * 1.4;
  vec2 at = vec2(fract(a + t * 0.05), clamp(1.0 - r, 0.0, 1.0));
  vec3 result = mix(c, pick(at), uIntensity);
""",
        )
        VisualEffect.STARFIELD -> MoreEffects.look(
            """
  vec2 q = square(uv);
  vec3 light = vec3(0.0);
  for (int i = 0; i < 40; i++) {
    float k = float(i);
    float a = hash(vec2(k, 1.0)) * 6.2831853;
    float depth = fract(hash(vec2(k, 2.0)) + t * 0.25);
    vec2 at = vec2(cos(a), sin(a)) * depth * depth * 0.9;
    vec2 trail = vec2(cos(a), sin(a)) * 0.03 * depth * uScale;
    vec2 d = q - at;
    float along = clamp(dot(d, -trail) / max(dot(trail, trail), 0.00001), 0.0, 1.0);
    float dist = length(d + trail * along);
    light += vec3(smoothstep(0.004 + depth * 0.004, 0.0, dist)) * depth;
  }
  vec3 result = screenBlend(c * (1.0 - 0.55 * uIntensity), light * uIntensity);
""",
        )
        VisualEffect.PETALS -> MoreEffects.look(
            """
  vec2 q = square(uv);
  vec3 cover = c;
  for (int i = 0; i < 18; i++) {
    float k = float(i);
    float fall = fract(hash(vec2(k, 3.0)) + t * (0.08 + 0.05 * hash(vec2(k, 4.0))));
    vec2 at = vec2((hash(vec2(k, 5.0)) - 0.5) * 1.8 + sin(t + k) * 0.1, 0.6 - fall * 1.2);
    vec2 d = turned(q - at, t * 1.5 + k);
    float petal = smoothstep(1.0, 0.8, length(d / (vec2(0.035, 0.018) * uScale)));
    cover = mix(cover, chosen(vec3(1.0, 0.7, 0.8)) * (0.85 + 0.15 * hash(vec2(k, 6.0))), petal * uIntensity);
  }
  vec3 result = cover;
""",
        )
        VisualEffect.EMBERS -> MoreEffects.look(
            """
  vec2 q = square(uv);
  vec3 light = vec3(0.0);
  for (int i = 0; i < 30; i++) {
    float k = float(i);
    float rise = fract(hash(vec2(k, 7.0)) + t * (0.12 + 0.1 * hash(vec2(k, 8.0))));
    vec2 at = vec2((hash(vec2(k, 9.0)) - 0.5) * 1.8 + sin(t * 2.0 + k) * 0.04, -0.6 + rise * 1.2);
    float d = length(q - at);
    float glow = smoothstep(0.02 * uScale, 0.0, d) + 0.003 / (d + 0.006);
    light += vec3(1.0, 0.45, 0.1) * glow * (1.0 - rise);
  }
  vec3 result = screenBlend(c, light * uIntensity);
""",
        )
        VisualEffect.CLOUD_SHADOWS -> MoreEffects.look(
            """
  float cloud = clouds(uv * 3.0 / uScale + vec2(t * 0.12, t * 0.04));
  float shade = smoothstep(0.45, 0.7, cloud);
  vec3 result = mix(c, c * 0.45, shade * uIntensity);
""",
        )
        VisualEffect.SKIN_SMOOTH -> MoreEffects.look(
            """
  vec2 s = shortSide() / 540.0 * 1.5 * uScale;
  vec3 sum = c;
  float weight = 1.0;
  for (int x = -3; x <= 3; x++) {
    for (int y = -3; y <= 3; y++) {
      vec3 n = pick(uv + vec2(float(x), float(y)) * s);
      vec3 d = n - c;
      float k = exp(-dot(d, d) * 80.0);
      sum += n * k;
      weight += k;
    }
  }
  vec3 soft = sum / weight;
  float cb = 0.5 - 0.169 * c.r - 0.331 * c.g + 0.5 * c.b;
  float cr = 0.5 + 0.5 * c.r - 0.419 * c.g - 0.081 * c.b;
  float skin = (1.0 - smoothstep(0.06, 0.1, abs(cr - 0.6))) * (1.0 - smoothstep(0.08, 0.13, abs(cb - 0.4)));
  vec3 result = mix(c, soft * 1.02, skin * uIntensity);
""",
        )
        VisualEffect.ENHANCE -> MoreEffects.look(
            """
  vec2 s = shortSide() / 540.0 * 2.0;
  vec3 blur = (pick(uv + vec2(s.x, 0.0)) + pick(uv - vec2(s.x, 0.0)) + pick(uv + vec2(0.0, s.y)) + pick(uv - vec2(0.0, s.y))) * 0.25;
  vec3 sharp = c + (c - blur) * 1.1;
  float l = luma(sharp);
  float grey = max(max(sharp.r, sharp.g), sharp.b) - min(min(sharp.r, sharp.g), sharp.b);
  vec3 vivid = mix(vec3(l), sharp, 1.0 + 0.35 * (1.0 - grey));
  vec3 lifted = (vivid - 0.5) * 1.08 + 0.5 + (0.5 - l) * 0.06;
  vec3 result = mix(c, lifted, uIntensity);
""",
        )
        VisualEffect.DENOISE -> MoreEffects.look(
            """
  vec2 s = shortSide() / 540.0 * uScale;
  vec3 sum = c;
  float weight = 1.0;
  for (int x = -2; x <= 2; x++) {
    for (int y = -2; y <= 2; y++) {
      vec3 n = pick(uv + vec2(float(x), float(y)) * s);
      vec3 d = n - c;
      float k = exp(-dot(d, d) * 150.0);
      sum += n * k;
      weight += k;
    }
  }
  vec3 result = mix(c, sum / weight, uIntensity);
""",
        )
        VisualEffect.SKY_SWAP -> MoreEffects.look(
            """
  float l = luma(c);
  float spread = max(max(c.r, c.g), c.b) - min(min(c.r, c.g), c.b);
  float blue = smoothstep(0.02, 0.14, c.b - max(c.r, c.g) * 0.9) * smoothstep(0.3, 0.55, l);
  float white = smoothstep(0.78, 0.92, l) * (1.0 - smoothstep(0.06, 0.16, spread));
  float sky = max(blue, white) * smoothstep(0.35, 0.65, uv.y);
  vec3 top = chosen(vec3(0.1, 0.25, 0.7));
  vec3 low = mix(vec3(1.0, 0.6, 0.35), top, 0.25);
  vec3 grad = mix(low, top, smoothstep(0.4, 1.0, uv.y));
  float cloud = clouds(vec2(uv.x * 3.0 + t * 0.02, uv.y * 6.0));
  grad = mix(grad, vec3(1.0, 0.95, 0.9), smoothstep(0.55, 0.8, cloud) * 0.5);
  vec3 result = mix(c, grad * (0.7 + 0.3 * l / max(0.35, l)), sky * uIntensity);
""",
        )
        VisualEffect.BEAT_ZOOM -> MoreEffects.look(
            """
  float beat = fract(t * 2.0);
  float zoom = 1.0 + 0.2 * exp(-beat * 7.0) * uIntensity;
  vec3 result = pick((uv - 0.5) / zoom + 0.5);
""",
        )
        VisualEffect.BEAT_FLASH -> MoreEffects.look(
            """
  float beat = fract(t * 2.0);
  float hit = exp(-beat * 12.0);
  float zoom = 1.0 + 0.06 * hit * uIntensity;
  vec3 z = pick((uv - 0.5) / zoom + 0.5);
  vec3 result = mix(z, screenBlend(z, chosen(vec3(1.0))), hit * uIntensity);
""",
        )
        VisualEffect.BARS_REMOVE -> MoreEffects.look(
            """
  // How far the dark bands reach in from each edge, looked for along a few lines.
  float top = 0.0;
  float side = 0.0;
  for (int i = 1; i <= 20; i++) {
    float d = float(i) / 80.0;
    float row = max(max(luma(pick(vec2(0.3, d))), luma(pick(vec2(0.7, d)))),
                    max(luma(pick(vec2(0.3, 1.0 - d))), luma(pick(vec2(0.7, 1.0 - d)))));
    if (row < 0.07 && top >= d - 0.02) top = d;
    float col = max(max(luma(pick(vec2(d, 0.3))), luma(pick(vec2(d, 0.7)))),
                    max(luma(pick(vec2(1.0 - d, 0.3))), luma(pick(vec2(1.0 - d, 0.7)))));
    if (col < 0.07 && side >= d - 0.02) side = d;
  }
  // Dark all the way in is a dark scene, not bars.
  if (top > 0.24) top = 0.0;
  if (side > 0.24) side = 0.0;
  float zoom = max(1.0 / (1.0 - 2.0 * top), 1.0 / (1.0 - 2.0 * side));
  zoom = mix(1.0, zoom, uIntensity);
  vec3 result = pick((uv - 0.5) / zoom + 0.5);
""",
        )
        VisualEffect.DEFLICKER -> MoreEffects.look(
            """
  float mean = 0.0;
  for (int x = 0; x < 5; x++) {
    for (int y = 0; y < 5; y++) {
      mean += luma(pick(vec2((float(x) + 0.5) / 5.0, (float(y) + 0.5) / 5.0)));
    }
  }
  mean = max(mean / 25.0, 0.04);
  float gain = clamp(mix(1.0, 0.45 / mean, 0.6 * uIntensity), 0.7, 1.45);
  vec3 result = c * gain;
""",
        )
        else -> error("No shader for $effect")
    }
}
