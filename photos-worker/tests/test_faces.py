from pathlib import Path

import numpy as np
import pytest
from PIL import Image

from photos_worker.faces.align import TEMPLATE, align, similarity
from photos_worker.faces.base import Face
from photos_worker.faces.crops import save_crops
from photos_worker.faces.insight import InsightFaceModel, model_files
from photos_worker.faces.quality import pose_score, quality
from photos_worker.faces.scrfd import Detection, decode, suppress

MODELS = Path(__file__).resolve().parent.parent / "models"


def test_decode_one_anchor():
    outputs = []
    for width, fill in ((1, 0.0), (4, 2.0), (10, 0.0)):
        for stride in (8, 16, 32):
            outputs.append(np.full(((64 // stride) ** 2 * 2, width), fill, np.float32))
    outputs[1][2 * 5, 0] = 0.9
    (found,) = decode(outputs, (64, 64))
    assert found.box.tolist() == [-16, -16, 48, 48]
    assert found.points[0].tolist() == [16, 16]


def test_suppress_drops_duplicates_and_contained():
    def make(box, score):
        return Detection(np.array(box, np.float32), score, np.zeros((5, 2)))

    boxes = [make([0, 0, 100, 100], 0.9), make([5, 5, 105, 105], 0.8), make([10, 10, 50, 50], 0.7)]
    assert [d.score for d in suppress([*boxes, make([200, 200, 260, 260], 0.6)])] == [0.9, 0.6]


def test_similarity_recovers_transform():
    angle = 0.3
    rotation = np.array([[np.cos(angle), -np.sin(angle)], [np.sin(angle), np.cos(angle)]])
    moved = TEMPLATE @ rotation.T * 2.5 + [40, 70]
    matrix = similarity(moved, TEMPLATE)
    assert np.allclose(moved @ matrix[:2, :2].T + matrix[:2, 2], TEMPLATE, atol=1e-6)
    assert align(Image.new("RGB", (500, 500)), moved).size == (112, 112)


def test_quality_penalises_small_blurred_and_turned():
    noise = Image.fromarray(np.random.default_rng(1).integers(0, 255, (112, 112, 3), dtype=np.uint8))
    flat = Image.new("RGB", (112, 112), "grey")
    turned = TEMPLATE.copy()
    turned[2, 0] += 18
    assert pose_score(TEMPLATE) > 0.9 > 0.3 > pose_score(turned)
    sharp = quality(200, noise, TEMPLATE)
    assert sharp > 0.9
    assert max(quality(30, noise, TEMPLATE), quality(200, flat, TEMPLATE), quality(200, noise, turned)) < 0.4


def test_crops_stay_inside_image(tmp_path):
    face = Face(0.9, 0.0, 0.1, 0.2, 0.9, 0.5, np.zeros(512, np.float32))
    save_crops(Image.new("RGB", (400, 300)), [face], tmp_path)
    with Image.open(tmp_path / "face_0.webp") as crop:
        assert crop.size == (256, 256)


@pytest.mark.skipif(not all(p.is_file() for p in model_files(MODELS)), reason="face models not downloaded")
def test_real_models_find_nothing_in_blank_image():
    model = InsightFaceModel(MODELS, 2)
    assert model.detect(Image.new("RGB", (1600, 1200), "grey")) == []
    assert np.linalg.norm(model.embed(Image.new("RGB", (112, 112), "grey"))) == pytest.approx(1, abs=1e-5)
