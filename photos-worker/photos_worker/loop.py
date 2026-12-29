import logging
import threading
import time

from .backend import Backend, BackendRejected, BackendUnavailable, Job
from .config import Config
from .errors import JobError, Stopped
from .jobs import Handlers

log = logging.getLogger(__name__)
IDLE_DELAY = (2.0, 30.0)
DOWN_DELAY = (2.0, 60.0)
SUBMIT_SECONDS = 600


class Lane:
    def __init__(
        self,
        types: tuple[str, ...],
        config: Config,
        backend: Backend,
        handlers: Handlers,
        stop: threading.Event,
    ) -> None:
        self.types = types
        self.config = config
        self.backend = backend
        self.handlers = handlers
        self.stop = stop
        self._idle = IDLE_DELAY[0]
        self._down = DOWN_DELAY[0]

    def claimable(self) -> list[str]:
        return [
            kind
            for kind in self.types
            if (kind == "derive" or self.config.heavy_allowed()) and self.handlers.models.ready(kind)
        ]

    def step(self) -> float:
        types = self.claimable()
        if not types:
            return IDLE_DELAY[1]
        try:
            jobs = self.backend.claim(types)
        except (BackendUnavailable, BackendRejected) as error:
            delay, self._down = self._down, min(self._down * 2, DOWN_DELAY[1])
            log.warning("cannot claim jobs, retrying in %.0fs: %s", delay, error)
            return delay
        self._down = DOWN_DELAY[0]
        if not jobs:
            delay, self._idle = self._idle, min(self._idle * 2, IDLE_DELAY[1])
            return delay
        self._idle = IDLE_DELAY[0]
        for job in jobs:
            self.process(job)
        return 0.0

    def process(self, job: Job) -> None:
        started = time.monotonic()
        try:
            result = self.handlers.handle(job)
        except Stopped:
            self._report(job, "worker stopped during the job", False)
            return
        except JobError as error:
            log.warning("%s %s failed: %s", job.type, job.asset_id, error)
            self._report(job, str(error), error.permanent)
            return
        except Exception as error:
            log.exception("%s %s crashed", job.type, job.asset_id)
            self._report(job, f"{type(error).__name__}: {error}", False)
            return
        log.info("%s %s done in %.1fs", job.type, job.asset_id, time.monotonic() - started)
        try:
            self._deliver(lambda: self.backend.complete(job, result))
        except BackendRejected as error:
            log.warning("backend rejected the result of %s: %s", job.id, error)
            if error.status in (400, 422):
                self._report(job, f"result rejected: {error}", False)

    def _report(self, job: Job, message: str, permanent: bool) -> None:
        try:
            self._deliver(lambda: self.backend.fail(job, message, permanent))
        except BackendRejected as error:
            log.warning("backend rejected the failure of %s: %s", job.id, error)

    def _deliver(self, send) -> None:
        deadline = time.monotonic() + SUBMIT_SECONDS
        delay = DOWN_DELAY[0]
        while True:
            try:
                send()
                return
            except BackendUnavailable as error:
                if time.monotonic() >= deadline or self.stop.is_set():
                    log.error("giving up on reporting, the job will be claimed again: %s", error)
                    return
                log.warning("backend unreachable, retrying in %.0fs: %s", delay, error)
                self.stop.wait(delay)
                delay = min(delay * 2, DOWN_DELAY[1])

    def run(self) -> None:
        while not self.stop.is_set():
            try:
                delay = self.step()
            except Exception:
                log.exception("worker loop error")
                delay = DOWN_DELAY[1]
            self.stop.wait(delay)
