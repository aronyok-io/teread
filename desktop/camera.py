from PySide6.QtCore import Signal
from PySide6.QtGui import QImage
from PySide6.QtMultimedia import QCamera, QImageCapture, QMediaCaptureSession, QMediaDevices
from PySide6.QtMultimediaWidgets import QVideoWidget
from PySide6.QtWidgets import QDialog, QLabel, QPushButton, QVBoxLayout


class CameraDialog(QDialog):
    captured = Signal(QImage)

    def __init__(self, parent):
        super().__init__(parent)
        self.setWindowTitle("TEread camera")
        self.resize(640, 480)
        device = QMediaDevices.defaultVideoInput()
        if device.isNull():
            raise RuntimeError("No camera available.")
        self.camera = QCamera(device, self)
        self.capture = QImageCapture(self)
        self.session = QMediaCaptureSession(self)
        self.session.setCamera(self.camera)
        self.session.setImageCapture(self.capture)
        video = QVideoWidget(self)
        self.session.setVideoOutput(video)
        self.status = QLabel()
        button = QPushButton("Capture")
        button.setEnabled(self.capture.isReadyForCapture())
        button.clicked.connect(lambda: self.capture.capture())
        self.capture.readyForCaptureChanged.connect(button.setEnabled)
        self.capture.imageCaptured.connect(self.receive)
        self.camera.errorOccurred.connect(lambda *_: self.status.setText("Camera unavailable."))
        self.capture.errorOccurred.connect(lambda *_: self.status.setText("Could not capture an image."))
        layout = QVBoxLayout(self)
        layout.addWidget(video, 1)
        layout.addWidget(self.status)
        layout.addWidget(button)

    def start(self):
        self.status.clear()
        self.camera.start()
        self.open()

    def receive(self, _, image):
        self.captured.emit(image)
        self.accept()

    def done(self, result):
        self.camera.stop()
        super().done(result)
