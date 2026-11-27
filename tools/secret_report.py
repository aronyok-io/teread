import json
import sys
from pathlib import Path

report = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
findings = report["results"]
for filename, entries in findings.items():
    for entry in entries:
        print(f"{filename}:{entry['line_number']}: {entry['type']}")
raise SystemExit(bool(findings))
