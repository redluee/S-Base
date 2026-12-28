from pathlib import Path

import numpy as np
import onnxruntime
from PIL import Image

from ..holder import Lazy
from ..onnx import session
from .preprocess import ImagePreprocessor
from .tokenize import TextTokenizer

DTYPES = {"tensor(int32)": np.int32, "tensor(int64)": np.int64}


def normalise(vector: np.ndarray) -> np.ndarray:
    vector = vector.reshape(-1).astype(np.float32)
    return vector / (np.linalg.norm(vector) + 1e-12)


class VisualEncoder:
    def __init__(self, directory: Path, threads: int) -> None:
        self.preprocess = ImagePreprocessor.load(directory / "visual/preprocess_cfg.json")
        self.session = session(directory / "visual/model.onnx", threads)

    def __call__(self, image: Image.Image) -> np.ndarray:
        feeds = {self.session.get_inputs()[0].name: self.preprocess(image)}
        return normalise(self.session.run(None, feeds)[0][0])


class TextualEncoder:
    def __init__(self, directory: Path, threads: int) -> None:
        self.tokenizer = TextTokenizer(directory)
        self.session = session(directory / "textual/model.onnx", threads)

    def _feeds(self, inputs: list[onnxruntime.NodeArg], text: str) -> dict[str, np.ndarray]:
        ids, mask = self.tokenizer(text)
        return {i.name: (mask if "mask" in i.name else ids).astype(DTYPES.get(i.type, np.int32)) for i in inputs}

    def __call__(self, text: str) -> np.ndarray:
        return normalise(self.session.run(None, self._feeds(self.session.get_inputs(), text))[0][0])


class ClipModel:
    def __init__(self, name: str, directory: Path, threads: int) -> None:
        self.name = name
        self.visual = Lazy("search image model", lambda: VisualEncoder(directory, threads))
        self.textual = Lazy("search text model", lambda: TextualEncoder(directory, threads))

    def embed_image(self, image: Image.Image) -> np.ndarray:
        with self.visual.use() as encoder:
            return encoder(image)

    def embed_text(self, text: str) -> np.ndarray:
        with self.textual.use() as encoder:
            return encoder(text)
