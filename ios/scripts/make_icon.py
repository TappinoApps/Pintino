#!/usr/bin/env python3
"""Renders the Android launcher icon (adaptive icon: background color + vector foreground) as the
1024×1024 iOS app icon, via an SVG, rsvg-convert (librsvg2-bin) and ImageMagick: python3 ios/scripts/make_icon.py"""
import pathlib
import subprocess
import tempfile
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
OUT = ROOT / "ios/Resources/AppIcon.png"
A = "{http://schemas.android.com/apk/res/android}"


def color(value):
    value = value.lstrip("#")
    if len(value) == 8:
        return f"#{value[2:]}", int(value[:2], 16) / 255
    return f"#{value}", 1.0


def main():
    background = next(c.text for c in ET.parse(RES / "values/themes.xml").getroot().iter("color") if c.get("name") == "icon_background")
    vector = ET.parse(RES / "drawable/ic_launcher_foreground.xml").getroot()
    size = float(vector.get(A + "viewportWidth"))
    # Android shows about the middle two thirds of an adaptive icon; iOS shows the whole square.
    crop = size * 0.74
    offset = (size - crop) / 2
    parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="{offset} {offset} {crop} {crop}">',
             f'<rect x="0" y="0" width="{size}" height="{size}" fill="{background}"/>']
    for path in vector.iter("path"):
        attrs = [f'd="{" ".join(path.get(A + "pathData").split())}"']
        fill = path.get(A + "fillColor")
        if fill:
            c, a = color(fill)
            attrs.append(f'fill="{c}" fill-opacity="{a}"')
        else:
            attrs.append('fill="none"')
        stroke = path.get(A + "strokeColor")
        if stroke:
            c, a = color(stroke)
            attrs.append(f'stroke="{c}" stroke-opacity="{a}" stroke-width="{path.get(A + "strokeWidth", "1")}"')
            attrs.append(f'stroke-linecap="{path.get(A + "strokeLineCap", "butt")}" stroke-linejoin="{path.get(A + "strokeLineJoin", "miter")}"')
        parts.append(f'<path {" ".join(attrs)}/>')
    parts.append("</svg>")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile("w", suffix=".svg", delete=False) as f:
        f.write("\n".join(parts))
    # rsvg draws smooth arcs; ImageMagick's own SVG renderer turns them into polygons.
    subprocess.run(["rsvg-convert", "-w", "1024", "-h", "1024", "-o", str(OUT) + ".tmp.png", f.name], check=True)
    subprocess.run(["convert", str(OUT) + ".tmp.png", "-alpha", "off", "-depth", "8", str(OUT)], check=True)
    pathlib.Path(str(OUT) + ".tmp.png").unlink()
    print(OUT)


if __name__ == "__main__":
    main()
