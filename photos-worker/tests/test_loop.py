import base64
import threading
import time
from dataclasses import replace
from datetime import datetime

import numpy as np
import pytest

from photos_worker.backend import Backend
from photos_worker.config import load_config, parse_hours
from photos_worker.errors import Stopped
from photos_worker.faces.base import Face
from photos_worker.holder import Lazy
from photos_worker.jobs import Handlers
from photos_worker.loop import Lane
from photos_worker.media.ffmpeg import Runner
from photos_worker.models import Models

from .samples import write_jpeg


def lane(config, handlers, types=("derive",)):
    return Lane(types, config, Backend(config.backend_url, config.token, 5), handlers, threading.Event())


def test_derive_job_round_trip(tmp_path, config, handlers, backend):
    backend.add("derive", write_jpeg(tmp_path / "a.jpg"), tmp_path / "out")
    worker = lane(config, handlers)
    assert worker.step() == 0
    assert backend.paths() == ["claim", "jobs/job-1/derive"]
    assert backend.requests[0][1] == {"types": ["derive"], "limit": 1}
    assert backend.requests[1][1]["width"] == 800
    assert worker.step() == 2 and worker.step() == 4


@pytest.mark.parametrize("content,permanent", [(b"garbage", True), (None, False)])
def test_failures_are_reported(tmp_path, config, handlers, backend, content, permanent):
    if content:
        (tmp_path / "a.jpg").write_bytes(content)
    backend.add("derive", tmp_path / "a.jpg", tmp_path / "out")
    lane(config, handlers).step()
    path, body = backend.requests[-1]
    assert path == "jobs/job-1/fail" and body["permanent"] is permanent and body["error"]


def test_rejected_result_is_reported_as_failure(tmp_path, config, handlers, backend):
    backend.statuses["derive"] = 400
    backend.add("derive", write_jpeg(tmp_path / "a.jpg"), tmp_path / "out")
    lane(config, handlers).step()
    assert backend.paths()[-1] == "jobs/job-1/fail"


def test_unclaimable_types_without_models_or_outside_hours(config, handlers):
    assert lane(config, handlers, ("faces", "embed")).claimable() == []
    night = replace(config, hours=((datetime.now().hour + 2) % 24, (datetime.now().hour + 3) % 24))
    handlers.models._faces_ready = True
    assert lane(night, handlers, ("faces",)).claimable() == []
    assert lane(night, handlers, ("derive",)).claimable() == ["derive"]


class OneFace:
    def detect(self, image):
        return [Face(0.1, 0.1, 0.2, 0.2, 0.9, 0.8, np.full(512, 1 / np.sqrt(512), np.float32))]


def test_faces_job_writes_crops(tmp_path, config, capabilities, backend):
    handlers = Handlers(config, capabilities, Runner(threading.Event()), Models(config, faces=OneFace))
    source = write_jpeg(tmp_path / "a.jpg")
    handlers.deriver.derive(source, "image", tmp_path / "out")
    backend.add("faces", source, tmp_path / "out")
    lane(config, handlers, ("faces", "embed")).step()
    face = backend.requests[-1][1]["faces"][0]
    assert len(np.frombuffer(base64.b64decode(face["embedding"]), "<f4")) == 512
    assert (tmp_path / "out/face_0.webp").is_file()


def test_survives_backend_restart(tmp_path, config, handlers, backend):
    source = write_jpeg(tmp_path / "a.jpg")
    worker = lane(config, handlers)
    port = backend.port
    backend.add("derive", source, tmp_path / "out")
    job = worker.backend.claim(["derive"])[0]
    backend.stop()
    assert worker.step() == 2 and worker.step() == 4
    restart = threading.Timer(1, backend.start, args=(port,))
    restart.start()
    worker.process(job)
    assert backend.paths()[-1] == "jobs/job-1/derive"


def test_run_stops(config, handlers):
    worker = lane(config, handlers)
    thread = threading.Thread(target=worker.run)
    thread.start()
    time.sleep(0.3)
    worker.stop.set()
    thread.join(timeout=5)
    assert not thread.is_alive()


def test_runner_is_interrupted_by_stop():
    stop = threading.Event()
    threading.Timer(0.5, stop.set).start()
    started = time.monotonic()
    with pytest.raises(Stopped):
        Runner(stop).run(["sleep", "30"], 60)
    assert time.monotonic() - started < 5


def test_hours():
    night = load_config({"WORKER_HOURS": "23-07"})
    assert night.heavy_allowed(datetime(2024, 1, 1, 23)) and night.heavy_allowed(datetime(2024, 1, 1, 6, 59))
    assert not night.heavy_allowed(datetime(2024, 1, 1, 7)) and not night.heavy_allowed(datetime(2024, 1, 1, 12))
    assert load_config({}).heavy_allowed()
    with pytest.raises(ValueError):
        parse_hours("late")


def test_lazy_holder():
    now = [0.0]
    holder = Lazy("x", object, clock=lambda: now[0])
    with holder.use() as first:
        assert holder.unload_if_idle(0) is False
    now[0] = 5
    assert not holder.unload_if_idle(10)
    now[0] = 11
    assert holder.unload_if_idle(10) and not holder.loaded
    with holder.use() as second:
        assert second is not first
