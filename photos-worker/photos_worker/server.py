import json
import logging
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from .jobs import encode_vector
from .models import Models

log = logging.getLogger(__name__)
MAX_BODY = 16 * 1024


def create_server(port: int, models: Models, ffmpeg_complete: bool) -> ThreadingHTTPServer:
    class Handler(BaseHTTPRequestHandler):
        timeout = 30

        def _send(self, status: int, body: dict) -> None:
            data = json.dumps(body).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self) -> None:
            if self.path != "/health":
                return self._send(404, {"error": "not found"})
            self._send(
                200,
                {
                    "ok": True,
                    "faces": models.ready("faces"),
                    "search": models.ready("embed"),
                    "model": models.search.name if models.search else None,
                    "ffmpeg": ffmpeg_complete,
                },
            )

        def do_POST(self) -> None:
            if self.path != "/embed-text":
                return self._send(404, {"error": "not found"})
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if not 0 < length <= MAX_BODY:
                    raise ValueError
                text = json.loads(self.rfile.read(length))["text"]
                if not isinstance(text, str) or not text.strip():
                    raise ValueError
            except (ValueError, KeyError, TypeError):
                return self._send(400, {"error": "expected {text}"})
            if not models.search:
                return self._send(503, {"error": "search model is not installed"})
            try:
                vector = models.search.embed_text(text.strip())
            except Exception:
                log.exception("text embedding failed")
                return self._send(500, {"error": "embedding failed"})
            self._send(200, {"embedding": encode_vector(vector), "model": models.search.name})

        def log_message(self, format: str, *args: object) -> None:
            pass

    server = ThreadingHTTPServer(("127.0.0.1", port), Handler)
    server.daemon_threads = True
    return server
