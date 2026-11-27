$ErrorActionPreference = "Stop"
Set-Location (Split-Path -Parent $PSScriptRoot)
python desktop/prepare.py
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$icon = (Resolve-Path "desktop/teread_icon.png").Path
python -m PyInstaller --noconfirm --clean --onedir --windowed --name TEread --icon $icon --distpath desktop/dist --workpath desktop/build --specpath desktop desktop/teread.py
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$package = "desktop/dist/TEread"
$data = "$package/_internal"
Copy-Item desktop/tessdata -Recurse -Destination $data
Copy-Item desktop/models.tsv, desktop/teread_icon.png -Destination $data
Copy-Item LICENSE, THIRD_PARTY.md, desktop/README.md -Destination $package
Copy-Item models/licenses -Recurse -Destination $package
@'
import importlib.metadata as metadata
from pathlib import Path
import shutil

root = Path("desktop/dist/TEread/licenses/python")
for name in ("PySide6", "PySide6-Essentials", "PySide6-Addons", "shiboken6", "Pillow", "zxing-cpp", "pyinstaller"):
    package = metadata.distribution(name)
    for file in package.files or []:
        if file.name.upper().startswith(("LICENSE", "COPYING", "NOTICE")):
            directory = root / name
            directory.mkdir(parents=True, exist_ok=True)
            shutil.copy2(package.locate_file(file), directory / file.name)
'@ | python -
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$env:QT_QPA_PLATFORM = "offscreen"
$test = Start-Process -FilePath "$package/TEread.exe" -ArgumentList "--self-test" -PassThru -Wait
if ($test.ExitCode -ne 0) { exit $test.ExitCode }

$asset = "TEread-0.3.0-windows-x64.zip"
Compress-Archive -Path $package -DestinationPath $asset -Force
$digest = (Get-FileHash $asset -Algorithm SHA256).Hash.ToLowerInvariant()
"$digest  $asset" | Set-Content TEread-0.3.0-windows-x64.sha256 -Encoding ascii
