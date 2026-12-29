import json
from pathlib import Path

import numpy as np
from PIL import Image

CLIP_MEAN = (0.48145466, 0.4578275, 0.40821073)
CLIP_STD = (0.26862954, 0.26130258, 0.27577711)
INTERPOLATION = {
    "bicubic": Image.Resampling.BICUBIC,
    "bilinear": Image.Resampling.BILINEAR,
    "lanczos": Image.Resampling.LANCZOS,
    "nearest": Image.Resampling.NEAREST,
}


class ImagePreprocessor:
    def __init__(self, config: dict) -> None:
        size = config.get("size", config.get("image_size", 224))
        self.size = int(size[0] if isinstance(size, list) else size)
        self.mean = np.array(config.get("mean") or CLIP_MEAN, np.float32)
        self.std = np.array(config.get("std") or CLIP_STD, np.float32)
        self.resample = INTERPOLATION.get(config.get("interpolation", "bicubic"), Image.Resampling.BICUBIC)
        self.squash = config.get("resize_mode") == "squash"

    @classmethod
    def load(cls, path: Path) -> "ImagePreprocessor":
        return cls(json.loads(path.read_text()))

    def __call__(self, image: Image.Image) -> np.ndarray:
        image = image.convert("RGB")
        if self.squash:
            image = image.resize((self.size, self.size), self.resample)
        else:
            scale = self.size / min(image.size)
            width, height = (max(self.size, round(side * scale)) for side in image.size)
            image = image.resize((width, height), self.resample)
            left, top = (width - self.size) // 2, (height - self.size) // 2
            image = image.crop((left, top, left + self.size, top + self.size))
        pixels = (np.asarray(image, np.float32) / 255 - self.mean) / self.std
        return pixels.transpose(2, 0, 1)[None].astype(np.float32)
