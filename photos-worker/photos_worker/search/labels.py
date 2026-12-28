import hashlib
import logging
import os
from dataclasses import dataclass
from pathlib import Path

import numpy as np

from ..constants import MAX_LABELS
from .base import ImageTextModel

log = logging.getLogger(__name__)
CONCEPTS = Path(__file__).with_name("concepts.txt")
LOGIT_SCALE = 100.0
MIN_PROBABILITY = 0.04
RELATIVE_PROBABILITY = 0.15
MIN_DEVIATIONS = 2.5


@dataclass(frozen=True)
class Concept:
    nl: str
    en: str


def load_concepts(path: Path = CONCEPTS) -> list[Concept]:
    pairs = (entry.split("|") for line in path.read_text().splitlines() for entry in line.split(";") if entry.strip())
    return [Concept(nl.strip(), en.strip()) for nl, en in pairs]


def select(similarities: np.ndarray) -> list[int]:
    logits = similarities * LOGIT_SCALE
    probabilities = np.exp(logits - logits.max())
    probabilities /= probabilities.sum()
    deviation = similarities.std()
    if deviation < 1e-6:
        return []
    scores = (similarities - similarities.mean()) / deviation
    threshold = max(MIN_PROBABILITY, RELATIVE_PROBABILITY * float(probabilities.max()))
    order = np.argsort(-similarities)
    return [int(i) for i in order if probabilities[i] >= threshold and scores[i] >= MIN_DEVIATIONS][:MAX_LABELS]


class Labeller:
    def __init__(self, model: ImageTextModel, cache_dir: Path, concepts: list[Concept] | None = None) -> None:
        self.model = model
        self.concepts = concepts or load_concepts()
        digest = hashlib.sha256(repr((model.name, self.concepts)).encode()).hexdigest()[:16]
        self.cache = cache_dir / f"labels-{digest}.npy"
        self._vectors: np.ndarray | None = None

    def vectors(self) -> np.ndarray:
        if self._vectors is None:
            if self.cache.is_file():
                self._vectors = np.load(self.cache, allow_pickle=False)
            else:
                log.info("computing %d label vectors", len(self.concepts))
                rows = []
                for concept in self.concepts:
                    row = self.model.embed_text(f"een foto van {concept.nl}") + self.model.embed_text(
                        f"a photo of {concept.en}"
                    )
                    rows.append(row / (np.linalg.norm(row) + 1e-12))
                self._vectors = np.stack(rows).astype(np.float32)
                self.cache.parent.mkdir(parents=True, exist_ok=True)
                temp = self.cache.with_suffix(".tmp.npy")
                np.save(temp, self._vectors)
                os.replace(temp, self.cache)
        return self._vectors

    def labels(self, embedding: np.ndarray) -> list[dict[str, str]]:
        chosen = select(self.vectors() @ embedding)
        return [{"nl": self.concepts[i].nl, "en": self.concepts[i].en} for i in chosen]
