#!/usr/bin/env python3

"""All-platform app icon generator.

Input: one SVG. Output: iOS, desktop, Android, Compose, and Web icon assets.
Android adaptive icons require the SVG to contain `background` and `foreground` groups.
"""

from __future__ import annotations

import argparse
import copy
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
DEFAULT_SVG = REPO_ROOT / "branding/app-icon.svg"
DEFAULT_OUT = REPO_ROOT / "build/icon-output"
RASTERIZE_JS = SCRIPT_DIR / "rasterize.js"
VD_TOOL = SCRIPT_DIR / "node_modules" / ".bin" / "vd-tool"

SVG_NS = "http://www.w3.org/2000/svg"
ICO_SIZES = [(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)]
ICNS_SIZES = [(16, 16), (32, 32), (64, 64), (128, 128), (256, 256), (512, 512), (1024, 1024)]
ANDROID_DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}


def run(command: list[str], *, quiet: bool = False) -> None:
    result = subprocess.run(
        command,
        check=False,
        stdout=subprocess.DEVNULL if quiet else None,
        stderr=subprocess.STDOUT if quiet else None,
        text=True,
    )
    if result.returncode != 0:
        raise RuntimeError(f"command failed ({result.returncode}): {' '.join(command)}")


def find_by_id(root: ET.Element, element_id: str) -> ET.Element:
    for element in root.iter():
        if element.get("id") == element_id:
            return element
    raise RuntimeError(f"SVG element with id='{element_id}' not found")


def find_optional_by_id(root: ET.Element, element_id: str) -> ET.Element | None:
    for element in root.iter():
        if element.get("id") == element_id:
            return element
    return None


def read_view_box(root: ET.Element) -> tuple[float, float, float, float]:
    value = root.get("viewBox")
    if value:
        parts = [float(part) for part in value.replace(",", " ").split()]
        if len(parts) == 4:
            return parts[0], parts[1], parts[2], parts[3]
    width = float((root.get("width") or "1024").replace("px", ""))
    height = float((root.get("height") or "1024").replace("px", ""))
    return 0.0, 0.0, width, height


def format_number(value: float) -> str:
    return str(int(value)) if float(value).is_integer() else str(value)


def write_svg_subset(
    elements: list[ET.Element],
    output: Path,
    *,
    view_box: str,
) -> None:
    ET.register_namespace("", SVG_NS)
    root = ET.Element(
        f"{{{SVG_NS}}}svg",
        {"viewBox": view_box, "width": "108", "height": "108"},
    )
    for element in elements:
        root.append(copy.deepcopy(element))
    output.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(root).write(output, encoding="utf-8", xml_declaration=True)


def rasterize(svg: Path, output: Path, width: int) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    run(["node", str(RASTERIZE_JS), str(svg), str(output), str(width)])


def convert_to_vector(svg: Path, output: Path, work_dir: Path) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    work_dir.mkdir(parents=True, exist_ok=True)
    run(
        [
            str(VD_TOOL),
            "-c",
            "-in",
            str(svg),
            "-out",
            str(work_dir),
        ],
        quiet=True,
    )
    generated = work_dir / f"{svg.stem}.xml"
    if not generated.exists():
        raise RuntimeError(f"vd-tool did not produce {generated}")
    generated.replace(output)


def save_desktop(full: Image.Image, output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    full.resize((512, 512), Image.Resampling.LANCZOS).save(output_dir / "icon.png")
    full.save(output_dir / "icon.ico", sizes=ICO_SIZES)
    save_icns(full, output_dir / "icon.icns")


def save_web(full: Image.Image, output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    full.resize((512, 512), Image.Resampling.LANCZOS).save(output_dir / "favicon.png")


def save_icns(full: Image.Image, output: Path) -> None:
    iconutil = shutil.which("iconutil")
    if iconutil is None:
        full.save(output, sizes=ICNS_SIZES)
        return

    iconset = output.parent / "icon.iconset"
    if iconset.exists():
        shutil.rmtree(iconset)
    iconset.mkdir()
    sizes = {
        "icon_16x16.png": 16,
        "icon_16x16@2x.png": 32,
        "icon_32x32.png": 32,
        "icon_32x32@2x.png": 64,
        "icon_128x128.png": 128,
        "icon_128x128@2x.png": 256,
        "icon_256x256.png": 256,
        "icon_256x256@2x.png": 512,
        "icon_512x512.png": 512,
        "icon_512x512@2x.png": 1024,
    }
    for name, size in sizes.items():
        full.resize((size, size), Image.Resampling.LANCZOS).save(iconset / name)
    output.unlink(missing_ok=True)
    run([iconutil, "-c", "icns", str(iconset), "-o", str(output)])
    shutil.rmtree(iconset)


def save_android_mipmaps(full: Image.Image, output_dir: Path) -> None:
    full_bleed = Image.new("RGBA", full.size, (255, 255, 255, 255))
    full_bleed.alpha_composite(full)

    round_mask = Image.new("L", full.size, 0)
    ImageDraw.Draw(round_mask).ellipse(
        (0, 0, full.width - 1, full.height - 1),
        fill=255,
    )
    round_icon = full_bleed.copy()
    round_icon.putalpha(round_mask)

    for density, size in ANDROID_DENSITIES.items():
        directory = output_dir / f"mipmap-{density}"
        directory.mkdir(parents=True, exist_ok=True)
        full_bleed.resize((size, size), Image.Resampling.LANCZOS).save(
            directory / "ic_launcher.png",
        )
        round_icon.resize((size, size), Image.Resampling.LANCZOS).save(
            directory / "ic_launcher_round.png",
        )


def write_adaptive_xml(output_dir: Path, monochrome_drawable: str) -> None:
    drawable_dir = output_dir / "drawable"
    adaptive_dir = output_dir / "mipmap-anydpi-v26"
    drawable_dir.mkdir(parents=True, exist_ok=True)
    adaptive_dir.mkdir(parents=True, exist_ok=True)
    adaptive_icon = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="%s" />
</adaptive-icon>
""" % monochrome_drawable
    (adaptive_dir / "ic_launcher.xml").write_text(adaptive_icon)
    (adaptive_dir / "ic_launcher_round.xml").write_text(adaptive_icon)


def make_preview(full: Image.Image, output_dir: Path) -> None:
    preview = Image.new("RGBA", (960, 360), (245, 245, 245, 255))
    preview.alpha_composite(full.resize((300, 300), Image.Resampling.LANCZOS), (20, 30))
    android_dir = output_dir / "android" / "mipmap-xxxhdpi"
    for index, name in enumerate(("ic_launcher.png", "ic_launcher_round.png")):
        icon = Image.open(android_dir / name).convert("RGBA")
        preview.alpha_composite(icon, (360 + index * 220, 84))
    preview.save(output_dir / "preview.png")


def make_adaptive_preview(
    foreground_svg: Path,
    background_svg: Path,
    work_dir: Path,
    output_dir: Path,
) -> None:
    foreground_png = work_dir / "adaptive-foreground-1024.png"
    background_png = work_dir / "adaptive-background-1024.png"
    rasterize(foreground_svg, foreground_png, 1024)
    rasterize(background_svg, background_png, 1024)
    foreground = Image.open(foreground_png).convert("RGBA")
    background = Image.open(background_png).convert("RGBA")
    composite = background.copy()
    composite.alpha_composite(foreground)
    composite.save(output_dir / "adaptive-full-bleed-1024.png")

    panel = 220
    gap = 24
    margin = 24
    label_height = 34
    shapes = [
        ("Circle", lambda mask: ImageDraw.Draw(mask).ellipse((0, 0, panel - 1, panel - 1), fill=255)),
        ("Squircle", lambda mask: ImageDraw.Draw(mask).rounded_rectangle(
            (0, 0, panel - 1, panel - 1),
            radius=70,
            fill=255,
        )),
        ("Rounded square", lambda mask: ImageDraw.Draw(mask).rounded_rectangle(
            (0, 0, panel - 1, panel - 1),
            radius=40,
            fill=255,
        )),
        ("Square", lambda mask: ImageDraw.Draw(mask).rectangle(
            (0, 0, panel - 1, panel - 1),
            fill=255,
        )),
    ]
    preview = Image.new(
        "RGBA",
        (margin * 2 + panel * len(shapes) + gap * (len(shapes) - 1), margin * 2 + panel + label_height),
        (245, 245, 245, 255),
    )
    draw = ImageDraw.Draw(preview)
    font = ImageFont.load_default()
    icon = composite.resize((panel, panel), Image.Resampling.LANCZOS)
    for index, (label, draw_mask) in enumerate(shapes):
        x = margin + index * (panel + gap)
        mask = Image.new("L", (panel, panel), 0)
        draw_mask(mask)
        preview.paste(icon, (x, margin), mask)
        draw.text((x, margin + panel + 6), label, fill=(40, 40, 40, 255), font=font)
    preview.save(output_dir / "adaptive-preview.png")


def install_assets(out: Path) -> None:
    copies = [
        (
            out / "ios/app-icon-1024.png",
            REPO_ROOT / "iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png",
        ),
        (out / "desktop/icon.png", REPO_ROOT / "desktopApp/src/main/resources/icon.png"),
        (out / "desktop/icon.ico", REPO_ROOT / "desktopApp/src/main/resources/icon.ico"),
        (out / "desktop/icon.icns", REPO_ROOT / "desktopApp/src/main/resources/icon.icns"),
        (out / "web/favicon.png", REPO_ROOT / "web/app/src/wasmJsMain/resources/favicon.png"),
        (
            out / "compose/app_icon.xml",
            REPO_ROOT / "core/designsystem/src/commonMain/composeResources/drawable/app_icon.xml",
        ),
    ]
    for density in ANDROID_DENSITIES:
        for name in ("ic_launcher.png", "ic_launcher_round.png"):
            copies.append(
                (
                    out / "android" / f"mipmap-{density}" / name,
                    REPO_ROOT / "androidApp/src/main/res" / f"mipmap-{density}" / name,
                ),
            )
    # The launcher foreground historically lives in drawable-v24. Keep updating that
    # resource when present so the unqualified drawable does not lose to the v24 override.
    foreground_target = (
        REPO_ROOT / "androidApp/src/main/res/drawable-v24/ic_launcher_foreground.xml"
    )
    if not foreground_target.exists():
        foreground_target = REPO_ROOT / "androidApp/src/main/res/drawable/ic_launcher_foreground.xml"
    copies.extend(
        [
            (
                out / "android/drawable/ic_launcher_background.xml",
                REPO_ROOT / "androidApp/src/main/res/drawable/ic_launcher_background.xml",
            ),
            (out / "android/drawable/ic_launcher_foreground.xml", foreground_target),
            (
                out / "android/drawable/ic_launcher_monochrome.xml",
                REPO_ROOT / "androidApp/src/main/res/drawable/ic_launcher_monochrome.xml",
            ),
        ],
    )
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        copies.append(
            (
                out / "android/mipmap-anydpi-v26" / name,
                REPO_ROOT / "androidApp/src/main/res/mipmap-anydpi-v26" / name,
            ),
        )
    for source, target in copies:
        if source.exists():
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source, target)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("svg", nargs="?", type=Path, default=DEFAULT_SVG, help="source SVG")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    parser.add_argument(
        "--foreground-padding",
        type=float,
        default=None,
        help=(
            "padding in source units around the adaptive foreground; defaults to the SVG "
            "data-foreground-padding attribute, or 0"
        ),
    )
    parser.add_argument("--install", action="store_true", help="copy generated assets into the app modules")
    args = parser.parse_args()

    if not RASTERIZE_JS.exists():
        raise RuntimeError(f"missing {RASTERIZE_JS}")
    if not VD_TOOL.exists():
        raise RuntimeError(f"missing {VD_TOOL}; run npm install in {SCRIPT_DIR}")
    if shutil.which("node") is None:
        raise RuntimeError("Node.js is required to rasterize SVG files")

    svg = args.svg.resolve()
    out = args.out.resolve()
    work = out / "work"
    work.mkdir(parents=True, exist_ok=True)

    tree = ET.parse(svg)
    root = tree.getroot()
    min_x, min_y, source_width, source_height = read_view_box(root)
    source_view_box = " ".join(
        format_number(value)
        for value in (min_x, min_y, source_width, source_height)
    )
    padding = args.foreground_padding
    if padding is None:
        padding_value = root.get("data-foreground-padding")
        padding = float(padding_value) if padding_value is not None else 0.0
    foreground_view_box = " ".join(
        format_number(value)
        for value in (
            min_x - padding,
            min_y - padding,
            source_width + padding * 2,
            source_height + padding * 2,
        )
    )
    background = find_by_id(root, "background")
    foreground = find_by_id(root, "foreground")
    android_background = find_optional_by_id(root, "android-background")
    if android_background is None:
        android_background = copy.deepcopy(background)
        android_background.attrib.pop("rx", None)
        android_background.attrib.pop("ry", None)
    monochrome = find_optional_by_id(root, "monochrome")

    background_svg = work / "background.svg"
    android_background_svg = work / "android-background.svg"
    full_svg = work / "full.svg"
    foreground_svg = work / "foreground.svg"
    write_svg_subset(
        [background],
        background_svg,
        view_box=source_view_box,
    )
    write_svg_subset(
        [android_background],
        android_background_svg,
        view_box=source_view_box,
    )
    write_svg_subset(
        [background, foreground],
        full_svg,
        view_box=source_view_box,
    )
    write_svg_subset(
        [foreground],
        foreground_svg,
        view_box=foreground_view_box,
    )
    monochrome_svg = None
    if monochrome is not None:
        monochrome_svg = work / "monochrome.svg"
        write_svg_subset(
            [monochrome],
            monochrome_svg,
            view_box=foreground_view_box,
        )

    full_png = work / "full-1024.png"
    rasterize(full_svg, full_png, 1024)
    full = Image.open(full_png).convert("RGBA")

    ios_dir = out / "ios"
    ios_dir.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(full_png, ios_dir / "app-icon-1024.png")

    save_desktop(full, out / "desktop")
    save_web(full, out / "web")
    save_android_mipmaps(full, out / "android")
    full.resize((512, 512), Image.Resampling.LANCZOS).save(
        out / "android" / "play-store-icon-512.png",
    )
    monochrome_drawable = (
        "@drawable/ic_launcher_monochrome"
        if monochrome_svg is not None
        else "@drawable/ic_launcher_foreground"
    )
    write_adaptive_xml(out / "android", monochrome_drawable)

    convert_to_vector(full_svg, out / "compose" / "app_icon.xml", work / "vector-full")
    convert_to_vector(
        android_background_svg,
        out / "android" / "drawable" / "ic_launcher_background.xml",
        work / "vector-background",
    )
    convert_to_vector(
        foreground_svg,
        out / "android" / "drawable" / "ic_launcher_foreground.xml",
        work / "vector-foreground",
    )
    if monochrome_svg is not None:
        convert_to_vector(
            monochrome_svg,
            out / "android" / "drawable" / "ic_launcher_monochrome.xml",
            work / "vector-monochrome",
        )

    make_adaptive_preview(
        foreground_svg,
        android_background_svg,
        work,
        out / "android",
    )
    make_preview(full, out)
    if args.install:
        install_assets(out)
        print(f"installed icons from {out}")
    print(f"generated icons in {out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
