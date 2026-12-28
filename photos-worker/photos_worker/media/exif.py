import re
import struct
from dataclasses import dataclass

from PIL import Image

EXIF_IFD = 0x8769
GPS_IFD = 0x8825
MAKE = 0x010F
MODEL = 0x0110
DATE_ORIGINAL = 0x9003
DATE_DIGITIZED = 0x9004
MAKER_NOTE = 0x927C
APPLE_CONTENT_ID = 0x0011
DATE_PATTERN = re.compile(r"^(\d{4})[:-](\d\d)[:-](\d\d)[ T](\d\d):(\d\d):(\d\d)")


@dataclass
class Metadata:
    taken_at: str | None = None
    lat: float | None = None
    lon: float | None = None
    camera: str | None = None
    content_id: str | None = None


def _text(value: object) -> str:
    if isinstance(value, bytes):
        value = value.decode("utf-8", "replace")
    return str(value or "").replace("\x00", "").strip()


def wall_clock(value: object) -> str | None:
    match = DATE_PATTERN.match(_text(value))
    if not match:
        return None
    year, month, day, hour, minute, second = match.groups()
    if int(year) < 1971 or not (1 <= int(month) <= 12 and 1 <= int(day) <= 31):
        return None
    if int(hour) > 23 or int(minute) > 59 or int(second) > 59:
        return None
    return f"{year}-{month}-{day}T{hour}:{minute}:{second}"


def camera_name(make: object, model: object) -> str | None:
    make_text, model_text = _text(make), _text(model)
    if not make_text or not model_text:
        return model_text or make_text or None
    if model_text.lower().startswith(make_text.split()[0].lower()):
        return model_text
    return f"{make_text} {model_text}"


def valid_position(lat: float, lon: float) -> tuple[float, float] | None:
    if not (-90 <= lat <= 90 and -180 <= lon <= 180) or (abs(lat) < 1e-6 and abs(lon) < 1e-6):
        return None
    return round(lat, 6), round(lon, 6)


def _degrees(value: object, ref: object) -> float:
    degrees, minutes, seconds = (float(part) for part in value)
    result = degrees + minutes / 60 + seconds / 3600
    return -result if _text(ref).upper() in ("S", "W") else result


def apple_content_id(note: bytes) -> str | None:
    if not note.startswith(b"Apple iOS\x00") or len(note) < 16:
        return None
    order = ">" if note[12:14] == b"MM" else "<"
    try:
        (count,) = struct.unpack_from(f"{order}H", note, 14)
        for index in range(min(count, 256)):
            tag, kind, length, offset = struct.unpack_from(f"{order}HHII", note, 16 + index * 12)
            if tag != APPLE_CONTENT_ID or kind != 2:
                continue
            start = 16 + index * 12 + 8 if length <= 4 else offset
            return _text(note[start : start + length]) or None
    except struct.error:
        return None
    return None


def read_metadata(exif: Image.Exif) -> Metadata:
    detail = exif.get_ifd(EXIF_IFD)
    gps = exif.get_ifd(GPS_IFD)
    meta = Metadata(
        taken_at=wall_clock(detail.get(DATE_ORIGINAL)) or wall_clock(detail.get(DATE_DIGITIZED)),
        camera=camera_name(exif.get(MAKE), exif.get(MODEL)),
    )
    note = detail.get(MAKER_NOTE)
    if isinstance(note, bytes):
        meta.content_id = apple_content_id(note)
    try:
        position = valid_position(_degrees(gps[2], gps.get(1)), _degrees(gps[4], gps.get(3)))
    except (KeyError, TypeError, ValueError, ZeroDivisionError):
        position = None
    if position:
        meta.lat, meta.lon = position
    return meta
