import base64
import json
import threading
import urllib.error
import urllib.request

import numpy as np
import pytest
from PIL import Image

from photos_worker.models import Models
from photos_worker.search.labels import Concept, Labeller, load_concepts, select
from photos_worker.search.layout import model_dir
from photos_worker.search.preprocess import ImagePreprocessor
from photos_worker.server import create_server
from photos_worker.setup_models import wanted

from . import fake_models


@pytest.fixture
def models(config):
    fake_models.write(model_dir(config.models_dir, config.search_model))
    return Models(config)


def test_preprocess_center_crops_and_normalises():
    image = Image.new("RGB", (40, 20), "white")
    pixels = ImagePreprocessor({"size": 8, "mean": [0.5] * 3, "std": [0.5] * 3})(image)
    assert pixels.shape == (1, 3, 8, 8) and pixels.dtype == np.float32 and np.allclose(pixels, 1)


def test_model_embeds_and_unloads(models):
    assert models.ready("embed")
    text = models.search.embed_text("  een   hond ")
    assert np.allclose(text, [1, 0, 0, 0])
    image = models.search.embed_image(Image.new("RGB", (50, 30), (255, 0, 0)))
    assert image.shape == (4,) and np.linalg.norm(image) == pytest.approx(1)
    assert models.search.textual.loaded
    models.idle_seconds = 0
    models.unload_idle()
    assert not models.search.textual.loaded and not models.search.visual.loaded


def test_labels_are_cached(models, tmp_path):
    concepts = [Concept("hond", "dog"), Concept("taart", "cake")] + [Concept(f"x{i}", f"y{i}") for i in range(20)]
    labeller = Labeller(models.search, tmp_path, concepts)
    assert labeller.labels(np.array([1, 0, 0, 0], np.float32)) == [{"nl": "hond", "en": "dog"}]
    assert labeller.cache.is_file()
    again = Labeller(models.search, tmp_path, concepts)
    assert np.allclose(again.vectors(), labeller.vectors())


def test_select_is_relative_and_bounded():
    similarities = np.zeros(200)
    similarities[:12] = 0.3
    assert len(select(similarities)) == 8
    assert select(np.full(200, 0.2)) == []


def test_concepts():
    concepts = load_concepts()
    assert 240 <= len(concepts) <= 320 and len({c.nl for c in concepts}) == len(concepts)


def test_setup_file_filter():
    assert wanted("visual/model.onnx") and wanted("textual/model.onnx.data") and wanted("config.json")
    assert not wanted("visual/model.armnn") and not wanted("README.md") and not wanted("textual/rknpu/a.rknn")


def request(url, body=None):
    data = json.dumps(body).encode() if body is not None else None
    with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(url, data, timeout=10) as response:
        return json.load(response)


@pytest.fixture
def serve():
    servers = []

    def start(models):
        server = create_server(0, models, True)
        servers.append(server)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        return f"http://127.0.0.1:{server.server_address[1]}"

    yield start
    for server in servers:
        server.shutdown()
        server.server_close()


def test_server(models, serve):
    url = serve(models)
    assert request(f"{url}/health")["search"] is True
    reply = request(f"{url}/embed-text", {"text": "taart"})
    assert np.frombuffer(base64.b64decode(reply["embedding"]), "<f4").tolist() == [0, 1, 0, 0]
    assert reply["model"].startswith("immich-app/")
    with pytest.raises(urllib.error.HTTPError) as bad:
        request(f"{url}/embed-text", {"text": ""})
    assert bad.value.code == 400


def test_server_without_search_model(config, serve):
    url = serve(Models(config))
    assert request(f"{url}/health") == {"ok": True, "faces": False, "search": False, "model": None, "ffmpeg": True}
    with pytest.raises(urllib.error.HTTPError) as missing:
        request(f"{url}/embed-text", {"text": "hond"})
    assert missing.value.code == 503
