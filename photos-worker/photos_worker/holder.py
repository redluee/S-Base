import ctypes
import gc
import logging
import threading
import time
from collections.abc import Callable, Iterator
from contextlib import contextmanager
from typing import Generic, TypeVar

T = TypeVar("T")
log = logging.getLogger(__name__)


def release_memory() -> None:
    gc.collect()
    try:
        ctypes.CDLL(None).malloc_trim(0)
    except (OSError, AttributeError):
        pass


class Lazy(Generic[T]):
    def __init__(self, name: str, factory: Callable[[], T], clock: Callable[[], float] = time.monotonic) -> None:
        self.name = name
        self._factory = factory
        self._clock = clock
        self._lock = threading.Lock()
        self._value: T | None = None
        self._used = 0.0

    @property
    def loaded(self) -> bool:
        return self._value is not None

    @contextmanager
    def use(self) -> Iterator[T]:
        with self._lock:
            if self._value is None:
                log.info("loading %s", self.name)
                self._value = self._factory()
            try:
                yield self._value
            finally:
                self._used = self._clock()

    def unload_if_idle(self, idle_seconds: float) -> bool:
        if not self._lock.acquire(blocking=False):
            return False
        try:
            if self._value is None or self._clock() - self._used < idle_seconds:
                return False
            log.info("unloading %s", self.name)
            self._value = None
        finally:
            self._lock.release()
        release_memory()
        return True
