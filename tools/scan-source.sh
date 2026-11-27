#!/bin/sh
set -eu

scan_dir=$(mktemp -d)
trap 'rm -rf "$scan_dir"' EXIT HUP INT TERM
python3 -m venv "$scan_dir/venv"
"$scan_dir/venv/bin/pip" install detect-secrets==1.5.0
"$scan_dir/venv/bin/detect-secrets" scan > "$scan_dir/report.json"
python3 tools/secret_report.py "$scan_dir/report.json"
