from dataclasses import dataclass
from typing import Protocol

import numpy as np
from PIL import Image


@dataclass
class Face:
    x: float
    y: float
    w: float
    h: float
    score: float
    quality: float
    embedding: np.ndarray


class FaceModel(Protocol):
    def detect(self, image: Image.Image) -> list[Face]: ...
