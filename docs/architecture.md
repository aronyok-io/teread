# Architecture

The JVM core defines image-space boxes, words, line and paragraph IDs, selection, and transcription. Android handles camera lifecycle, content URIs, image decoding, editing, presentation, and export. The Android recognition adapter uses Tesseract and ZXing. The desktop app invokes Tesseract 5 for OCR and uses ZXing-C++ for barcodes. It consumes word boxes and confidence from the Tesseract TSV renderer, validates them against the decoded image, and displays them in a Qt graphics scene. The desktop and Android builds share the same model manifest and language packs.

Tesseract's iterator determines reading order and reports confidence per word. Recognition uses one selected language at a time. Word, line, and paragraph extraction is based on the iterator and inserts separators between its tokens. Accuracy on mixed scripts, vertical text, low-light images, and complex layouts has not been measured.

Image imports have a 20 MiB compressed-input limit and an 80 megapixel source limit. Review images are scaled to a 2560-pixel longest edge. Live frames use a 960-pixel longest edge, keep-only-latest CameraX backpressure, and a scan interval of at least 900 ms. CameraX provides the viewfinder crop and rotation. The live overlay uses the preview fill-center transform, which needs alignment testing across camera devices, display rotations, and zoom transitions. In review, the bitmap, hit testing, and OCR boxes share a single fit/zoom/pan transform.

## Validation

Use the instrumentation suite for synthetic OCR, QR payload, and unsupported URI checks. For a device smoke test, grant camera access, disable networking, and scan a photo and QR code in each orientation. Switch language packs, background and resume the app, revoke camera access, and repeat camera import and export. Compare displayed boxes with text at 1× and 2× zoom before and after cropping, rotation, and straightening.

For OCR evaluation, prepare a licensed corpus per script with ground-truth transcriptions. Record character and word error rates by language and image condition, along with median and 95th percentile end-to-end latency and peak process memory. No benchmark results are published yet.
