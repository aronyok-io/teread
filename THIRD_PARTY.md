# Third-party notices

- [AndroidX](https://github.com/androidx/androidx), [Kotlin](https://github.com/JetBrains/kotlin), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines), [ZXing](https://github.com/zxing/zxing) and [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) use Apache-2.0. Use the upstream distributions for their copyright and notice text.
- [Tesseract trained data](https://github.com/tesseract-ocr/tessdata_fast/tree/4.1.0) uses Apache-2.0. Model sizes and SHA-256 values are pinned in `models.tsv`. The initial reference for these values was the [Filee OCR catalog](https://github.com/KnifeLemon/Filee/blob/main/src/Filee.Engines/Infrastructure/ocr-languages.json).
- The Tesseract4Android AAR also ships native dependencies. Inventory the resolved AAR and retain its native dependency notices in any public release.
