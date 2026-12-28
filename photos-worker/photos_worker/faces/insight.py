from pathlib import Path

import numpy as np
from PIL import Image

from ..onnx import session
from .align import align
from .base import Face
from .quality import quality
from .scrfd import detect_all

DETECTOR = "buffalo_l/det_10g.onnx"
RECOGNIZER = "buffalo_l/w600k_r50.onnx"
MAX_FACES = 60


def model_files(models_dir: Path) -> list[Path]:
    return [models_dir / DETECTOR, models_dir / RECOGNIZER]


class InsightFaceModel:
    def __init__(self, models_dir: Path, threads: int) -> None:
        self.detector = session(models_dir / DETECTOR, threads)
        self.recognizer = session(models_dir / RECOGNIZER, threads)

    def embed(self, aligned: Image.Image) -> np.ndarray:
        blob = ((np.asarray(aligned, np.float32) - 127.5) / 127.5).transpose(2, 0, 1)[None]
        output = self.recognizer.run(None, {self.recognizer.get_inputs()[0].name: blob})[0][0]
        return (output / (np.linalg.norm(output) + 1e-12)).astype(np.float32)

    def detect(self, image: Image.Image) -> list[Face]:
        image = image.convert("RGB")
        faces = []
        detections = sorted(detect_all(self.detector, image), key=lambda d: -(d.box[2] - d.box[0]))[:MAX_FACES]
        for detection in detections:
            left, top = np.clip(detection.box[:2], 0, image.size)
            right, bottom = np.clip(detection.box[2:], 0, image.size)
            if right - left < 16 or bottom - top < 16:
                continue
            aligned = align(image, detection.points)
            faces.append(
                Face(
                    x=float(left) / image.width,
                    y=float(top) / image.height,
                    w=float(right - left) / image.width,
                    h=float(bottom - top) / image.height,
                    score=round(detection.score, 4),
                    quality=round(
                        quality(float(min(right - left, bottom - top)), aligned, detection.points, detection.score), 4
                    ),
                    embedding=self.embed(aligned),
                )
            )
        return faces
