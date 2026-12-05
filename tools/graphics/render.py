#!/usr/bin/env python3
"""Draws the scenes written by Dump.kt with an HTML canvas in headless Chrome, as contact sheets.

This is a look at composition and spacing only: the app draws the same scenes with Android's
canvas, which this does not test.
"""
import base64
import io
import json
import pathlib
import sys

from PIL import Image, ImageDraw, ImageFont
from playwright.sync_api import sync_playwright

JS = r"""
async function ready(fonts) {
  for (const [weight, data] of fonts) {
    const f = new FontFace('Cairo', 'url(data:font/ttf;base64,' + data + ')', {weight});
    await f.load(); document.fonts.add(f);
  }
}
const css = c => `rgba(${c[0]},${c[1]},${c[2]},${c[3]})`;
function path(g, s) {
  g.beginPath();
  if (s.t === 'rect') { const [x,y,w,h] = s.b; if (w > 0 && h > 0) g.roundRect(x, y, w, h, Math.min(s.r, w/2, h/2)); }
  else if (s.t === 'oval') { const [x,y,w,h] = s.b; g.ellipse(x+w/2, y+h/2, Math.abs(w/2), Math.abs(h/2), 0, 0, Math.PI*2); }
  else if (s.t === 'poly') { const p = s.p; g.moveTo(p[0], p[1]); for (let i = 2; i < p.length; i += 2) g.lineTo(p[i], p[i+1]); g.closePath(); }
  else if (s.t === 'line') { const p = s.p; g.moveTo(p[0], p[1]); for (let i = 2; i < p.length; i += 2) g.lineTo(p[i], p[i+1]); }
  else if (s.t === 'cutout') {
    g.rect(...s.b);
    // The app cuts each hole out in turn; here overlapping holes would fill back in.
    for (const [x,y,w,h] of s.holes) { g.moveTo(x+w, y+h/2); g.ellipse(x+w/2, y+h/2, w/2, h/2, 0, 0, Math.PI*2); }
  }
  else { const [x,y,w,h] = s.b; g.ellipse(x+w/2, y+h/2, w/2, h/2, 0, s.a*Math.PI/180, (s.a+s.s)*Math.PI/180); }
}
function paint(g, f) {
  if (f.t === 'solid') return css(f.c);
  let gr;
  if (f.t === 'linear') gr = g.createLinearGradient(...f.p);
  else gr = g.createRadialGradient(f.p[0], f.p[1], 0, f.p[0], f.p[1], Math.max(f.p[2], 1));
  f.c.forEach((c, i) => gr.addColorStop(f.c.length === 1 ? 0 : i / (f.c.length - 1), css(c)));
  return gr;
}
function setShadow(g, s, unit) {
  if (!s) { g.shadowColor = 'transparent'; g.shadowBlur = 0; g.shadowOffsetX = 0; g.shadowOffsetY = 0; return; }
  g.shadowColor = css(s.c); g.shadowBlur = s.blur * unit; g.shadowOffsetX = s.dx * unit; g.shadowOffsetY = s.dy * unit;
}
function draw(g, n, unit) {
  if (n.n === 'shape') {
    path(g, n.shape);
    const open = n.shape.t === 'arc' || n.shape.t === 'line';
    if (n.fill && !open) { setShadow(g, n.shadow, unit); g.fillStyle = paint(g, n.fill); g.fill(n.shape.t === 'cutout' ? 'evenodd' : 'nonzero'); }
    if (n.stroke) {
      setShadow(g, n.fill && !open ? null : n.shadow, unit); g.strokeStyle = css(n.stroke.c); g.lineWidth = n.stroke.w;
      g.lineCap = n.stroke.round ? 'round' : 'butt'; g.lineJoin = n.stroke.round ? 'round' : 'miter';
      g.setLineDash(n.stroke.dash > 0 && n.stroke.gap > 0 ? [n.stroke.dash, n.stroke.gap] : []);
      g.lineDashOffset = n.stroke.phase;
      g.stroke(); g.setLineDash([]);
    }
    setShadow(g, null, unit);
  } else if (n.n === 'text') {
    let size = n.size;
    g.font = `${n.bold ? 700 : 400} ${size}px Cairo`;
    const wide = g.measureText(n.text).width;
    if (wide > n.max) { size *= n.max / wide; g.font = `${n.bold ? 700 : 400} ${size}px Cairo`; }
    g.textAlign = n.anchor.toLowerCase(); g.textBaseline = 'middle'; g.direction = /[؀-ۿ]/.test(n.text) ? 'rtl' : 'ltr';
    if (n.stroke) { g.lineJoin = 'round'; g.strokeStyle = css(n.stroke.c); g.lineWidth = n.stroke.w * 2; g.strokeText(n.text, n.x, n.y); }
    setShadow(g, n.shadow, unit); g.fillStyle = paint(g, n.fill); g.fillText(n.text, n.x, n.y); setShadow(g, null, unit);
  } else if (n.n === 'group') {
    const body = target => {
      target.save();
      target.translate(n.dx, n.dy); target.translate(n.px, n.py); target.rotate(n.rotate*Math.PI/180);
      target.transform(1, 0, n.skew, 1, 0, 0); target.scale(n.sx, n.sy); target.translate(-n.px, -n.py);
      if (n.clip) { path(target, n.clip); target.clip(); }
      for (const c of n.children) draw(target, c, unit);
      target.restore();
    };
    if (n.alpha >= 0.999 && !n.sweep) { body(g); return; }
    const layer = new OffscreenCanvas(g.canvas.width, g.canvas.height);
    const l = layer.getContext('2d'); l.setTransform(g.getTransform()); body(l);
    if (n.sweep) {
      const s = n.sweep, H = g.canvas.height / unit;
      l.save(); l.globalCompositeOperation = 'source-atop';
      const lean = H * s.slant;
      const gr = l.createLinearGradient(s.x - s.w/2, 0, s.x + s.w/2, 0);
      const clear = [s.c[0], s.c[1], s.c[2], 0];
      gr.addColorStop(0, css(clear)); gr.addColorStop(0.5, css(s.c)); gr.addColorStop(1, css(clear));
      l.transform(1, 0, -s.slant, 1, s.slant * H / 2, 0);
      l.fillStyle = gr; l.fillRect(s.x - s.w/2, -H, s.w, H * 3); l.restore();
    }
    g.save(); g.setTransform(1,0,0,1,0,0); g.globalAlpha *= n.alpha; g.drawImage(layer, 0, 0); g.restore();
  }
}
function render(scene, width, height) {
  const canvas = document.createElement('canvas'); canvas.width = width; canvas.height = height;
  const g = canvas.getContext('2d');
  const sky = g.createLinearGradient(0, 0, width, height);
  sky.addColorStop(0, '#31465c'); sky.addColorStop(0.5, '#4d6b55'); sky.addColorStop(1, '#26303a');
  g.fillStyle = sky; g.fillRect(0, 0, width, height);
  g.fillStyle = 'rgba(255,255,255,0.08)';
  for (let x = 0; x < width; x += width / 8) g.fillRect(x, 0, width / 16, height);
  const unit = Math.min(width, height) / 1000;
  g.scale(unit, unit);
  for (const n of scene.nodes) draw(g, n, unit);
  return canvas.toDataURL('image/png').split(',')[1];
}
"""


def main() -> None:
    scenes = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
    output = pathlib.Path(sys.argv[2])
    width, height, columns = int(sys.argv[3]), int(sys.argv[4]), int(sys.argv[5])
    fonts_dir = pathlib.Path(sys.argv[6])
    fonts = [
        (weight, base64.b64encode((fonts_dir / name).read_bytes()).decode())
        for weight, name in (("400", "cairo_regular.ttf"), ("700", "cairo_bold.ttf"))
    ]
    label = 22
    rows = (len(scenes) + columns - 1) // columns
    sheet = Image.new("RGB", (columns * (width + 6), rows * (height + label + 6)), (12, 12, 14))
    pen = ImageDraw.Draw(sheet)
    font = ImageFont.load_default()
    with sync_playwright() as play:
        browser = play.chromium.launch()
        page = browser.new_page()
        page.set_content("<html><body></body></html>")
        page.add_script_tag(content=JS)
        page.evaluate("fonts => ready(fonts)", fonts)
        for i, scene in enumerate(scenes):
            data = page.evaluate("([s,w,h]) => render(s,w,h)", [scene, width, height])
            picture = Image.open(io.BytesIO(base64.b64decode(data))).convert("RGB")
            x, y = (i % columns) * (width + 6), (i // columns) * (height + label + 6)
            sheet.paste(picture, (x, y + label))
            pen.text((x + 4, y + 5), scene["id"], fill=(230, 230, 230), font=font)
        browser.close()
    output.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(output)
    print(output, sheet.size)


if __name__ == "__main__":
    main()
