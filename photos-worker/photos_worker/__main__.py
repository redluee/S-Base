import argparse
import logging
import os
import shutil
import signal
import subprocess
import sys
import threading

from .backend import Backend
from .config import load_config
from .jobs import Handlers
from .loop import Lane
from .media.ffmpeg import Runner, detect
from .models import Models
from .server import create_server
from .setup_models import SetupError, setup

log = logging.getLogger("photos_worker")


def lower_priority() -> None:
    os.nice(max(0, 19 - os.nice(0)))
    if shutil.which("ionice"):
        subprocess.run(["ionice", "-c", "3", "-p", str(os.getpid())], check=False, capture_output=True)


def run() -> int:
    config = load_config()
    if not config.token:
        log.error("PHOTOS_WORKER_TOKEN is not set")
        return 2
    lower_priority()
    stop = threading.Event()
    for signum in (signal.SIGTERM, signal.SIGINT):
        signal.signal(signum, lambda *_: stop.set())
    capabilities = detect()
    models = Models(config)
    for kind, name in (("faces", "face"), ("embed", "search")):
        if not models.ready(kind):
            log.warning("%s model missing, %s jobs are not claimed (run: python -m photos_worker setup)", name, kind)
    handlers = Handlers(config, capabilities, Runner(stop), models)
    backend = Backend(config.backend_url, config.token)
    server = create_server(config.port, models, capabilities.complete)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    lanes = [
        threading.Thread(target=Lane(types, config, backend, handlers, stop).run, daemon=True)
        for types in (("derive",), ("faces", "embed"))
    ]
    for lane in lanes:
        lane.start()
    log.info("worker started, backend %s, port %d", config.backend_url, config.port)
    while not stop.wait(15):
        models.unload_idle()
    log.info("stopping")
    server.shutdown()
    for lane in lanes:
        lane.join(timeout=60)
    return 0


def main() -> int:
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(name)s: %(message)s")
    parser = argparse.ArgumentParser(prog="photos_worker")
    parser.add_argument("command", nargs="?", default="run", choices=("run", "setup"))
    parser.add_argument("--skip-search", action="store_true", help="setup: only download the face models")
    args = parser.parse_args()
    if args.command == "run":
        return run()
    try:
        setup(load_config(), args.skip_search)
    except (SetupError, OSError) as error:
        log.error("setup failed: %s", error)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
