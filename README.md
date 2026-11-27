<p align="center"><img src="app/src/main/res/drawable-nodpi/teread_icon.png" width="96" height="96" alt="Text inside a magnifying glass"></p>

<h1 align="center">TEread</h1>

<p align="center">Offline text, QR and barcode scanning for Android, Linux and Windows.</p>

<p align="center">
  <a href="https://github.com/aronyok-io/teread/releases/latest"><strong>Download for Android</strong></a>
  · <a href="desktop/README.md">Linux and Windows</a>
  · <a href="#build-from-source">Build from source</a>
  · <a href="docs/architecture.md">Architecture</a>
</p>

## Desktop

The desktop app supports file import, drag and drop, screenshot paste, webcam capture, rotation, OCR overlays, and partial text copy and export. Get the [desktop preview](https://github.com/aronyok-io/teread/releases/tag/v0.3.0-desktop) and see [desktop setup](desktop/README.md) for runtime requirements.

## Install on Android

Download the APK from [Releases](https://github.com/aronyok-io/teread/releases), open it on a phone running Android 9 or later, and follow the install prompt. The app requests camera access when you enable live scanning. You can import an image without granting camera access.

## Scan and copy

1. Choose the recognition language, then point the camera at text or use **Import** to open a photo or screenshot.
2. Tap the shutter to review a camera scan. Recognized words are outlined on the image. Tap an outline to jump to a word, line, or paragraph using the selection menu.
3. Touch and hold the detected text, then drag the handles to mark the exact range you want. **Copy selection**, **Share**, and **Export** use the marked range. Without a marked range, they use the text shown in the panel.

Use **Edit image** to rotate, crop, or straighten a scan and run recognition again. QR and barcode payloads appear as plain text. The theme menu offers light, dark, and system modes.

## Recognition languages

English, Bengali, Hindi, Russian, Simplified Chinese, Traditional Chinese, French, Spanish, German, Japanese, Tagalog, and Korean. Choose one OCR language per scan.

All 12 models ship with the APK. Recognition and image processing run on-device. TEread requests no internet permission and keeps scans in memory until you leave the review screen. Copy, share, and export are explicit actions.

## Build from source

Install JDK 17, Android SDK Platform 35, Python 3, curl, unzip, and GNU coreutils. Set `JAVA_HOME` and `ANDROID_HOME` to the installed JDK and SDK directories.

```sh
./gradlew :app:assembleDebug
./gradlew :core:test :app:lintDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

The first build downloads Gradle, dependencies, and any missing models. The build checks the Gradle distribution and model hashes. Windows developers can build in WSL or use an installed Gradle 8.9 with JDK 17, the Android SDK, and Python 3.

## Project information

[Report an issue](https://github.com/aronyok-io/teread/issues/new) · [Contribute](CONTRIBUTING.md) · [Security](SECURITY.md) · [Third-party notices](THIRD_PARTY.md)

TEread is available under the [MIT license](LICENSE). Third-party components retain their upstream licenses.
