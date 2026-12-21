#!/usr/bin/env python3
"""Compiles every GLSL shader of the app in a headless browser (WebGL speaks the same GLSL ES 1.00
as Android's OpenGL ES 2.0) and draws each one on a test picture into contact sheets.

    tools/shaders/run.sh [output folder]

A compile or link error fails the run. This does not replace the tests on a device.
"""
import base64
import io
import json
import pathlib
import sys

from PIL import Image, ImageChops, ImageDraw, ImageStat
from playwright.sync_api import sync_playwright

WIDTH, HEIGHT = 270, 480
# How far a mixing change has come.
MIX_MOMENTS = (0.0, 0.2, 0.4, 0.5, 0.6, 0.8, 1.0)
# The way out of one clip, then the way into the next: (side, progress).
TRANSITION_MOMENTS = ((1, 0.0), (1, 0.3), (1, 0.55), (1, 0.8), (1, 1.0), (-1, 1.0), (-1, 0.55))

PAGE = """
<canvas id="c" width="%d" height="%d"></canvas>
<script>
const W = %d, H = %d;
const canvas = document.getElementById('c');
const gl = canvas.getContext('webgl', {preserveDrawingBuffer: true, antialias: false});

function scene() {
  const s = document.createElement('canvas'); s.width = W; s.height = H;
  const g = s.getContext('2d');
  const sky = g.createLinearGradient(0, 0, 0, H);
  sky.addColorStop(0, '#1b3a6b'); sky.addColorStop(0.55, '#e8875a'); sky.addColorStop(1, '#2a1a33');
  g.fillStyle = sky; g.fillRect(0, 0, W, H);
  g.fillStyle = '#fff4c2'; g.beginPath(); g.arc(W * 0.68, H * 0.24, 34, 0, 7); g.fill();
  g.fillStyle = '#0d2b24';
  g.beginPath(); g.moveTo(0, H * 0.72); g.lineTo(W * 0.35, H * 0.45); g.lineTo(W * 0.62, H * 0.7);
  g.lineTo(W * 0.8, H * 0.56); g.lineTo(W, H * 0.74); g.lineTo(W, H); g.lineTo(0, H); g.fill();
  const colors = ['#ff3b30', '#34c759', '#0a84ff', '#ffffff', '#000000', '#ffd60a'];
  colors.forEach((c, i) => { g.fillStyle = c; g.fillRect(i * W / 6, H * 0.84, W / 6, H * 0.08); });
  g.strokeStyle = '#ffffff'; g.lineWidth = 2;
  for (let x = 12; x < W; x += 26) { g.beginPath(); g.moveTo(x, H * 0.93); g.lineTo(x, H); g.stroke(); }
  g.fillStyle = '#ffffff'; g.font = 'bold 44px sans-serif'; g.textAlign = 'center';
  g.fillText('TOP 123', W / 2, 60);
  return s;
}

function compile(type, source) {
  const shader = gl.createShader(type);
  gl.shaderSource(shader, source); gl.compileShader(shader);
  if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(shader));
  return shader;
}
function program(vertex, fragment) {
  const p = gl.createProgram();
  gl.attachShader(p, compile(gl.VERTEX_SHADER, vertex));
  gl.attachShader(p, compile(gl.FRAGMENT_SHADER, fragment));
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p));
  return p;
}
function texture(source) {
  const t = gl.createTexture();
  gl.bindTexture(gl.TEXTURE_2D, t);
  gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
  if (source) gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, source);
  else gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, W, H, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  return t;
}
function earlier() {
  const s = document.createElement('canvas'); s.width = W; s.height = H;
  const g = s.getContext('2d');
  const grass = g.createLinearGradient(0, 0, W, H);
  grass.addColorStop(0, '#0b6b3a'); grass.addColorStop(1, '#a8e063');
  g.fillStyle = grass; g.fillRect(0, 0, W, H);
  g.strokeStyle = '#ffffff'; g.lineWidth = 6;
  g.beginPath(); g.arc(W / 2, H / 2, W * 0.3, 0, 7); g.stroke();
  g.beginPath(); g.moveTo(0, H / 2); g.lineTo(W, H / 2); g.stroke();
  g.fillStyle = '#7a1fa2'; g.fillRect(W * 0.08, H * 0.08, W * 0.3, H * 0.16);
  g.fillStyle = '#ffffff'; g.font = 'bold 44px sans-serif'; g.textAlign = 'center';
  g.fillText('BEFORE', W / 2, H - 40);
  return s;
}
const picture = texture(scene());
const previous = texture(earlier());
const buffers = [0, 1].map(() => {
  const t = texture(null);
  const f = gl.createFramebuffer();
  gl.bindFramebuffer(gl.FRAMEBUFFER, f);
  gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, t, 0);
  return {t, f};
});
const quad = gl.createBuffer();
gl.bindBuffer(gl.ARRAY_BUFFER, quad);
gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1,-1,0,1, 1,-1,0,1, -1,1,0,1, 1,1,0,1]), gl.STATIC_DRAW);

// passes: [{vertex, fragment, uniforms: {name: number | [x, y]}}]
function draw(passes) {
  let input = picture;
  passes.forEach((pass, index) => {
    const p = program(pass.vertex, pass.fragment);
    const last = index === passes.length - 1;
    gl.bindFramebuffer(gl.FRAMEBUFFER, last ? null : buffers[index %% 2].f);
    gl.viewport(0, 0, W, H);
    gl.useProgram(p);
    const position = gl.getAttribLocation(p, 'aFramePosition');
    gl.enableVertexAttribArray(position);
    gl.vertexAttribPointer(position, 4, gl.FLOAT, false, 0, 0);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, input);
    gl.uniform1i(gl.getUniformLocation(p, 'uTexSampler'), 0);
    const second = gl.getUniformLocation(p, 'uPrevious');
    if (second !== null) {
      gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, previous);
      gl.uniform1i(second, 1);
      gl.activeTexture(gl.TEXTURE0);
    }
    for (const [name, value] of Object.entries(pass.uniforms)) {
      const where = gl.getUniformLocation(p, name);
      if (where === null) continue;
      if (!Array.isArray(value)) gl.uniform1f(where, value);
      else if (value.length === 1) gl.uniform1f(where, value[0]);
      else if (value.length === 2) gl.uniform2f(where, value[0], value[1]);
      else gl.uniform3f(where, value[0], value[1], value[2]);
    }
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    if (!last) input = buffers[index %% 2].t;
  });
  return canvas.toDataURL('image/png');
}
</script>
""" % (WIDTH, HEIGHT, WIDTH, HEIGHT)


CHART = """
precision highp float;
varying vec2 vTexSamplingCoord;
vec3 hsv(float h, float s, float v) {
  vec3 k = clamp(abs(fract(h + vec3(0.0, 0.667, 0.333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
  return v * mix(vec3(1.0), k, s);
}
void main() {
  vec2 cell = floor(vec2(vTexSamplingCoord.x * 8.0, (1.0 - vTexSamplingCoord.y) * 10.0));
  float across = cell.x / 7.0;
  vec3 colour = vec3(across);
  if (cell.y == 1.0) colour = mix(vec3(0.34, 0.22, 0.16), vec3(0.98, 0.83, 0.72), across);
  if (cell.y > 1.5) {
    float s = cell.y < 4.5 ? 0.35 : cell.y < 7.5 ? 0.65 : 0.95;
    float v = mod(cell.y - 2.0, 3.0) < 0.5 ? 0.35 : mod(cell.y - 2.0, 3.0) < 1.5 ? 0.65 : 0.92;
    colour = hsv(cell.x / 8.0, s, v);
  }
  gl_FragColor = vec4(colour, 1.0);
}
"""


def main():
    shaders = json.loads(pathlib.Path(sys.argv[1]).read_text())
    out = pathlib.Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    vertex = shaders["vertex"]
    base = {"uResolution": [WIDTH, HEIGHT], "uTime": 1.37, "uIntensity": 0.7}

    def one(fragment, **uniforms):
        return {"vertex": vertex, "fragment": fragment, "uniforms": {**base, **uniforms}}

    colour_off = dict(uExposure=0, uBrightness=0, uContrast=1, uSaturation=1, uTemperature=0, uTint=0,
                      uHighlights=0, uShadows=0, uSepia=0, uFade=0, uTeal=0, uGamma=1, uHue=0, uMono=0,
                      uMonoWeights=[0.299, 0.587, 0.114], uShadowTint=[0, 0, 0], uHighlightTint=[0, 0, 0])
    # A chart of greys, skin, and hues at several strengths, to compare filters on.
    chart = {"vertex": vertex, "fragment": CHART, "uniforms": {}}
    sheets = {"effects": [("original", [one(shaders["copy"])])]}
    for name, effect in shaders["effects"].items():
        for variant, moments in effect["variants"].items():
            for moment, uniforms in enumerate(moments):
                passes = [{"vertex": vertex, "fragment": effect["fragment"], "uniforms": uniforms}]
                sheets[f"effect|{name}|{variant}|{moment}"] = [(name, passes)]

    changes = {
        "exposure+": dict(uExposure=0.6), "brightness+": dict(uBrightness=0.2), "contrast+": dict(uContrast=1.5),
        "saturation 0": dict(uSaturation=0), "warm": dict(uTemperature=0.8), "tint+": dict(uTint=0.8),
        "highlights-": dict(uHighlights=-0.9), "shadows+": dict(uShadows=0.9), "sepia": dict(uSepia=1),
        "fade": dict(uFade=1), "teal": dict(uTeal=1), "gamma": dict(uGamma=1.5), "hue": dict(uHue=1.6),
        "mono": dict(uMono=1), "shadow tint": dict(uShadowTint=[-0.1, 0.0, 0.15]),
        "highlight tint": dict(uHighlightTint=[0.15, 0.0, -0.1]),
    }
    sheets["colour"] = [("original", [one(shaders["color"], **colour_off)])] + [
        (name, [one(shaders["color"], **{**colour_off, **change})]) for name, change in changes.items()
    ]
    sheets["motion"] = [
        ("moved right+down", [one(shaders["motion"], uOffset=[0.2, -0.15], uScale=1, uAngle=0, uAlpha=1)]),
        ("scale 0.6", [one(shaders["motion"], uOffset=[0, 0], uScale=0.6, uAngle=0, uAlpha=1)]),
        ("turn 20 cw", [one(shaders["motion"], uOffset=[0, 0], uScale=0.8, uAngle=0.349, uAlpha=1)]),
        ("alpha 0.4", [one(shaders["motion"], uOffset=[0, 0], uScale=1, uAngle=0, uAlpha=0.4)]),
    ]
    sheets["filter|original"] = [("chart", [chart]), ("scene", [one(shaders["copy"])])]
    for name, uniforms in shaders["filters"].items():
        grade = {"vertex": vertex, "fragment": shaders["color"], "uniforms": uniforms}
        sheets["filter|" + name] = [("chart", [chart, grade]), ("scene", [grade])]
    for name, fragment in shaders["transitions"].items():
        sheets["transition|" + name] = [
            (f"{name} {'out' if side > 0 else 'in'} {p}", [one(fragment, uProgress=p, uSide=side)])
            for side, p in TRANSITION_MOMENTS
        ]

    # The picture before: drawn alone by a shader that reads only it.
    only_previous = """
precision highp float;
varying vec2 vTexSamplingCoord;
uniform sampler2D uPrevious;
void main() { gl_FragColor = texture2D(uPrevious, vTexSamplingCoord); }
"""
    sheets["mix|BEFORE"] = [("before", [{"vertex": vertex, "fragment": only_previous, "uniforms": {}}])]
    sheets["mix|AFTER"] = [("after", [one(shaders["copy"])])]
    for name, fragment in shaders["mixes"].items():
        sheets["mix|" + name] = [
            (f"{name} {p}", [{"vertex": vertex, "fragment": fragment,
                              "uniforms": {"uResolution": [WIDTH, HEIGHT], "uProgress": p}}])
            for p in MIX_MOMENTS
        ]

    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(
            executable_path="/usr/bin/google-chrome",
            args=["--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader"],
        )
        page = browser.new_page()
        page.set_content(PAGE)
        images = {}
        for sheet, entries in sheets.items():
            images[sheet] = []
            for label, passes in entries:
                try:
                    url = page.evaluate("passes => draw(passes)", passes)
                except Exception as error:  # report which shader failed
                    sys.exit(f"{sheet}/{label}: {error}")
                data = base64.b64decode(url.split(",", 1)[1])
                images[sheet].append((label, Image.open(io.BytesIO(data)).convert("RGB")))
        browser.close()

    def save(name, entries, columns):
        rows = (len(entries) + columns - 1) // columns
        sheet = Image.new("RGB", (columns * (WIDTH + 6), rows * (HEIGHT + 22)), (40, 40, 40))
        draw = ImageDraw.Draw(sheet)
        for index, (label, image) in enumerate(entries):
            x, y = (index % columns) * (WIDTH + 6), (index // columns) * (HEIGHT + 22)
            sheet.paste(image, (x, y + 20))
            draw.text((x + 4, y + 4), label, fill=(255, 255, 0))
        sheet.save(out / f"{name}.png")

    failures = check_effects(images, shaders["effects"], out)
    save("colour", images.pop("colour"), 6)
    failures += check_filters(images, out)
    save("motion", images.pop("motion"), 4)
    failures += check_transitions(images, out)
    failures += check_mixes(images, out)
    if failures:
        sys.exit("\n".join(failures))
    print("All shaders compiled; sheets are in", out)


def check_transitions(images, out, per_sheet=10):
    """Each change must leave the picture alone at its ends, alter it in between, and look like no
    other. The two halves should meet in the middle; those that do not are listed to be looked at."""
    changes = {key.split("|")[1]: [image for _, image in images.pop(key)]
               for key in [key for key in images if key.startswith("transition|")]}
    original = next(iter(changes.values()))[0]
    failures, apart = [], []
    names = list(changes)
    for name, frames in changes.items():
        if differs(original, frames[0]) > 0.001:
            failures.append(f"{name} alters the picture before it has started")
        if differs(original, frames[2]) < 0.1:
            failures.append(f"{name} hardly changes the picture half way")
        middle = differs(frames[4], frames[5])
        if middle > 0.1:
            apart.append(f"{name} {middle:.2f}")
    for index, first in enumerate(names):
        for second in names[index + 1:]:
            if max(differs(changes[first][m], changes[second][m]) for m in (1, 2, 3)) < 0.05:
                failures.append(f"{first} and {second} look the same")
    for page in range(0, len(names), per_sheet):
        part = names[page:page + per_sheet]
        sheet = Image.new("RGB", (len(TRANSITION_MOMENTS) * 138, len(part) * 258), (40, 40, 40))
        draw = ImageDraw.Draw(sheet)
        for row, name in enumerate(part):
            draw.text((4, row * 258 + 3), name, fill=(255, 255, 0))
            for column, frame in enumerate(changes[name]):
                sheet.paste(frame.resize((135, 240)), (column * 138, row * 258 + 16))
        sheet.save(out / f"transitions-{page // per_sheet + 1}.png")
    print(f"{len(names)} transitions. Halves that differ in the middle: {', '.join(apart) or 'none'}")
    return failures


def check_filters(images, out):
    """Each filter must visibly change colours and look like no other. Compared by the average
    difference per channel, out of 255, over the colour chart."""
    pictures = {key.split("|")[1]: [image for _, image in images.pop(key)]
                for key in [key for key in images if key.startswith("filter|")]}

    def apart(first, second):
        return sum(ImageStat.Stat(ImageChops.difference(first, second)).mean) / 3

    failures, closest = [], []
    original = pictures["original"][0]
    names = [name for name in pictures if name != "original"]
    for name in names:
        if apart(original, pictures[name][0]) < 5:
            failures.append(f"filter {name} is too faint: {apart(original, pictures[name][0]):.1f}")
    for index, first in enumerate(names):
        for second in names[index + 1:]:
            distance = apart(pictures[first][0], pictures[second][0])
            if distance < 4:
                failures.append(f"filters {first} and {second} look the same: {distance:.1f}")
            elif distance < 6:
                closest.append(f"{first}/{second} {distance:.1f}")
    print(f"{len(names)} filters. Closest pairs: {', '.join(closest) or 'none under 6'}")

    all_names = ["original"] + names
    per_page, columns = 30, 10
    for page in range(0, len(all_names), per_page):
        part = all_names[page:page + per_page]
        rows = (len(part) + columns - 1) // columns
        sheet = Image.new("RGB", (columns * 141, rows * 258), (40, 40, 40))
        draw = ImageDraw.Draw(sheet)
        for index, name in enumerate(part):
            x, y = (index % columns) * 141, (index // columns) * 258
            draw.text((x + 4, y + 3), name, fill=(255, 255, 0))
            sheet.paste(pictures[name][1].resize((135, 240)), (x, y + 16))
        sheet.save(out / f"filters-{page // per_page + 1}.png")
    return failures


def check_mixes(images, out):
    """A mixing change must be exactly the old picture at its start and exactly the new one at its
    end, show something else in between, and look like no other."""
    before = images.pop("mix|BEFORE")[0][1]
    after = images.pop("mix|AFTER")[0][1]
    changes = {key.split("|")[1]: [image for _, image in images.pop(key)]
               for key in [key for key in images if key.startswith("mix|")]}
    failures = []
    names = list(changes)
    for name, frames in changes.items():
        if differs(before, frames[0]) > 0.001:
            failures.append(f"{name} does not start on the old picture: {differs(before, frames[0]):.3f}")
        if differs(after, frames[-1]) > 0.001:
            failures.append(f"{name} does not end on the new picture: {differs(after, frames[-1]):.3f}")
        if min(differs(before, frames[3]), differs(after, frames[3])) < 0.1:
            failures.append(f"{name} hardly mixes half way")
    for index, first in enumerate(names):
        for second in names[index + 1:]:
            if max(differs(changes[first][m], changes[second][m]) for m in (2, 3, 4)) < 0.05:
                failures.append(f"{first} and {second} look the same")
    sheet = Image.new("RGB", (len(MIX_MOMENTS) * 138, len(names) * 258), (40, 40, 40))
    draw = ImageDraw.Draw(sheet)
    for row, name in enumerate(names):
        draw.text((4, row * 258 + 3), name, fill=(255, 255, 0))
        for column, frame in enumerate(changes[name]):
            sheet.paste(frame.resize((135, 240)), (column * 138, row * 258 + 16))
    sheet.save(out / "mixes.png")
    print(f"{len(names)} mixing changes checked")
    return failures


def differs(first, second):
    """The fraction of pixels whose channels differ by more than 12 in total."""
    red, green, blue = ImageChops.difference(first, second).split()
    total = ImageChops.add(ImageChops.add(red, green), blue)
    return sum(total.histogram()[13:]) / (first.width * first.height)


def check_effects(images, effects, out):
    """Every effect must change the picture, look like no other, and every setting it claims must
    change it."""
    original = images.pop("effects")[0][1]

    def pictures(name, variant):
        return [images.pop(f"effect|{name}|{variant}|{moment}")[0][1] for moment in range(3)]

    failures, plains = [], {}
    for name, effect in effects.items():
        plain = pictures(name, "plain")
        plains[name] = plain
        if max(differs(original, picture) for picture in plain) < 0.005:
            failures.append(f"{name} does not change the picture")
        for variant in effect["variants"]:
            if variant == "plain":
                continue
            changed = pictures(name, variant)
            if max(differs(a, b) for a, b in zip(plain, changed)) < 0.005:
                failures.append(f"{name}: the {variant} setting changes nothing")

    names = list(plains)
    closest = []
    for index, first in enumerate(names):
        for second in names[index + 1:]:
            apart = 0.0
            for a, b in zip(plains[first], plains[second]):
                apart = max(apart, differs(a, b))
                if apart >= 0.2:
                    break
            if apart < 0.05:
                failures.append(f"{first} and {second} look the same")
            elif apart < 0.2:
                closest.append(f"{first}/{second} {apart:.2f}")
    print(f"{len(names)} effects. Closest pairs: {', '.join(closest) or 'none under 0.2'}")

    # Contact sheets to look over: every effect as first added, at two moments.
    per_page, columns = 20, 5
    for page in range(0, len(names), per_page):
        part = names[page:page + per_page]
        rows = (len(part) + columns - 1) // columns
        sheet = Image.new("RGB", (columns * 282, rows * 256), (40, 40, 40))
        draw = ImageDraw.Draw(sheet)
        for index, name in enumerate(part):
            x, y = (index % columns) * 282, (index // columns) * 256
            draw.text((x + 4, y + 3), name, fill=(255, 255, 0))
            for column, moment in enumerate((0, 2)):
                sheet.paste(plains[name][moment].resize((135, 240)), (x + column * 137, y + 16))
        sheet.save(out / f"effects-{page // per_page + 1}.png")
    return failures


if __name__ == "__main__":
    main()
