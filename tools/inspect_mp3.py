#!/usr/bin/env python3
"""Diagnostic: what a few recitation files say about their own length, frame by frame."""
import subprocess, tempfile, pathlib, urllib.request

IDS = {"ar.alafasy": 128, "ar.husary": 128, "ar.minshawi": 128, "ar.abdulbasitmurattal": 192,
       "ar.abdurrahmaansudais": 192, "ar.saoodshuraym": 64, "ar.mahermuaiqly": 128, "ar.ahmedajamy": 128,
       "ar.hudhaify": 128, "ar.muhammadayyoub": 128, "ar.muhammadjibreel": 128, "ar.shaatree": 128}
AYAT = [1, 262, 6222, 6223, 6225]
RATES1 = [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0]
RATES2 = [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0]
SR = {3: [44100, 48000, 32000], 2: [22050, 24000, 16000], 0: [11025, 12000, 8000]}

def header(b, i):
    if i + 4 > len(b) or b[i] != 0xFF or b[i + 1] & 0xE0 != 0xE0: return None
    version, layer = (b[i + 1] >> 3) & 3, (b[i + 1] >> 1) & 3
    rate, sr, pad = b[i + 2] >> 4, (b[i + 2] >> 2) & 3, (b[i + 2] >> 1) & 1
    if version == 1 or layer != 1 or rate in (0, 15) or sr == 3: return None
    kbps = (RATES1 if version == 3 else RATES2)[rate]
    hz = SR[version][sr]
    spf = 1152 if version == 3 else 576
    return dict(length=spf // 8 * kbps * 1000 // hz + pad, spf=spf, hz=hz, kbps=kbps,
                mono=(b[i + 3] >> 6) == 3, version=version)

def look(b):
    start = 0
    id3 = 0
    if b[:3] == b"ID3":
        id3 = (b[6] << 21 | b[7] << 14 | b[8] << 7 | b[9]) + 10
        start = id3
    frames, skipped, i, first = 0, 0, start, None
    info = "none"
    while i < len(b) - 4:
        h = header(b, i)
        if not h:
            if b[i:i + 3] == b"TAG": break
            i += 1; skipped += 1; continue
        if first is None:
            first = h
            side = (17 if h["mono"] else 32) if h["version"] == 3 else (9 if h["mono"] else 17)
            at = i + 4 + side
            tag = b[at:at + 4]
            if tag in (b"Xing", b"Info"):
                flags = int.from_bytes(b[at + 4:at + 8], "big")
                p = at + 8
                count = int.from_bytes(b[p:p + 4], "big") if flags & 1 else None
                p += 4 * bool(flags & 1) + 4 * bool(flags & 2) + 100 * bool(flags & 4) + 4 * bool(flags & 8)
                enc = b[p:p + 9]
                dp = b[p + 21:p + 24]
                n = int.from_bytes(dp, "big")
                info = f"{tag.decode()} frames={count} encoder={enc!r} delay={n >> 12} padding={n & 0xFFF}"
            elif b[i + 36:i + 40] == b"VBRI":
                info = "VBRI"
        frames += 1
        i += h["length"]
    return id3, first, frames, skipped, info

with tempfile.TemporaryDirectory() as work:
    for rid, rate in IDS.items():
        for n in AYAT:
            url = f"https://cdn.islamic.network/quran/audio/{rate}/{rid}/{n}.mp3"
            try:
                data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "MontajProStudio"}), timeout=60).read()
            except Exception as e:
                print(rid, n, "FAILED", e); continue
            path = pathlib.Path(work) / "a.mp3"
            path.write_bytes(data)
            decoded = subprocess.run(["ffmpeg", "-v", "error", "-nostdin", "-i", str(path), "-f", "s16le", "-ac", "1", "-"],
                                     capture_output=True).stdout
            id3, first, frames, skipped, info = look(data)
            hz = first["hz"]
            print(f"{rid} {n}: hz={hz} kbps={first['kbps']} id3={id3} frames={frames} junk={skipped} "
                  f"all_frames_ms={frames * first['spf'] * 1000 / hz:.1f} ffmpeg_ms={len(decoded) / 2 * 1000 / hz:.1f} {info}")
