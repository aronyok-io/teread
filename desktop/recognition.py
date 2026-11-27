from dataclasses import dataclass
import os
from pathlib import Path
import shutil
import subprocess
import sys

LANGUAGES = {
    "English": "eng", "বাংলা": "ben", "हिन्दी": "hin", "Русский": "rus",
    "简体中文": "chi_sim", "繁體中文": "chi_tra", "Français": "fra",
    "Español": "spa", "Deutsch": "deu", "日本語": "jpn",
    "Tagalog": "fil", "한국어": "kor",
}


@dataclass(frozen=True)
class Word:
    text: str
    bounds: tuple[int, int, int, int]
    confidence: float


def executable():
    if sys.platform == "win32":
        prefix = os.environ.get("ProgramFiles", r"C:\Program Files")
        installed = Path(prefix) / "Tesseract-OCR" / "tesseract.exe"
        if installed.is_file():
            return str(installed)
    command = shutil.which("tesseract")
    if command:
        return str(Path(command).resolve())
    raise RuntimeError("Install Tesseract 5 and make it available on PATH.")


def parse_tsv(tsv, width, height, joiner=" "):
    paragraphs = []
    words = []
    line_id = paragraph_id = None
    for row in tsv.splitlines():
        fields = row.split("\t", maxsplit=11)
        if len(fields) != 12 or fields[0] != "5" or not fields[11].strip():
            continue
        try:
            x, y, w, h = map(int, fields[6:10])
            confidence = float(fields[10])
        except ValueError:
            continue
        if not (0 <= x < x + w <= width and 0 <= y < y + h <= height and 0 <= confidence <= 100):
            continue
        paragraph = tuple(fields[1:4])
        line = tuple(fields[1:5])
        if paragraph != paragraph_id:
            paragraphs.append([])
        if line != line_id:
            paragraphs[-1].append([])
        value = fields[11].strip()
        paragraphs[-1][-1].append(value)
        words.append(Word(value, (x, y, w, h), confidence))
        line_id, paragraph_id = line, paragraph
    text = "\n\n".join("\n".join(joiner.join(line) for line in group) for group in paragraphs)
    return text, words


def scan(png, width, height, language, models):
    if language not in LANGUAGES.values():
        raise ValueError("Unknown recognition language.")
    if not (models / f"{language}.traineddata").is_file():
        raise RuntimeError("Language data is missing. Extract the complete TEread package.")
    command = [executable(), "stdin", "stdout", "--tessdata-dir", str(models), "-l", language]
    separator = "" if language in {"chi_sim", "chi_tra", "jpn"} else " "
    for mode in ("3", "11"):
        try:
            result = subprocess.run(
                [*command, "--psm", mode, "-c", "tessedit_create_tsv=1"],
                input=png, capture_output=True, timeout=15, check=True,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
        except subprocess.TimeoutExpired as error:
            raise RuntimeError("Recognition timed out. Try a smaller image.") from error
        except (OSError, subprocess.CalledProcessError) as error:
            raise RuntimeError("Tesseract could not read the image or language model.") from error
        text, words = parse_tsv(result.stdout.decode("utf-8", errors="replace"), width, height, separator)
        if words:
            return text, words
    return "", []
