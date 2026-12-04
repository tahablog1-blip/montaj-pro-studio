#!/usr/bin/env python3
"""Writes docs/design/mockup.html: a self-contained preview of the design as implemented in Compose."""
import base64
import io
import pathlib

from PIL import Image

root = pathlib.Path(__file__).resolve().parent.parent
res = root / "core-ui/src/main/res"


def b64(data: bytes) -> str:
    return base64.b64encode(data).decode()


fonts = "".join(
    "@font-face{font-family:Cairo;font-weight:%d;src:url(data:font/ttf;base64,%s)}"
    % (weight, b64((res / f"font/cairo_{name}.ttf").read_bytes()))
    for name, weight in (("regular", 400), ("medium", 500), ("semibold", 600), ("bold", 700))
)
logo_image = Image.open(res / "drawable-nodpi/logo_symbol.png")
logo_image.thumbnail((128, 128))
buffer = io.BytesIO()
logo_image.save(buffer, "PNG", optimize=True)
LOGO = "data:image/png;base64," + b64(buffer.getvalue())

PATHS = {
    "gear": '<circle cx="12" cy="12" r="3"/><path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M18.4 5.6l-2.1 2.1M7.7 16.3l-2.1 2.1"/>',
    "plus": '<path d="M12 5v14M5 12h14"/>',
    "back": '<path d="M5 12h14M13 6l6 6-6 6"/>',
    "close": '<path d="M6 6l12 12M18 6L6 18"/>',
    "more": '<circle cx="12" cy="5" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="12" cy="19" r="1"/>',
    "import": '<path d="M12 4v10M8 10l4 4 4-4M5 19h14"/>',
    "export": '<path d="M12 15V4M8 8l4-4 4 4M5 19h14"/>',
    "undo": '<path d="M9 7L5 11l4 4M5 11h9a5 5 0 010 10h-2"/>',
    "redo": '<path d="M15 7l4 4-4 4M19 11h-9a5 5 0 000 10h2"/>',
    "magnet": '<path d="M6 4v8a6 6 0 0012 0V4M6 8h4M14 8h4"/>',
    "ripple": '<path d="M3 12h4M10 8v8M14 5v14M18 9v6"/>',
    "play": '<path d="M8 5l11 7-11 7z"/>',
    "prev": '<path d="M16 6l-7 6 7 6zM7 6v12"/>',
    "next": '<path d="M8 6l7 6-7 6zM17 6v12"/>',
    "start": '<path d="M19 6l-6 6 6 6M12 6l-6 6 6 6"/>',
    "end": '<path d="M5 6l6 6-6 6M12 6l6 6-6 6"/>',
    "zoomin": '<circle cx="10" cy="10" r="6"/><path d="M15 15l5 5M7 10h6M10 7v6"/>',
    "zoomout": '<circle cx="10" cy="10" r="6"/><path d="M15 15l5 5M7 10h6"/>',
    "full": '<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/>',
    "video": '<rect x="3" y="6" width="13" height="12" rx="2"/><path d="M16 10l5-3v10l-5-3"/>',
    "text": '<path d="M5 6h14M12 6v13M9 19h6"/>',
    "music": '<path d="M9 18V6l10-2v12"/><circle cx="7" cy="18" r="2"/><circle cx="17" cy="16" r="2"/>',
    "sfx": '<path d="M4 10v4h3l5 4V6l-5 4zM16 9a4 4 0 010 6M18.5 7a7 7 0 010 10"/>',
    "mic": '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M6 11a6 6 0 0012 0M12 17v4"/>',
    "split": '<path d="M12 3v18M8 8l-4 4 4 4M16 8l4 4-4 4"/>',
    "aspect": '<rect x="4" y="5" width="16" height="14" rx="2"/><path d="M8 9h4M8 9v4"/>',
    "search": '<circle cx="11" cy="11" r="6"/><path d="M16 16l4 4"/>',
    "folder": '<path d="M3 7h7l2 2h9v10H3z"/>',
    "sort": '<path d="M7 5v14M4 16l3 3 3-3M14 7h7M14 12h5M14 17h3"/>',
    "check": '<path d="M5 12l5 5L19 7"/>',
}


def icon(name, size=22, color="currentColor"):
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" '
            f'stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{PATHS[name]}</svg>')


def button(name, label, cls="ib", size=22, color="currentColor"):
    return f'<button class="{cls}" aria-label="{label}">{icon(name, size, color)}</button>'


def phone(title, note, body):
    return (f'<figure><figcaption><b>{title}</b><span>{note}</span></figcaption>'
            f'<div class="phone">{body}</div></figure>')


def project(title, duration, date, hue):
    return (f'<div class="card row"><div class="thumb" style="--h:{hue}">{icon("video")}</div>'
            f'<div class="grow"><div class="t">{title}</div><div class="s"><bdi dir="ltr">{duration}</bdi></div>'
            f'<div class="m">{date}</div></div>{button("more", "خيارات المشروع")}</div>')


home = phone("الرئيسية", "إجراء رئيسي واحد، ثم المشاريع الأخيرة", f"""
<div class="pad">
 <div class="row"><img src="{LOGO}" alt="" width="44" height="36"><div class="grow">
   <div class="h">مونتاج برو</div><div class="m" dir="ltr" style="text-align:right">MONTAJ PRO STUDIO</div></div>
   {button("gear", "الإعدادات")}</div>
 <div class="new">{icon("plus", 32)}<div><div class="h">مشروع جديد</div><div class="s">اختر فيديوهاتك وصورك وابدأ المونتاج</div></div></div>
 <div class="row"><div class="grow h2">المشاريع الأخيرة</div><button class="link">{icon("import", 18)} استيراد مشروع</button></div>
 {project("إعلان مصدر الزيوت", "0:42", "3 ديسمبر، 9:15 م", 262)}
 {project("رحلة أبها", "3:08", "1 ديسمبر، 4:02 م", 205)}
 {project("افتتاح الفرع الجديد", "1:15", "28 نوفمبر، 11:30 ص", 320)}
</div>""")


def tile(duration, size, hue, order=None):
    mark = f'<span class="mark on">{order}</span>' if order else '<span class="mark"></span>'
    return (f'<div class="tile{" sel" if order else ""}" style="--h:{hue}">{mark}'
            f'<span class="peek">{icon("full", 18)}</span>'
            f'<span class="info" dir="ltr">{duration} · {size}<br>1080×1920</span></div>')


picker = phone("اختيار الوسائط", "ترقيم الاختيار يتبع ترتيب الضغط", f"""
<div class="row bar">{button("close", "إغلاق")}<div class="h2">مشروع جديد</div></div>
<div class="tabs"><span class="on">فيديو</span><span>صور</span><span>الملفات</span></div>
<div class="pad tight">
 <div class="field">{icon("search", 18)} ابحث بالاسم</div>
 <div class="row"><button class="link grow start">{icon("folder", 18)} كل الألبومات</button><button class="link">{icon("sort", 18)} الأحدث</button></div>
 <div class="grid">
  {tile("0:12", "18 MB", 262, 1)}{tile("0:08", "11 MB", 205, 2)}{tile("0:31", "52 MB", 320)}
  {tile("0:05", "7 MB", 180, 3)}{tile("1:02", "96 MB", 230)}{tile("0:19", "24 MB", 290)}
  {tile("0:44", "61 MB", 200)}{tile("0:09", "13 MB", 340)}{tile("0:27", "35 MB", 250)}
 </div>
</div>
<div class="bottom row"><div class="grow">المحدد: 3</div><button class="primary">{icon("check", 20)} إضافة</button></div>""")

TOP = f"""<div class="row bar">{button("back", "رجوع")}<div class="grow"><div class="t">إعلان مصدر الزيوت</div><div class="m">محفوظ</div></div>
<button class="link" dir="ltr">1080p</button><button class="primary">{icon("export", 20)} تصدير</button></div>"""

SUBBAR = f"""<div class="row sub">{button("undo", "تراجع")}{button("redo", "إعادة")}<span class="grow"></span>
{button("magnet", "الالتصاق المغناطيسي", color="#A78BFA")}{button("ripple", "التحرير المتموّج", color="#A5A3B5")}{button("gear", "إعدادات المشروع")}</div>"""


def stage(caption="أهلاً بكم في مصدر الزيوت"):
    return f"""<div class="stage"><div class="frame"><i></i><b>{caption}</b></div>
<span class="time" dir="ltr">00:04.2 / 00:18.0</span><span class="fs">{icon("full", 22, "#fff")}</span></div>"""


def clip(cls, left, width, label, selected=False):
    handles = '<i class="hl"></i><i class="hr"></i>' if selected else ""
    return (f'<div class="clip {cls}{" sel" if selected else ""}" style="left:{left}px;width:{width}px">'
            f'<span>{label}</span>{handles}</div>')


wave = '<span class="wave"></span>'
timeline = f"""<div class="timeline" dir="ltr">
 <div class="ruler"><span style="left:62px">0:02</span><span style="left:190px">0:04</span><span style="left:318px">0:06</span></div>
 <div class="lane">{clip("v", 0, 128, "<b style=margin-left:40px>00:03.0</b>")}{clip("v", 129, 150, "00:05.4", True)}{clip("v", 280, 170, "00:09.6")}<em>{icon("video", 20)}</em></div>
 <div class="lane">{clip("x", 150, 120, "أهلاً بكم في مصدر الزيوت")}<em>{icon("text", 20)}</em></div>
 <div class="lane">{clip("a", 0, 450, wave)}<em>{icon("music", 20)}</em></div>
 <div class="playhead"></div>
</div>"""


def tool(name, label):
    return f'<button class="tool">{icon(name)}<span>{label}</span></button>'


TRANSPORT = f"""<div class="row transport" dir="ltr">{button("start", "إلى البداية")}{button("prev", "الإطار السابق")}
{button("play", "تشغيل", color="#A78BFA")}{button("next", "الإطار التالي")}{button("end", "إلى النهاية")}
{button("zoomout", "تصغير")}{button("zoomin", "تكبير")}</div>"""

editor = phone("المحرر", "رأس التشغيل ثابت في المنتصف، والزمن من اليسار لليمين", f"""
{TOP}{SUBBAR}{stage()}{TRANSPORT}{timeline}
<div class="toolbar">{tool("close", "إلغاء التحديد")}{tool("split", "تقسيم")}{tool("back", "قص البداية")}{tool("back", "قص النهاية")}{tool("close", "حذف")}{tool("plus", "نسخ")}</div>""")

swatches = "".join(f'<i style="background:{c}"></i>' for c in ("#fff", "#000", "#FBBF24", "#3AA8FF", "#A78BFA", "#FF6B7A", "#3DD9A0"))
text_panel = phone("لوحة النص", "المعاينة تبقى ظاهرة أثناء الكتابة", f"""
{TOP}{stage()}
<div class="panel">
 <div class="row"><div class="grow h2">نص جديد</div>{button("close", "إغلاق")}</div>
 <label class="input"><small>النص</small>أهلاً بكم في مصدر الزيوت</label>
 <button class="primary wide">{icon("plus", 20)} إضافة إلى الفيديو</button>
 <div class="m">الخط</div>
 <div class="chips"><span class="on">Cairo</span><span>Tajawal</span><span>Amiri</span><span>Reem Kufi</span></div>
 <div class="chips"><span>البداية</span><span class="on">الوسط</span><span>النهاية</span></div>
 <div class="m">لون النص</div><div class="swatches">{swatches}</div>
</div>""")


def section(title, chips, selected=0):
    body = "".join(f'<span class="{"on" if i == selected else ""}">{c}</span>' for i, c in enumerate(chips))
    return f'<div class="m">{title}</div><div class="chips">{body}</div>'


export = phone("التصدير", "الحجم المتوقع ظاهر قبل البدء", f"""
<div class="row bar">{button("back", "رجوع")}<div class="h">تصدير الفيديو</div></div>
<div class="pad tight scroll">
 {section("إعدادات المنصات", ["TikTok", "YouTube", "YouTube Shorts", "Reels"])}
 {section("نسبة الأبعاد", ["كما في المشروع", "9:16", "16:9", "1:1"])}
 {section("الدقة", ["1080p", "480p", "720p", "1440p", "4K"])}
 {section("معدل الإطارات", ["30", "24", "25", "50", "60"])}
 {section("الترميز", ["H.264", "H.265"])}
 {section("الجودة", ["متوازنة", "اقتصادية", "عالية"])}
</div>
<div class="bottom"><div class="t" dir="ltr">MP4 · 1080×1920 · 0:18 · ≈ 18 MB</div>
<div class="m">مجاني بالكامل، بدون علامة مائية.</div><button class="primary wide">{icon("export", 20)} ابدأ التصدير</button></div>""")


def box(title, inner):
    return f'<div class="card"><div class="h2">{title}</div>{inner}</div>'


settings = phone("الإعدادات", "لا يظهر إلا ما يعمل فعلاً", f"""
<div class="row bar">{button("back", "رجوع")}<div class="h">الإعدادات</div></div>
<div class="pad tight">
 {box("اللغة", '<div class="chips"><span class="on">لغة الجهاز</span><span>العربية</span><span>English</span></div>')}
 {box("جودة المعاينة", '<div class="chips"><span>أداء</span><span class="on">متوازنة</span><span>عالية</span></div><div class="m">تؤثر على المعاينة فقط، لا على الفيديو المصدَّر.</div>')}
 {box("التحرير", '<div class="row"><span class="grow">التحرير المتموّج</span><i class="switch"></i></div><div class="row"><span class="grow">الالتصاق المغناطيسي</span><i class="switch on"></i></div>')}
 {box("التخزين", '<div class="m">الملفات المؤقتة: <bdi dir="ltr">24 MB</bdi></div><button class="link">مسح الملفات المؤقتة</button>')}
 {box("حول التطبيق", '<div class="row"><span class="grow">سياسة الخصوصية</span></div><div class="row"><span class="grow">التراخيص</span></div>')}
</div>""")

colors = [
    ("الخلفية", "#0F0F12"), ("السطح", "#17171C"), ("سطح أعلى", "#202029"), ("الحدود", "#30303C"),
    ("النص", "#F4F3F8"), ("نص ثانوي", "#A5A3B5"), ("بنفسجي", "#7C3AED"), ("بنفسجي فاتح", "#A78BFA"),
    ("أزرق", "#3AA8FF"), ("خطر", "#FF6B7A"), ("تحذير", "#FBBF24"), ("نجاح", "#3DD9A0"),
    ("مسار الفيديو", "#3B2A6B"), ("مسار النص", "#6E2A66"), ("مسار الموسيقى", "#16466E"),
    ("مسار المؤثرات", "#12544F"), ("مسار الصوت", "#4A4318"),
]
system = "".join(f'<div class="chipc"><i style="background:{c}"></i><span>{n}<br><bdi dir="ltr">{c}</bdi></span></div>' for n, c in colors)

CSS = """
*{box-sizing:border-box;margin:0;padding:0}
body{background:#08080a;color:#F4F3F8;font-family:Cairo,sans-serif;padding:24px;line-height:1.5}
h1{font-size:24px}header p{color:#A5A3B5;max-width:760px}
.system{display:flex;flex-wrap:wrap;gap:10px;margin:18px 0 8px}
.chipc{display:flex;gap:8px;align-items:center;background:#17171C;border-radius:12px;padding:8px 10px;font-size:12px;min-width:150px}
.chipc i{width:30px;height:30px;border-radius:8px;border:1px solid #30303C}
.scale{color:#A5A3B5;font-size:13px;margin-bottom:20px}
main{display:flex;flex-wrap:wrap;gap:28px;align-items:flex-start}
figcaption{margin-bottom:8px;max-width:390px}figcaption span{display:block;color:#A5A3B5;font-size:12px}
.phone{width:390px;height:844px;background:#0F0F12;border:1px solid #30303C;border-radius:28px;overflow:hidden;display:flex;flex-direction:column;position:relative}
button{font-family:inherit;color:inherit;background:none;border:0;cursor:pointer}
button:focus-visible{outline:2px solid #A78BFA;outline-offset:2px}
.pad{padding:16px;display:flex;flex-direction:column;gap:12px}.pad.tight{padding:10px 12px;gap:8px}.scroll{overflow:hidden;flex:1}
.row{display:flex;align-items:center;gap:8px}.grow{flex:1;min-width:0}
.bar{padding:6px 8px;min-height:60px}.sub{padding:0 8px}
.h{font-size:20px;font-weight:700;line-height:1.4}.h2{font-size:15px;font-weight:600}.t{font-size:14px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.s{font-size:12px}.m{font-size:11px;color:#A5A3B5;font-weight:500}
.ib{width:48px;height:48px;display:grid;place-items:center;border-radius:24px;flex:none}
.link{min-height:48px;color:#A78BFA;display:inline-flex;gap:4px;align-items:center;font-size:14px;font-weight:600;padding:0 8px}.start{justify-content:flex-start}
.primary{min-height:48px;display:inline-flex;gap:8px;align-items:center;justify-content:center;background:linear-gradient(270deg,#7C3AED,#2F6FED);color:#fff;border-radius:12px;padding:0 16px;font-weight:600;font-size:14px}
.wide{width:100%;flex:none}
.new{display:flex;gap:16px;align-items:center;min-height:104px;padding:24px;border-radius:16px;background:linear-gradient(270deg,#7C3AED,#2F6FED)}
.card{background:#17171C;border-radius:16px;padding:10px;display:flex;flex-direction:column;gap:6px}.card.row{flex-direction:row;align-items:center;gap:12px;padding:8px}
.thumb{width:88px;height:64px;border-radius:12px;display:grid;place-items:center;background:linear-gradient(135deg,hsl(var(--h) 45% 30%),hsl(var(--h) 40% 14%))}
.tabs{display:flex;border-bottom:1px solid #30303C}.tabs span{flex:1;text-align:center;padding:12px;font-size:14px;color:#A5A3B5}.tabs .on{color:#A78BFA;border-bottom:3px solid #A78BFA}
.field,.input{border:1px solid #30303C;border-radius:8px;padding:12px;display:flex;gap:8px;color:#A5A3B5;font-size:14px}
.input{color:#F4F3F8;flex-direction:column;gap:0;border-color:#A78BFA}.input small{color:#A78BFA;font-size:11px}
.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:4px}
.tile{aspect-ratio:1;border-radius:8px;position:relative;overflow:hidden;background:linear-gradient(160deg,hsl(var(--h) 45% 34%),hsl(var(--h) 38% 12%))}
.tile.sel{border:3px solid #A78BFA}
.mark{position:absolute;top:6px;right:6px;width:24px;height:24px;border-radius:50%;border:1.5px solid #fff;background:#0008;display:grid;place-items:center;font-size:12px}.mark.on{background:#7C3AED}
.peek{position:absolute;top:8px;left:8px}
.info{position:absolute;bottom:0;left:0;right:0;background:#000b;font-size:10px;padding:2px 6px;line-height:1.5;text-align:right}
.bottom{margin-top:auto;background:#17171C;padding:12px;display:flex;flex-direction:column;gap:4px}.bottom.row{flex-direction:row;align-items:center}
.stage{flex:1;background:#000;position:relative;min-height:0;display:flex;justify-content:center}
.frame{height:100%;aspect-ratio:9/16;position:relative;background:linear-gradient(180deg,#1b3a5c,#4a2d6e 60%,#16121f);display:grid;place-items:center;text-align:center;overflow:hidden}
.frame i{position:absolute;width:140%;height:34%;bottom:-8%;background:#0c0a12;border-radius:50% 50% 0 0}
.frame b{font-size:13px;text-shadow:0 2px 4px #000;position:relative;padding:0 6px}
.time{position:absolute;bottom:8px;left:8px;background:#0009;border-radius:6px;padding:2px 8px;font-size:12px}.fs{position:absolute;bottom:12px;right:12px}
.transport{justify-content:space-evenly;gap:0}
.timeline{height:182px;flex:none;position:relative;overflow:hidden}
.ruler{height:24px;position:relative;font-size:10px;color:#A5A3B5}.ruler span{position:absolute}
.lane{height:52px;position:relative}
.lane em{position:absolute;left:0;top:2px;bottom:2px;width:44px;background:#0F0F12e0;display:grid;place-items:center}
.clip{position:absolute;top:2px;bottom:2px;border-radius:8px;font-size:11px;overflow:hidden;display:flex;align-items:flex-end;padding:2px 6px;white-space:nowrap}
.clip.v{background:repeating-linear-gradient(90deg,#3B2A6B 0 46px,#2c1f52 46px 48px);padding-right:6px}
.clip.x{background:#6E2A66;align-items:center;direction:rtl;padding:0 6px}.clip.a{background:#16466E;padding:0;align-items:stretch}.clip.a>span{flex:1;display:flex;align-items:center}
.clip.sel{border:2px solid #A78BFA;overflow:visible;z-index:2;padding-left:14px}
.hl,.hr{position:absolute;top:-2px;bottom:-2px;width:12px;background:#A78BFA;border-radius:4px}.hl{left:-12px}.hr{right:-12px}
.wave{width:100%;height:36px;background:repeating-linear-gradient(90deg,#ffffff8c 0 2px,transparent 2px 5px);-webkit-mask:linear-gradient(transparent 20%,#000 20% 80%,transparent 80%)}
.playhead{position:absolute;top:0;bottom:0;left:50%;width:2px;margin-left:-1px;background:#fff;z-index:3}.playhead:before{content:"";position:absolute;top:0;left:-4px;width:10px;height:10px;border-radius:50%;background:#fff}
.toolbar{display:flex;background:#17171C;overflow:hidden;flex:none}
.tool{min-width:68px;height:56px;display:flex;flex-direction:column;align-items:center;justify-content:center;font-size:11px;font-weight:500;white-space:nowrap;padding:0 6px}
.panel{height:430px;flex:none;padding:0 16px;display:flex;flex-direction:column;gap:8px;overflow:hidden}
.chips{display:flex;gap:8px;overflow:hidden;white-space:nowrap}.chips span{min-height:36px;display:inline-flex;align-items:center;padding:0 12px;border:1px solid #30303C;border-radius:8px;font-size:12px}.chips span.on{background:#7C3AED;border-color:#7C3AED}
.swatches{display:flex;gap:10px}.swatches i{width:34px;height:34px;border-radius:50%;border:2px solid #30303C}
.switch{width:44px;height:24px;border-radius:12px;background:#30303C;position:relative}.switch:after{content:"";position:absolute;top:3px;right:3px;width:18px;height:18px;border-radius:50%;background:#fff}
.switch.on{background:#7C3AED}.switch.on:after{right:auto;left:3px}
@media (prefers-reduced-motion:reduce){*{transition:none!important}}
"""

page = f"""<!doctype html>
<html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>مونتاج برو — معاينة التصميم</title><style>{fonts}{CSS}</style></head><body>
<header><h1>مونتاج برو — نظام التصميم والشاشات</h1>
<p>معاينة تصميم مبنية على قيم كود Compose، وليست لقطات من التطبيق. الصور داخل الإطارات أشكال توضيحية، وأسماء المشاريع أمثلة. الأيقونات هنا تقريبية.</p></header>
<div class="system">{system}</div>
<div class="scale">الخط: Cairo (400 / 500 / 600 / 700) · المسافات: 4 / 8 / 12 / 16 / 24 · الزوايا: 6 / 8 / 12 / 16 / 24 · اللمس ≥ <bdi dir="ltr">48dp</bdi> · الحركة 200ms</div>
<main>{home}{picker}{editor}{text_panel}{export}{settings}</main></body></html>"""

(root / "docs/design/mockup.html").write_text(page, encoding="utf-8")
print("docs/design/mockup.html", len(page) // 1024, "KB")
