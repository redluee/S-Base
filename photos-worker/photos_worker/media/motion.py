import re
from pathlib import Path

HEAD_BYTES = 2 * 1024 * 1024
ITEM = re.compile(rb"<Container:Item\b([^>]*)>")
ATTRIBUTE = re.compile(rb"Item:(\w+)=\"([^\"]*)\"")
MICRO = re.compile(rb"GCamera:MicroVideoOffset(?:=\"|>)(\d+)")
SAMSUNG_MARKER = b"MotionPhoto_Data"


def _offsets_from_end(head: bytes) -> list[int]:
    offsets = []
    items = [dict(ATTRIBUTE.findall(match)) for match in ITEM.findall(head)]
    for index, item in enumerate(items):
        if item.get(b"Semantic") != b"MotionPhoto" or not item.get(b"Length", b"").isdigit():
            continue
        trailing = sum(int(other.get(b"Length", b"0") or 0) for other in items[index + 1 :])
        padding = int(item.get(b"Padding", b"0") or 0)
        offsets.append(int(item[b"Length"]) + padding + trailing)
        offsets.append(int(item[b"Length"]))
    offsets.extend(int(value) for value in MICRO.findall(head))
    return offsets


def find_video(path: Path) -> int | None:
    size = path.stat().st_size
    with path.open("rb") as file:
        head = file.read(HEAD_BYTES)

        def starts_video(position: int) -> bool:
            if not 0 < position < size - 8:
                return False
            file.seek(position + 4)
            return file.read(4) == b"ftyp"

        for offset in _offsets_from_end(head):
            if starts_video(size - offset):
                return size - offset
        if b"ftyp" not in head[:12] and size <= 64 * 1024 * 1024:
            file.seek(0)
            data = file.read()
            marker = data.rfind(SAMSUNG_MARKER)
            if marker >= 0 and starts_video(marker + len(SAMSUNG_MARKER)):
                return marker + len(SAMSUNG_MARKER)
    return None


def extract(path: Path, start: int, target: Path) -> None:
    with path.open("rb") as source, target.open("wb") as output:
        source.seek(start)
        while chunk := source.read(1024 * 1024):
            output.write(chunk)
