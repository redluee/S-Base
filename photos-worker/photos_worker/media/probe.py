import re
from dataclasses import dataclass
from datetime import datetime, timezone
from zoneinfo import ZoneInfo

from ..errors import CorruptFile
from .exif import Metadata, camera_name, valid_position, wall_clock

ISO6709 = re.compile(r"^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)")
HDR_TRANSFERS = ("smpte2084", "arib-std-b67")
COLOR_TAGS = {
    "color_space": "matrix_coefficients",
    "color_primaries": "colour_primaries",
    "color_transfer": "transfer_characteristics",
}


@dataclass
class VideoInfo:
    index: int
    width: int
    height: int
    duration_ms: int | None
    codec: str
    pix_fmt: str
    bit_rate: int
    hdr: bool
    reserved_colors: tuple[str, ...]
    audio_codec: str | None
    audio_index: int | None
    meta: Metadata


def _rotation(stream: dict) -> int:
    for side in stream.get("side_data_list", []):
        if "rotation" in side:
            return int(float(side["rotation"])) % 360
    return int(float(stream.get("tags", {}).get("rotate", 0))) % 360


def local_time(tags: dict[str, str], zone: str) -> str | None:
    apple = tags.get("com.apple.quicktime.creationdate")
    if apple and re.search(r"[+-]\d\d:?\d\d$", apple):
        return wall_clock(apple)
    value = tags.get("creation_time") or apple
    if not value:
        return None
    try:
        moment = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None
    if moment.year < 1990:
        return None
    if moment.tzinfo is None:
        moment = moment.replace(tzinfo=timezone.utc)
    return moment.astimezone(ZoneInfo(zone)).strftime("%Y-%m-%dT%H:%M:%S")


def parse_probe(data: dict, zone: str) -> VideoInfo:
    streams = data.get("streams", [])
    video = next(
        (s for s in streams if s.get("codec_type") == "video" and not s.get("disposition", {}).get("attached_pic")),
        None,
    )
    if not video or not video.get("width") or not video.get("height"):
        raise CorruptFile("no video stream")
    audio = next((s for s in streams if s.get("codec_type") == "audio" and s.get("codec_name") != "none"), None)
    container = data.get("format", {})
    tags = {key.lower(): str(value) for key, value in container.get("tags", {}).items()}
    width, height = int(video["width"]), int(video["height"])
    ratio = video.get("sample_aspect_ratio", "1:1")
    if re.match(r"^[1-9]\d*:[1-9]\d*$", ratio):
        numerator, denominator = (int(part) for part in ratio.split(":"))
        width = round(width * numerator / denominator)
    if _rotation(video) in (90, 270):
        width, height = height, width
    duration = container.get("duration") or video.get("duration")
    meta = Metadata(
        taken_at=local_time(tags, zone),
        camera=camera_name(
            tags.get("com.apple.quicktime.make") or tags.get("com.android.manufacturer"),
            tags.get("com.apple.quicktime.model") or tags.get("com.android.model"),
        ),
        content_id=tags.get("com.apple.quicktime.content.identifier"),
    )
    location = ISO6709.match(tags.get("com.apple.quicktime.location.iso6709") or tags.get("location") or "")
    position = valid_position(float(location[1]), float(location[2])) if location else None
    if position:
        meta.lat, meta.lon = position
    return VideoInfo(
        index=int(video["index"]),
        width=width,
        height=height,
        duration_ms=round(float(duration) * 1000) if duration else None,
        codec=video.get("codec_name", ""),
        pix_fmt=video.get("pix_fmt", ""),
        bit_rate=int(video.get("bit_rate") or container.get("bit_rate") or 0),
        hdr=video.get("color_transfer") in HDR_TRANSFERS,
        reserved_colors=tuple(option for tag, option in COLOR_TAGS.items() if video.get(tag) == "reserved"),
        audio_codec=audio.get("codec_name") if audio else None,
        audio_index=int(audio["index"]) if audio else None,
        meta=meta,
    )
