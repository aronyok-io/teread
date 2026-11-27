#!/bin/sh
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$root"
python3 desktop/prepare.py
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT HUP INT TERM
mkdir "$stage/TEread"
cp desktop/teread.py desktop/camera.py desktop/recognition.py desktop/te-read \
    desktop/models.tsv desktop/teread_icon.png desktop/requirements.txt desktop/README.md \
    LICENSE THIRD_PARTY.md "$stage/TEread/"
cp -R desktop/tessdata models/licenses "$stage/TEread/"
tar -C "$stage" -czf TEread-0.3.0-linux-portable.tar.gz TEread
sha256sum TEread-0.3.0-linux-portable.tar.gz > TEread-0.3.0-linux-portable.sha256
