from typing import Protocol

import numpy as np
from PIL import Image


class ImageTextModel(Protocol):
    name: str

    def embed_image(self, image: Image.Image) -> np.ndarray: ...

    def embed_text(self, text: str) -> np.ndarray: ...
