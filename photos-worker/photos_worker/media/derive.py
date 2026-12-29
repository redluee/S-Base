import logging
from pathlib import Path

from ..config import Config
from ..errors import JobError, Stopped
from . import motion
from .colors import colors, tint
from .exif import Metadata, read_metadata
from .ffmpeg import Runner
from .images import load_picture, save_twins
from .probe import parse_probe
from .video import Transcoder

log = logging.getLogger(__name__)


class Deriver:
    def __init__(self, config: Config, transcoder: Transcoder, runner: Runner) -> None:
        self.config = config
        self.transcoder = transcoder
        self.runner = runner

    def derive(self, source: Path, kind: str, output_dir: Path) -> dict:
        output_dir.mkdir(parents=True, exist_ok=True)
        if kind == "video":
            info = parse_probe(self.runner.probe(source), self.config.timezone)
            poster = self.transcoder.poster(source, info)
            save_twins(poster, output_dir)
            self.transcoder.convert(source, output_dir / "video.mp4", info)
            return self._result(poster, info.width, info.height, info.duration_ms, info.meta, False)
        picture = load_picture(source)
        save_twins(picture.image, output_dir)
        live = self._motion(source, output_dir)
        meta = read_metadata(picture.exif)
        return self._result(picture.image, picture.width, picture.height, None, meta, live)

    def _motion(self, source: Path, output_dir: Path) -> bool:
        start = motion.find_video(source)
        if start is None:
            return False
        extracted = output_dir / ".tmp-motion.mp4"
        try:
            motion.extract(source, start, extracted)
            info = parse_probe(self.runner.probe(extracted), self.config.timezone)
            self.transcoder.convert(extracted, output_dir / "live.mp4", info)
        except Stopped:
            raise
        except JobError as error:
            log.warning("motion video of %s skipped: %s", source.name, error)
            return False
        finally:
            extracted.unlink(missing_ok=True)
        return True

    def _result(
        self, image, width: int, height: int, duration_ms: int | None, meta: Metadata, live: bool
    ) -> dict:
        return {
            "width": width,
            "height": height,
            "durationMs": duration_ms,
            "takenAt": meta.taken_at,
            "lat": meta.lat,
            "lon": meta.lon,
            "camera": meta.camera,
            "contentId": meta.content_id,
            "tint": tint(image),
            "colors": colors(image),
            "hasLive": live,
        }
