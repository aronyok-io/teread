from pathlib import Path
import shutil
import tempfile
import unittest

from recognition import parse_tsv, scan


class RecognitionTest(unittest.TestCase):
    def test_preserves_reading_order_and_rejects_invalid_boxes(self):
        rows = [
            "5\t1\t1\t1\t1\t1\t0\t0\t4\t4\t98.5\tOffline",
            "5\t1\t1\t1\t1\t2\t4\t0\t4\t4\t96\ttext",
            "5\t1\t1\t1\t2\t1\t0\t4\t4\t4\t95\tNext",
            "5\t1\t1\t2\t1\t1\t0\t8\t4\t4\t93\tSection",
            "5\t1\t1\t2\t1\t2\t9\t8\t4\t4\t93\tOutside",
        ]
        text, words = parse_tsv("\n".join(rows), 10, 15)
        self.assertEqual(text, "Offline text\nNext\n\nSection")
        self.assertEqual(len(words), 4)
        self.assertEqual(words[0].bounds, (0, 0, 4, 4))

    def test_cjk_tokens(self):
        rows = "5\t1\t1\t1\t1\t1\t0\t0\t4\t4\t90\t日本\n5\t1\t1\t1\t1\t2\t4\t0\t4\t4\t90\t語"
        self.assertEqual(parse_tsv(rows, 10, 10, "")[0], "日本語")

    def test_missing_model(self):
        with tempfile.TemporaryDirectory() as root:
            with self.assertRaisesRegex(RuntimeError, "Language data is missing"):
                scan(b"", 1, 1, "eng", Path(root))

    @unittest.skipUnless(shutil.which("tesseract"), "Tesseract CLI is unavailable")
    def test_scans_synthetic_image(self):
        from PIL import Image, ImageDraw, ImageFont
        models = Path(__file__).resolve().parents[1] / "tessdata"
        if not (models / "eng.traineddata").is_file():
            self.skipTest("English model has not been prepared")
        import io
        image = Image.new("RGB", (750, 200), "white")
        ImageDraw.Draw(image).text((35, 30), "Offline text", fill="black", font=ImageFont.load_default(size=72))
        buffer = io.BytesIO()
        image.save(buffer, format="PNG")
        text, words = scan(buffer.getvalue(), *image.size, "eng", models)
        self.assertEqual(text, "Offline text")
        self.assertEqual(len(words), 2)
