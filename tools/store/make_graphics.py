#!/usr/bin/env python3
"""Génère les images de la fiche Play Store (et F-Droid) dans fastlane/.

- icône 512 × 512, tirée de l'icône de l'app (res/drawable) : une seule
  source pour le dessin ;
- bannière 1024 × 500 et captures 1080 × 1920 encadrées, par langue.

Les captures brutes de l'émulateur sont dans tools/store/captures/<langue>/ :
1.png l'écran d'accueil avec des widgets, 2.png le dialogue « Ajouter cette
valeur », 3.png l'accueil de l'app, 4.png la feuille « Ajouter un widget ».
Elles sont prises en mode démo de la barre d'état (heure, réseau et batterie
fixes), avec deux API publiques : Open-Meteo et Frankfurter. Le rendu passe
par Chrome sans fenêtre : CHROME=/chemin/vers/chrome pour un autre
emplacement.

Usage : python3 tools/store/make_graphics.py
"""
import html
import os
import pathlib
import shutil
import struct
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
CAPTURES = ROOT / "tools/store/captures"
METADATA = ROOT / "fastlane/metadata/android"
CHROME = os.environ.get("CHROME", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")
ANDROID = "{http://schemas.android.com/apk/res/android}"
FONT = "Roboto, -apple-system, 'Segoe UI', system-ui, sans-serif"

TEXTS = {
    "fr-FR": {
        "tagline": "N’importe quelle valeur JSON, sur votre écran d’accueil",
        "captions": [
            "Vos valeurs, sur l’écran d’accueil",
            "Touchez la valeur à afficher",
            "N’importe quelle API JSON",
            "Un widget en deux touches",
        ],
    },
    "en-US": {
        "tagline": "Any JSON value, right on your home screen",
        "captions": [
            "Your values, on your home screen",
            "Tap the value you want to show",
            "Works with any JSON API",
            "A widget in two taps",
        ],
    },
}


# Fiches qui reprennent celles d'une autre langue : le Play Store ne montre
# pas forcément la fiche fr-FR aux téléphones réglés en français du Canada.
ALIASES = {"fr-CA": "fr-FR"}
TEXTS.update({alias: TEXTS[source] for alias, source in ALIASES.items()})


def colors():
    """Couleurs nommées de l'icône (res/values/ic_launcher_colors.xml)."""
    tree = ET.parse(RES / "values/ic_launcher_colors.xml")
    return {c.get("name"): c.text.strip() for c in tree.getroot().iter("color")}


def icon_svg_paths():
    """Le premier plan de l'icône adaptative, traduit en tracés SVG."""
    named = colors()
    resolve = lambda v: named[v.split("/")[-1]] if v and v.startswith("@color/") else v
    paths = []
    for p in ET.parse(RES / "drawable/ic_launcher_foreground.xml").getroot().iter("path"):
        a = lambda k: p.get(ANDROID + k)
        if a("strokeColor"):
            paths.append(
                f'<path d="{a("pathData")}" fill="none" stroke="{resolve(a("strokeColor"))}" '
                f'stroke-width="{a("strokeWidth")}" stroke-linecap="{a("strokeLineCap") or "butt"}" '
                f'stroke-linejoin="{a("strokeLineJoin") or "miter"}"/>')
        else:
            paths.append(f'<path d="{a("pathData")}" fill="{resolve(a("fillColor"))}"/>')
    return "".join(paths)


def render(page: str, out: pathlib.Path, width: int, height: int):
    with tempfile.TemporaryDirectory() as tmp:
        src = pathlib.Path(tmp) / "page.html"
        src.write_text(page, encoding="utf-8")
        args = [CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--no-first-run",
                f"--user-data-dir={tmp}/profile", f"--window-size={width},{height}",
                f"--screenshot={out}", src.as_uri()]
        subprocess.run(args, check=True, capture_output=True)
    w, h, depth, kind = struct.unpack(">IIBB", out.read_bytes()[16:26])
    assert (w, h) == (width, height), f"{out} : {w}×{h} au lieu de {width}×{height}"
    channels = {2: "RGB", 6: "RGBA"}.get(kind, f"type {kind}")
    print(f"{out.relative_to(ROOT)}  {w}×{h}  {channels} {depth} bits")
    return channels


def png_to_rgba(path: pathlib.Path):
    """Réécrit un PNG RGB 8 bits en RGBA opaque : le Play Store demande une
    icône PNG 32 bits, et Chrome n'écrit que du RGB quand tout est opaque."""
    data = path.read_bytes()
    chunks, pos = [], 8
    while pos < len(data):
        size, kind = struct.unpack(">I4s", data[pos:pos + 8])
        chunks.append((kind, data[pos + 8:pos + 8 + size]))
        pos += 12 + size
    width, height, depth, color = struct.unpack(">IIBB", chunks[0][1][:10])
    if color == 6:
        return
    assert (depth, color) == (8, 2), "seul le RGB 8 bits est converti"
    raw = zlib.decompress(b"".join(body for kind, body in chunks if kind == b"IDAT"))
    stride, bpp = width * 3, 3
    previous, out, i = bytearray(stride), bytearray(), 0
    for _ in range(height):
        kind, line = raw[i], bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            left = line[x - bpp] if x >= bpp else 0
            up = previous[x]
            corner = previous[x - bpp] if x >= bpp else 0
            if kind == 1:
                line[x] = (line[x] + left) & 0xFF
            elif kind == 2:
                line[x] = (line[x] + up) & 0xFF
            elif kind == 3:
                line[x] = (line[x] + (left + up) // 2) & 0xFF
            elif kind == 4:
                p = left + up - corner
                pa, pb, pc = abs(p - left), abs(p - up), abs(p - corner)
                pred = left if pa <= pb and pa <= pc else up if pb <= pc else corner
                line[x] = (line[x] + pred) & 0xFF
        previous = line
        out.append(0)
        for x in range(0, stride, 3):
            out += line[x:x + 3] + b"\xff"

    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                     + chunk(b"IDAT", zlib.compress(bytes(out), 9)) + chunk(b"IEND", b""))


def page(body: str, background: str) -> str:
    return (f'<!doctype html><meta charset="utf-8"><style>html,body{{margin:0;height:100%;'
            f'background:{background};font-family:{FONT};-webkit-font-smoothing:antialiased}}'
            f'svg{{display:block}}</style>{body}')


def main():
    for alias, source in ALIASES.items():
        texts = METADATA / alias
        shutil.rmtree(texts, ignore_errors=True)
        shutil.copytree(METADATA / source, texts, ignore=shutil.ignore_patterns("images"))
    bg = colors()["ic_launcher_background"]
    glyph = icon_svg_paths()

    # Icône du Play Store : carré plein, sans arrondi (le Play Store arrondit
    # lui-même), PNG 32 bits exigé.
    icon = page(f'<svg width="512" height="512" viewBox="18 18 72 72">'
                f'<rect x="18" y="18" width="72" height="72" fill="{bg}"/>{glyph}</svg>', bg)
    for locale in TEXTS:
        images = METADATA / locale / "images"
        images.mkdir(parents=True, exist_ok=True)
        if locale == next(iter(TEXTS)):
            first = images / "icon.png"
            render(icon, first, 512, 512)
            png_to_rgba(first)
            assert struct.unpack(">B", first.read_bytes()[25:26])[0] == 6
        else:
            shutil.copyfile(first, images / "icon.png")

    for locale, text in TEXTS.items():
        images = METADATA / locale / "images"

        # Bannière : sujet centré, car le Play Store peut en rogner les bords.
        banner = page(f"""
<div style="height:100%;display:flex;align-items:center;justify-content:center;gap:48px">
  <svg width="230" height="230" viewBox="24 24 60 60">{glyph}</svg>
  <div style="display:flex;flex-direction:column;gap:16px;max-width:560px">
    <div style="font-size:62px;font-weight:700;color:#FFFFFF;letter-spacing:-0.5px;white-space:nowrap">Easy JSON Widgets</div>
    <div style="font-size:30px;line-height:40px;color:#DCE6FF;text-wrap:balance">{html.escape(text["tagline"])}</div>
  </div>
</div>""", bg)
        assert render(banner, images / "featureGraphic.png", 1024, 500) == "RGB"

        shots = images / "phoneScreenshots"
        shutil.rmtree(shots, ignore_errors=True)
        shots.mkdir()
        for n, caption in enumerate(text["captions"], start=1):
            capture = CAPTURES / ALIASES.get(locale, locale) / f"{n}.png"
            frame = page(f"""
<div style="height:100%;display:flex;flex-direction:column;align-items:center">
  <div style="height:330px;width:920px;display:flex;align-items:center;justify-content:center;text-align:center;
              font-size:70px;line-height:84px;font-weight:700;color:#FFFFFF;letter-spacing:-0.5px;text-wrap:balance">{html.escape(caption)}</div>
  <img src="{capture.as_uri()}" style="height:1500px;border-radius:52px;
       box-shadow:0 24px 60px rgba(0,0,0,.35),0 0 0 3px rgba(255,255,255,.18)">
</div>""", bg)
            assert render(frame, shots / f"{n}.png", 1080, 1920) == "RGB"


if __name__ == "__main__":
    main()
