from pathlib import Path
import shutil
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
desktop = root / "desktop"
manifest = root / "app/src/main/assets/models.tsv"
shutil.copy2(manifest, desktop)
shutil.copy2(root / "app/src/main/res/drawable-nodpi/teread_icon.png", desktop)
subprocess.run([sys.executable, root / "tools/models.py", manifest, desktop / "tessdata"], check=True)
