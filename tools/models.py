import hashlib
import sys
from pathlib import Path
from urllib.request import urlopen

BASE = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/4.1.0"


def verified(data, size, digest):
    return len(data) == size and hashlib.sha256(data).hexdigest() == digest


def main(manifest, destination):
    destination.mkdir(parents=True, exist_ok=True)
    for line in manifest.read_text(encoding="utf-8").splitlines():
        language, length, digest = line.split("\t")
        size = int(length)
        path = destination / f"{language}.traineddata"
        if path.is_file() and path.stat().st_size == size and verified(path.read_bytes(), size, digest):
            continue
        local = Path(__file__).resolve().parents[1] / "models" / path.name
        if local.is_file():
            with local.open("rb") as source:
                data = source.read(size + 1)
        else:
            with urlopen(f"{BASE}/{language}.traineddata", timeout=30) as response:
                data = response.read(size + 1)
        if not verified(data, size, digest):
            raise SystemExit(f"Model integrity check failed: {language}")
        temporary = path.with_suffix(".tmp")
        temporary.write_bytes(data)
        temporary.replace(path)


if __name__ == "__main__":
    main(*map(Path, sys.argv[1:]))
