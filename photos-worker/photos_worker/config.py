import os
from collections.abc import Mapping
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_SEARCH_MODEL = "immich-app/XLM-Roberta-Base-ViT-B-32__laion5b_s13b_b90k"


def parse_hours(value: str) -> tuple[int, int] | None:
    value = value.strip()
    if not value:
        return None
    try:
        start, end = (int(part) for part in value.split("-"))
    except ValueError:
        raise ValueError(f"WORKER_HOURS must look like 23-07, got {value!r}") from None
    if not (0 <= start <= 23 and 0 <= end <= 24):
        raise ValueError(f"WORKER_HOURS out of range: {value!r}")
    return start, end


@dataclass(frozen=True)
class Config:
    token: str
    backend_url: str
    port: int
    models_dir: Path
    search_model: str
    threads: int
    ffmpeg_threads: int
    idle_seconds: int
    hours: tuple[int, int] | None
    video_encoder: str
    timezone: str
    vaapi_device: str

    def heavy_allowed(self, now: datetime | None = None) -> bool:
        if self.hours is None:
            return True
        start, end = self.hours
        hour = (now or datetime.now()).hour
        if start == end:
            return True
        return start <= hour < end if start < end else hour >= start or hour < end


def load_config(env: Mapping[str, str] = os.environ) -> Config:
    def get(name: str, default: str) -> str:
        return env.get(name) or default

    encoder = get("PHOTOS_VIDEO_ENCODER", "auto")
    if encoder not in ("auto", "software", "vaapi", "qsv"):
        raise ValueError(f"PHOTOS_VIDEO_ENCODER must be auto, software, vaapi or qsv, got {encoder!r}")
    return Config(
        token=get("PHOTOS_WORKER_TOKEN", ""),
        backend_url=get("PHOTOS_BACKEND_URL", "http://127.0.0.1:3001").rstrip("/"),
        port=int(get("PHOTOS_WORKER_PORT", "3003")),
        models_dir=Path(get("PHOTOS_MODELS_DIR", str(ROOT / "models"))),
        search_model=get("PHOTOS_SEARCH_MODEL", DEFAULT_SEARCH_MODEL),
        threads=int(get("PHOTOS_WORKER_THREADS", "2")),
        ffmpeg_threads=int(get("PHOTOS_FFMPEG_THREADS", "4")),
        idle_seconds=int(get("PHOTOS_MODEL_IDLE_SECONDS", "600")),
        hours=parse_hours(env.get("PHOTOS_WORKER_HOURS") or env.get("WORKER_HOURS") or ""),
        video_encoder=encoder,
        timezone=get("PHOTOS_TIMEZONE", "Europe/Amsterdam"),
        vaapi_device=get("PHOTOS_VAAPI_DEVICE", "/dev/dri/renderD128"),
    )
