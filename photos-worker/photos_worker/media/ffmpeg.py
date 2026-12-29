import json
import logging
import subprocess
import threading
from dataclasses import dataclass
from pathlib import Path

from ..errors import CorruptFile, JobError, Stopped

log = logging.getLogger(__name__)
INSTALL_HINT = (
    "ffmpeg lacks H.264/HEVC support (Fedora ships ffmpeg-free). Install the full build from RPM Fusion: "
    "sudo dnf install https://mirrors.rpmfusion.org/free/fedora/rpmfusion-free-release-$(rpm -E %fedora).noarch.rpm && "
    "sudo dnf swap ffmpeg-free ffmpeg --allowerasing && sudo dnf install intel-media-driver"
)
CORRUPT_MARKERS = ("Invalid data found when processing input", "moov atom not found", "EBML header parsing failed")


@dataclass(frozen=True)
class Capabilities:
    available: bool
    decoders: frozenset[str]
    encoders: frozenset[str]
    filters: frozenset[str]

    @property
    def complete(self) -> bool:
        return self.available and {"h264", "hevc"} <= self.decoders and "libx264" in self.encoders


def _names(output: str) -> frozenset[str]:
    lines = (line.split() for line in output.splitlines())
    return frozenset(parts[1] for parts in lines if len(parts) >= 2)


def detect() -> Capabilities:
    try:
        lists = [
            subprocess.run(["ffmpeg", "-hide_banner", flag], capture_output=True, text=True, timeout=30).stdout
            for flag in ("-decoders", "-encoders", "-filters")
        ]
        subprocess.run(["ffprobe", "-version"], capture_output=True, check=True, timeout=30)
    except (OSError, subprocess.SubprocessError):
        log.error("ffmpeg/ffprobe not found. %s", INSTALL_HINT)
        return Capabilities(False, frozenset(), frozenset(), frozenset())
    capabilities = Capabilities(True, *(_names(text) for text in lists))
    if not capabilities.complete:
        log.error(INSTALL_HINT)
    return capabilities


class Runner:
    def __init__(self, stop: threading.Event) -> None:
        self.stop = stop

    def run(self, command: list[str], timeout: float) -> bytes:
        if self.stop.is_set():
            raise Stopped("worker is stopping")
        try:
            process = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        except OSError as error:
            raise JobError(f"cannot start {command[0]}: {error.strerror}") from error
        waited = 0.0
        while True:
            try:
                out, err = process.communicate(timeout=1)
                break
            except subprocess.TimeoutExpired:
                waited += 1
                if self.stop.is_set() or waited >= timeout:
                    process.kill()
                    process.communicate()
                    if self.stop.is_set():
                        raise Stopped("worker is stopping") from None
                    raise JobError(f"{command[0]} timed out") from None
        if process.returncode != 0:
            message = err.decode("utf-8", "replace").strip()[-600:]
            if any(marker in message for marker in CORRUPT_MARKERS):
                raise CorruptFile(f"damaged video: {message}")
            raise JobError(f"{command[0]} failed: {message}")
        return out

    def probe(self, path: Path) -> dict:
        if not path.is_file():
            raise JobError(f"source file missing: {path.name}")
        out = self.run(
            ["ffprobe", "-v", "error", "-print_format", "json", "-show_format", "-show_streams", str(path)], 120
        )
        return json.loads(out)
