# TEread Desktop

TEread reads images, screenshots, and webcam captures offline with Tesseract 5. Drop an image into the window, open it with **Ctrl+O**, or paste one with **Ctrl+Shift+V**. Select any span in the results, then copy it or export it as UTF-8. The **QR / barcode** tab shows decoded payloads as plain text. The package includes all 12 OCR language models.

For screenshots, use your system screenshot shortcut and copy the screenshot to the clipboard or open the saved image in TEread. This works with Windows, X11 and Wayland without granting TEread continuous screen access.

## Windows x64

Install Tesseract 5 using an installer listed in the [Tesseract downloads guide](https://tesseract-ocr.github.io/tessdoc/Downloads). The app looks for Tesseract in its standard Program Files location and on PATH. Extract the Windows ZIP and run `TEread.exe` from the extracted folder. Keep the files in that folder together.

## Linux

The portable tar archive contains Python source and the language models. It has no distro-specific binary or CPU architecture restriction. It needs a graphical session, Python 3.10 or later, PySide6, and Tesseract 5. For QR scanning, install Pillow and the `zxing-cpp` Python bindings. Qt Multimedia is required for camera capture and can be a separate distribution package.

| Distribution family | Tesseract package example |
| --- | --- |
| Fedora / RHEL | `sudo dnf install tesseract` |
| Debian / Ubuntu / Mint | `sudo apt install tesseract-ocr` |
| Arch / Manjaro | `sudo pacman -S tesseract` |
| openSUSE | `sudo zypper install tesseract-ocr` |
| Alpine | `sudo apk add tesseract-ocr` |

Use your distro's Python and Qt packages when available. On glibc systems and architectures with published wheels, you can also install the Python dependencies in a virtual environment.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
TEREAD_PYTHON=.venv/bin/python ./te-read
```

On musl, other architectures, and distributions without compatible wheels, use native packages or build the Python bindings for that platform. Availability of Qt, camera backends, and the OCR runtime determines compatibility.

## Build from source

From the project root, run `python3 desktop/prepare.py` once to download and verify the models. Install the dependencies in `desktop/requirements.txt`, then launch with `python3 desktop/teread.py`.

Run the desktop tests with `PYTHONPATH=desktop python3 -m unittest discover -s desktop/tests` on Linux. On Windows PowerShell set `$env:PYTHONPATH = "desktop"` before running `python -m unittest discover -s desktop/tests`.

TEread is MIT-licensed. See the included third-party notices for the model, Qt and barcode dependencies.
