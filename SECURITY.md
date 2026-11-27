# Security

Report security issues privately to the repository maintainers. Include the affected version, impact, and reproduction details using synthetic images and text. Remove personal or confidential material.

Only the camera is requested as a runtime permission. Images and OCR outputs are held in memory during review. Export and sharing go through Android's document picker and share sheet. Copy places the selected text on the system clipboard. Each of these actions can transfer data to another app. Codes and URLs are displayed as plain text. Model files are private to the app and verified before installation and when opening an OCR language.

Image decoders and the OCR runtime include native code. Bounds and file-size limits reduce exposure and memory pressure. Review native dependencies for advisories before release. The checked-in model and Gradle hashes do not cover Maven artifacts. Generate Gradle verification metadata from a trusted dependency resolution, compare checksums or signatures with upstream, commit the reviewed metadata, and require strict verification in CI before publishing.
