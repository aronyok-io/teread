#!/bin/sh
set -eu

scan_dir=$(mktemp -d)
trap 'rm -rf "$scan_dir"' EXIT HUP INT TERM
python3 -m venv "$scan_dir/venv"
"$scan_dir/venv/bin/pip" install detect-secrets==1.5.0
"$scan_dir/venv/bin/detect-secrets" scan > "$scan_dir/report.json"
python3 - "$scan_dir/report.json" <<'PYTHON'
import json
import sys
from pathlib import Path

findings = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))["results"]
for filename, entries in findings.items():
    for entry in entries:
        print(f"{filename}:{entry['line_number']}: {entry['type']}")
raise SystemExit(bool(findings))
PYTHON
