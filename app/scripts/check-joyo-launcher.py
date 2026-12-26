#!/usr/bin/env python3
"""Read-only validation for JOYO Android launcher resources."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "app" / "src" / "main"
checks = []

def check(name, condition, detail):
    checks.append((name, bool(condition), detail))

def read(rel):
    path = APP / rel
    return path.read_text(encoding="utf-8") if path.exists() else ""

manifest = read("AndroidManifest.xml")
strings = read("res/values/strings.xml")
adaptive = read("res/mipmap-anydpi-v26/ic_launcher.xml")
round_adaptive = read("res/mipmap-anydpi-v26/ic_launcher_round.xml")
legacy = read("res/mipmap-anydpi-v21/ic_launcher.xml")
legacy_round = read("res/mipmap-anydpi-v21/ic_launcher_round.xml")
foreground = read("res/drawable/ic_launcher_foreground.xml")
background = read("res/drawable/ic_launcher_background.xml")
logo = read("res/drawable/joyo_launcher_foreground.xml")
monochrome = read("res/drawable/joyo_launcher_monochrome.xml")

check("manifest main icon", 'android:icon="@mipmap/ic_launcher"' in manifest, "Manifest points to launcher icon")
check("manifest round icon", 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest, "Manifest points to round launcher icon")
check("launcher label", '<string name="app_name">JOYO</string>' in strings, "Displayed app name is JOYO")
check("adaptive main icon", "adaptive-icon" in adaptive, "Android 8+ adaptive icon exists")
check("adaptive round icon", "adaptive-icon" in round_adaptive, "Android 8+ round adaptive icon exists")
check("legacy main icon", "<vector" in legacy, "Android 5-7 vector fallback exists")
check("legacy round icon", "<vector" in legacy_round, "Android 5-7 round vector fallback exists")
check("foreground wrapper", "@drawable/joyo_launcher_foreground" in foreground, "Foreground wrapper references JOYO artwork")
check("adaptive background", "<vector" in background, "Adaptive background is a vector drawable")
check("logo vector", "<vector" in logo and "#F8C64E" in logo and "#160526" in logo, "Gold and purple-black logo vector exists")
check("monochrome asset", "<vector" in monochrome and "#FFFFFFFF" in monochrome, "Single-color monochrome vector exists")
check("monochrome transparent", "pathData=" not in monochrome or "#160526" not in monochrome, "Monochrome vector has no opaque background plate")
check("adaptive monochrome main", "@drawable/joyo_launcher_monochrome" in adaptive, "Main adaptive icon uses transparent monochrome artwork")
check("adaptive monochrome round", "@drawable/joyo_launcher_monochrome" in round_adaptive, "Round adaptive icon uses transparent monochrome artwork")

for name, content in [
    ("manifest", manifest), ("strings", strings), ("adaptive main", adaptive),
    ("adaptive round", round_adaptive), ("legacy main", legacy),
    ("legacy round", legacy_round), ("foreground", foreground),
    ("background", background), ("logo", logo), ("monochrome", monochrome),
]:
    try:
        ET.fromstring(content)
        valid = bool(content.strip())
    except ET.ParseError:
        valid = False
    check(f"XML parse: {name}", valid, "XML is well-formed")

refs = re.findall(
    r'@(?:drawable|mipmap|string)/([A-Za-z0-9_]+)',
    manifest + adaptive + round_adaptive + foreground + background + logo + monochrome + legacy + legacy_round,
)
resource_dirs = [APP / "res"]
available = set()
for directory in resource_dirs:
    if directory.exists():
        for path in directory.rglob("*"):
            if path.is_file():
                available.add(path.stem)
missing_refs = sorted({ref for ref in refs if ref not in available and ref != "app_name"})
check("referenced resources", not missing_refs,
      "All referenced drawable/mipmap resources resolve" if not missing_refs else f"Missing resources: {missing_refs}")
check("monochrome not reused as full-color", "@drawable/joyo_launcher_monochrome" not in foreground,
      "Themed monochrome asset is separate from the normal foreground")

failed = [item for item in checks if not item[1]]
for name, ok, detail in checks:
    print(f'{"PASS" if ok else "FAIL"} {name}: {detail}')
print(f"\n{len(checks) - len(failed)}/{len(checks)} checks passed")
sys.exit(1 if failed else 0)
