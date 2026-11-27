import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def check_source():
    manifest = (ASSETS / "models.tsv").read_text(encoding="utf-8").splitlines()
    models = {}
    for line in manifest:
        language, size, checksum = line.split("\t")
        if language in models or not re.fullmatch(r"[a-z]{3}(_[a-z]{3})?", language):
            raise SystemExit(f"Invalid or duplicate model: {language}")
        if not 0 < int(size) < 10_000_000 or not re.fullmatch(r"[a-f0-9]{64}", checksum):
            raise SystemExit(f"Invalid model metadata: {language}")
        models[language] = checksum
    kotlin = (ROOT / "app/src/main/java/org/teread/app/Recognizer.kt").read_text(encoding="utf-8")
    entries = re.findall(r'^\s*[A-Z]\w*\("[^"]+", "([a-z_]+)"\)', kotlin.split("class Recognizer")[0], re.M)
    all_entries = re.findall(r'\b[A-Z]\w*\("[^"]+", "([a-z_]+)"\)', kotlin.split("class Recognizer")[0])
    if not entries or len(all_entries) != len(models) or set(all_entries) != set(models):
        raise SystemExit("OCR language picker and model manifest disagree")

    for path in ROOT.rglob("*"):
        if not path.is_file() or not set(path.suffixes) & {".kt", ".kts", ".py", ".xml", ".md", ".tsv", ".yml"}:
            continue
        if {".gradle", ".git", "build", "__pycache__"} & set(path.parts):
            continue
        if any(line.rstrip() != line for line in path.read_text(encoding="utf-8").splitlines()):
            raise SystemExit(f"Trailing whitespace: {path.relative_to(ROOT)}")


def check_apk(apk, apkanalyzer):
    xml = subprocess.check_output([apkanalyzer, "manifest", "print", apk], text=True)
    root = ET.fromstring(xml)
    allowed = {"android.permission.CAMERA", "org.teread.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
    found = {node.get(ANDROID + "name") for node in root if node.tag.startswith("uses-permission")}
    if "android.permission.CAMERA" not in found or found - allowed:
        raise SystemExit(f"Unexpected APK permissions: {sorted(found)}")


if __name__ == "__main__":
    check_source()
    if len(sys.argv) == 3:
        check_apk(*sys.argv[1:])
