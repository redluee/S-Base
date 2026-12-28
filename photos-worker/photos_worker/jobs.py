import base64
from pathlib import Path

import numpy as np
from PIL import Image

from .backend import Job
from .config import Config
from .errors import JobError
from .faces.crops import save_crops
from .media.derive import Deriver
from .media.ffmpeg import Capabilities, Runner
from .media.images import load_picture
from .media.probe import parse_probe
from .media.video import Transcoder
from .models import Models


def encode_vector(vector: np.ndarray) -> str:
    return base64.b64encode(np.asarray(vector, dtype="<f4").tobytes()).decode("ascii")


class Handlers:
    def __init__(self, config: Config, capabilities: Capabilities, runner: Runner, models: Models) -> None:
        self.config = config
        self.runner = runner
        self.models = models
        self.transcoder = Transcoder(config, capabilities, runner)
        self.deriver = Deriver(config, self.transcoder, runner)

    def handle(self, job: Job) -> dict:
        source, output = Path(job.source_path), Path(job.output_dir)
        if output.resolve() == source.resolve().parent:
            raise JobError("refusing to write next to the originals")
        if job.type == "derive":
            return self.deriver.derive(source, job.kind, output)
        if job.type == "faces":
            return self._faces(self._picture(job), output)
        if job.type == "embed":
            return self._embed(self._picture(job))
        raise JobError(f"unknown job type {job.type}")

    def _picture(self, job: Job) -> Image.Image:
        screen = Path(job.output_dir) / "screen.webp"
        if screen.is_file():
            return load_picture(screen).image
        source = Path(job.source_path)
        if job.kind != "video":
            return load_picture(source).image
        info = parse_probe(self.runner.probe(source), self.config.timezone)
        return self.transcoder.poster(source, info)

    def _faces(self, image: Image.Image, output: Path) -> dict:
        with self.models.faces.use() as model:
            faces = model.detect(image)
        save_crops(image, faces, output)
        return {
            "faces": [
                {
                    "x": face.x,
                    "y": face.y,
                    "w": face.w,
                    "h": face.h,
                    "score": face.score,
                    "quality": face.quality,
                    "embedding": encode_vector(face.embedding),
                }
                for face in faces
            ]
        }

    def _embed(self, image: Image.Image) -> dict:
        if not self.models.search or not self.models.labeller:
            raise JobError("search model is not installed")
        embedding = self.models.search.embed_image(image)
        return {"embedding": encode_vector(embedding), "labels": self.models.labeller.labels(embedding)}
