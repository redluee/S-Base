import json
import subprocess
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import pytest

from photos_worker.config import load_config
from photos_worker.jobs import Handlers
from photos_worker.media.ffmpeg import Runner, detect
from photos_worker.models import Models


class FakeBackend:
    def __init__(self) -> None:
        self.jobs: list[dict] = []
        self.requests: list[tuple[str, dict]] = []
        self.statuses: dict[str, int] = {}
        backend = self

        class Handler(BaseHTTPRequestHandler):
            def do_POST(self) -> None:
                body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
                path = self.path.removeprefix("/api/photos/worker/")
                authorised = self.headers["Authorization"] == "Bearer test-token"
                status = backend.statuses.get(path.split("/")[-1], 200) if authorised else 401
                reply: dict = {"success": True}
                if status == 200 and path == "claim":
                    matching = [j for j in backend.jobs if j["type"] in body["types"]][: body["limit"]]
                    for job in matching:
                        backend.jobs.remove(job)
                    reply = {"jobs": matching}
                backend.requests.append((path, body))
                data = json.dumps(reply).encode()
                self.send_response(status)
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

            def log_message(self, format: str, *args: object) -> None:
                pass

        self.handler = Handler
        self.server: ThreadingHTTPServer | None = None
        self.port = 0

    def start(self, port: int = 0) -> None:
        self.server = ThreadingHTTPServer(("127.0.0.1", port), self.handler)
        self.port = self.server.server_address[1]
        threading.Thread(target=self.server.serve_forever, daemon=True).start()

    @property
    def url(self) -> str:
        return f"http://127.0.0.1:{self.port}"

    def stop(self) -> None:
        if self.server:
            self.server.shutdown()
            self.server.server_close()
            self.server = None

    def add(self, type: str, source: Path, output: Path, kind: str = "image", id: str = "job-1") -> None:
        self.jobs.append(
            {
                "id": id,
                "type": type,
                "assetId": f"asset-{id}",
                "kind": kind,
                "ext": source.suffix[1:],
                "originalName": source.name,
                "sourcePath": str(source),
                "outputDir": str(output),
            }
        )

    def paths(self) -> list[str]:
        return [path for path, _ in self.requests]


@pytest.fixture
def backend():
    fake = FakeBackend()
    fake.start()
    yield fake
    fake.stop()


@pytest.fixture
def config(tmp_path, backend):
    return load_config(
        {
            "PHOTOS_WORKER_TOKEN": "test-token",
            "PHOTOS_BACKEND_URL": backend.url,
            "PHOTOS_MODELS_DIR": str(tmp_path / "models"),
            "PHOTOS_VIDEO_ENCODER": "software",
        }
    )


@pytest.fixture(scope="session")
def capabilities():
    return detect()


@pytest.fixture
def handlers(config, capabilities):
    return Handlers(config, capabilities, Runner(threading.Event()), Models(config))


@pytest.fixture
def ffmpeg(capabilities):
    if not capabilities.complete:
        pytest.skip("ffmpeg with H.264/HEVC is not available")

    def run(*arguments: str) -> None:
        subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", *arguments], check=True)

    return run
