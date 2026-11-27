import hashlib
import sys
from pathlib import Path

from PySide6.QtCore import QByteArray, QBuffer, QIODevice, QObject, QSize, Qt, QThread, Signal, Slot
from PySide6.QtGui import QAction, QColor, QImage, QImageReader, QIcon, QKeySequence, QPainter, QPen, QPixmap
from PySide6.QtWidgets import (
    QApplication, QComboBox, QFileDialog, QFrame, QGraphicsScene, QGraphicsView,
    QHBoxLayout, QLabel, QMainWindow, QPlainTextEdit, QPushButton, QSplitter,
    QToolBar, QVBoxLayout, QWidget,
)

from recognition import LANGUAGES, scan

MAX_SIDE = 2560
MAX_PIXELS = 80_000_000
MAX_FILE_SIZE = 20 * 1024 * 1024
DATA = Path(__file__).resolve().parent
MODELS = DATA / "tessdata"


def bounded_image(image):
    if image.isNull() or image.width() * image.height() > MAX_PIXELS:
        raise ValueError("Image is empty or too large.")
    if max(image.width(), image.height()) > MAX_SIDE:
        image = image.scaled(MAX_SIDE, MAX_SIDE, Qt.AspectRatioMode.KeepAspectRatio,
                             Qt.TransformationMode.SmoothTransformation)
    return image.convertToFormat(QImage.Format.Format_RGB888)


def read_image(path):
    if not path.is_file() or not 0 < path.stat().st_size <= MAX_FILE_SIZE:
        raise ValueError("Choose a supported image file under 20 MiB.")
    reader = QImageReader(str(path))
    reader.setAutoTransform(True)
    size = reader.size()
    if not size.isValid() or size.width() * size.height() > MAX_PIXELS:
        raise ValueError("Image is unsupported, damaged or too large.")
    if max(size.width(), size.height()) > MAX_SIDE:
        reader.setScaledSize(size.scaled(QSize(MAX_SIDE, MAX_SIDE), Qt.AspectRatioMode.KeepAspectRatio))
    return bounded_image(reader.read())


def read_code(image):
    try:
        import zxingcpp
        from PIL import Image
    except ImportError:
        return ""
    rgb = image.convertToFormat(QImage.Format.Format_Grayscale8)
    pixels = Image.frombytes(
        "L", (rgb.width(), rgb.height()), bytes(rgb.constBits()), "raw", "L", rgb.bytesPerLine(), 1,
    )
    result = zxingcpp.read_barcode(pixels)
    return result.text if result else ""


class ScanWorker(QObject):
    finished = Signal(str, list, str, str)

    def __init__(self, image, language):
        super().__init__()
        self.image = image
        self.language = language

    @Slot()
    def run(self):
        text, words, code, error = "", [], "", ""
        try:
            manifest = (DATA / "models.tsv").read_text(encoding="utf-8")
            _, length, expected = next(
                row.split("\t") for row in manifest.splitlines() if row.startswith(self.language + "\t")
            )
            model = MODELS / f"{self.language}.traineddata"
            if model.stat().st_size != int(length) or hashlib.sha256(model.read_bytes()).hexdigest() != expected:
                raise RuntimeError("The recognition model failed its integrity check.")
            payload = QByteArray()
            buffer = QBuffer(payload)
            if not buffer.open(QIODevice.OpenModeFlag.WriteOnly) or not self.image.save(buffer, "PNG"):
                raise RuntimeError("Could not prepare the scan.")
            text, words = scan(bytes(payload), self.image.width(), self.image.height(), self.language, MODELS)
        except (OSError, RuntimeError, StopIteration) as exc:
            error = str(exc) if isinstance(exc, RuntimeError) else "Recognition files are unavailable."
        try:
            code = read_code(self.image)
        except (TypeError, ValueError, RuntimeError):
            code = ""
        self.finished.emit(text, words, code, error)


class Window(QMainWindow):
    def __init__(self):
        super().__init__()
        self.setWindowTitle("TEread")
        self.setWindowIcon(QIcon(str(DATA / "teread_icon.png")))
        self.resize(1040, 680)
        self.setAcceptDrops(True)
        self.image = QImage()
        self.thread = None
        self.worker = None
        self.text_result = ""
        self.code_result = ""
        self.scene = QGraphicsScene(self)
        self.preview = QGraphicsView(self.scene)
        self.preview.setRenderHint(QPainter.RenderHint.SmoothPixmapTransform)
        self.preview.setBackgroundBrush(QColor("#101717"))
        self.preview.setFrameShape(QFrame.Shape.NoFrame)
        self.preview.setDragMode(QGraphicsView.DragMode.ScrollHandDrag)
        self.empty = QLabel("Open an image, drop a file here, or paste a screenshot.")
        self.empty.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.scene.addWidget(self.empty)

        select = QComboBox()
        select.addItems(LANGUAGES)
        select.setAccessibleName("Recognition language")
        select.currentTextChanged.connect(lambda _: self.start_scan())
        self.language = select

        toolbar = QToolBar()
        toolbar.setMovable(False)
        self.addToolBar(toolbar)
        self.add_action(toolbar, "Open image", self.open_image, QKeySequence.StandardKey.Open)
        self.add_action(toolbar, "Paste image", self.paste_image, QKeySequence("Ctrl+Shift+V"))
        self.add_action(toolbar, "Camera", self.open_camera)
        self.add_action(toolbar, "Rotate", self.rotate)
        toolbar.addSeparator()
        toolbar.addWidget(select)

        self.result = QPlainTextEdit()
        self.result.setReadOnly(True)
        self.result.setPlaceholderText("Recognized text will appear here.")
        self.result.setAccessibleName("Detected text")
        self.result.setFrameShape(QFrame.Shape.NoFrame)
        self.view_mode = QComboBox()
        self.view_mode.addItems(["Detected text", "QR / barcode"])
        self.view_mode.currentIndexChanged.connect(self.show_result)
        side = QWidget()
        panel = QVBoxLayout(side)
        panel.setContentsMargins(16, 16, 16, 16)
        panel.setSpacing(12)
        panel.addWidget(self.view_mode)
        panel.addWidget(self.result, 1)
        actions = QHBoxLayout()
        for label, callback in [("Copy", self.copy), ("Export text", self.export)]:
            button = QPushButton(label)
            button.clicked.connect(callback)
            actions.addWidget(button)
        panel.addLayout(actions)

        split = QSplitter()
        split.addWidget(self.preview)
        split.addWidget(side)
        split.setSizes([650, 390])
        self.setCentralWidget(split)
        self.statusBar().showMessage("Ready")
        self.camera = None

    def add_action(self, toolbar, label, callback, shortcut=None):
        action = QAction(label, self)
        action.triggered.connect(callback)
        if shortcut is not None:
            action.setShortcut(shortcut)
        toolbar.addAction(action)

    def dragEnterEvent(self, event):
        if event.mimeData().hasUrls() and len(event.mimeData().urls()) == 1:
            if event.mimeData().urls()[0].isLocalFile():
                event.acceptProposedAction()

    def dropEvent(self, event):
        url = event.mimeData().urls()[0]
        if url.isLocalFile():
            self.load(Path(url.toLocalFile()))
            event.acceptProposedAction()

    def open_image(self):
        path, _ = QFileDialog.getOpenFileName(self, "Open an image", "", "Images (*.png *.jpg *.jpeg *.webp *.bmp *.tif *.tiff)")
        if path:
            self.load(Path(path))

    def load(self, path):
        try:
            self.set_image(read_image(path))
        except (OSError, ValueError):
            self.statusBar().showMessage("Could not open the image. Try a valid PNG or JPEG under 20 MiB.")

    def paste_image(self):
        try:
            self.set_image(bounded_image(QApplication.clipboard().image()))
        except ValueError:
            self.statusBar().showMessage("Copy an image or screenshot first.")

    def open_camera(self):
        try:
            from camera import CameraDialog
            if self.camera is None:
                self.camera = CameraDialog(self)
                self.camera.captured.connect(self.set_image)
            self.camera.start()
        except (ImportError, RuntimeError):
            self.statusBar().showMessage("Camera unavailable. Check permissions or import an image.")

    def rotate(self):
        if not self.image.isNull() and self.thread is None:
            from PySide6.QtGui import QTransform
            self.set_image(self.image.transformed(QTransform().rotate(90)))

    def set_image(self, image):
        if self.thread is not None:
            self.statusBar().showMessage("Wait for the current scan to finish.")
            return
        try:
            self.image = bounded_image(image)
            self.start_scan()
        except ValueError:
            self.statusBar().showMessage("Image is empty or too large.")

    def start_scan(self):
        if self.image.isNull() or self.thread is not None:
            return
        self.scene.clear()
        self.scene.addPixmap(QPixmap.fromImage(self.image))
        self.scene.setSceneRect(0, 0, self.image.width(), self.image.height())
        self.fit_preview()
        self.text_result = self.code_result = ""
        self.result.clear()
        self.statusBar().showMessage("Reading image…")
        self.language.setEnabled(False)
        self.thread = QThread(self)
        self.worker = ScanWorker(self.image, LANGUAGES[self.language.currentText()])
        self.worker.moveToThread(self.thread)
        self.thread.started.connect(self.worker.run)
        self.worker.finished.connect(self.show_scan)
        self.worker.finished.connect(self.thread.quit)
        self.thread.finished.connect(self.worker.deleteLater)
        self.thread.finished.connect(self.scan_ended)
        self.thread.start()

    def scan_ended(self):
        self.thread.deleteLater()
        self.thread = self.worker = None
        self.language.setEnabled(True)

    @Slot(str, list, str, str)
    def show_scan(self, text, words, code, error):
        self.text_result, self.code_result = text, code
        self.view_mode.setCurrentIndex(int(bool(code and not text)))
        self.show_result()
        pen = QPen(QColor("#76e6ad"))
        pen.setCosmetic(True)
        for word in words:
            self.scene.addRect(*word.bounds, pen).setToolTip(word.text)
        self.statusBar().showMessage(error or ("Scan complete" if text or code else "No text or code detected."))

    def show_result(self, *_):
        self.result.setPlainText(self.code_result if self.view_mode.currentIndex() else self.text_result)

    def selected_text(self):
        cursor = self.result.textCursor()
        if cursor.hasSelection():
            return cursor.selectedText().replace("\u2029", "\n")
        return self.result.toPlainText()

    def copy(self):
        text = self.selected_text()
        if text:
            QApplication.clipboard().setText(text)
            self.statusBar().showMessage("Copied", 2000)

    def export(self):
        text = self.selected_text()
        if not text:
            return
        path, _ = QFileDialog.getSaveFileName(self, "Export text", "teread.txt", "Text (*.txt)")
        if path:
            try:
                Path(path).write_text(text, encoding="utf-8")
                self.statusBar().showMessage("Exported", 2000)
            except OSError:
                self.statusBar().showMessage("Could not write to the selected file.")

    def resizeEvent(self, event):
        super().resizeEvent(event)
        self.fit_preview()

    def fit_preview(self):
        if not self.image.isNull():
            self.preview.fitInView(self.scene.sceneRect(), Qt.AspectRatioMode.KeepAspectRatio)

    def closeEvent(self, event):
        if self.thread is not None:
            self.statusBar().showMessage("The window can close when the current scan finishes.")
            event.ignore()
        else:
            event.accept()


if __name__ == "__main__":
    app = QApplication(sys.argv)
    app.setApplicationName("TEread")
    window = Window()
    if "--self-test" in sys.argv:
        window.result.setPlainText("Offline text")
        cursor = window.result.textCursor()
        cursor.setPosition(8)
        cursor.setPosition(12, cursor.MoveMode.KeepAnchor)
        window.result.setTextCursor(cursor)
        sys.exit(0 if window.selected_text() == "text" else 1)
    window.show()
    sys.exit(app.exec())
