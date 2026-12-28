import struct
from pathlib import Path

import pillow_heif
from PIL import Image

CONTENT_ID = "5B1C0E2A-1111-2222-3333-444455556666"


def apple_maker_note(content_id: str = CONTENT_ID) -> bytes:
    value = content_id.encode() + b"\x00"
    header = b"Apple iOS\x00\x00\x01MM"
    offset = len(header) + 2 + 12 + 4
    entry = struct.pack(">HHII", 0x0011, 2, len(value), offset)
    return header + struct.pack(">H", 1) + entry + b"\x00\x00\x00\x00" + value


def exif(orientation: int = 1) -> Image.Exif:
    data = Image.Exif()
    data[0x010F] = "Apple"
    data[0x0110] = "iPhone 15"
    data[0x0112] = orientation
    data.get_ifd(0x8769).update({0x9003: "2024:06:15 14:30:05", 0x927C: apple_maker_note()})
    data.get_ifd(0x8825).update({1: "N", 2: (52.0, 5.0, 30.0), 3: "E", 4: (5.0, 7.0, 12.0)})
    return data


def two_tone(size: tuple[int, int] = (800, 600)) -> Image.Image:
    image = Image.new("RGB", size, (30, 90, 220))
    image.paste((40, 160, 60), (0, size[1] // 2, size[0], size[1]))
    return image


def write_jpeg(path: Path, orientation: int = 1, size: tuple[int, int] = (800, 600)) -> Path:
    two_tone(size).save(path, "JPEG", exif=exif(orientation).tobytes())
    return path


def write_heic(path: Path) -> Path:
    heif = pillow_heif.from_pillow(two_tone())
    heif.save(path, exif=exif().tobytes(), quality=80)
    return path


def with_xmp(jpeg: bytes, xmp: str) -> bytes:
    payload = b"http://ns.adobe.com/xap/1.0/\x00" + xmp.encode()
    return jpeg[:2] + b"\xff\xe1" + struct.pack(">H", len(payload) + 2) + payload + jpeg[2:]
