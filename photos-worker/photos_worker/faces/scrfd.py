from dataclasses import dataclass

import numpy as np
from PIL import Image

STRIDES = (8, 16, 32)
SCORE_THRESHOLD = 0.5


@dataclass
class Detection:
    box: np.ndarray
    score: float
    points: np.ndarray


def decode(outputs: list[np.ndarray], size: tuple[int, int]) -> list[Detection]:
    height, width = size
    detections: list[Detection] = []
    for level, stride in enumerate(STRIDES):
        scores = outputs[level].reshape(-1)
        boxes = outputs[level + 3].reshape(-1, 4) * stride
        points = outputs[level + 6].reshape(-1, 10) * stride
        ys, xs = np.mgrid[0 : height // stride, 0 : width // stride]
        anchors = np.stack([xs, ys], axis=-1).reshape(-1, 2).astype(np.float32) * stride
        anchors = np.repeat(anchors, len(scores) // len(anchors), axis=0)
        for index in np.flatnonzero(scores >= SCORE_THRESHOLD):
            x, y = anchors[index]
            left, top, right, bottom = boxes[index]
            box = np.array([x - left, y - top, x + right, y + bottom], dtype=np.float32)
            marks = points[index].reshape(5, 2) + anchors[index]
            detections.append(Detection(box, float(scores[index]), marks))
    return detections


def overlap(a: np.ndarray, b: np.ndarray) -> tuple[float, float]:
    width = max(0.0, min(a[2], b[2]) - max(a[0], b[0]))
    height = max(0.0, min(a[3], b[3]) - max(a[1], b[1]))
    inter = width * height
    area_a, area_b = (a[2] - a[0]) * (a[3] - a[1]), (b[2] - b[0]) * (b[3] - b[1])
    if inter <= 0:
        return 0.0, 0.0
    return float(inter / (area_a + area_b - inter)), float(inter / min(area_a, area_b))


def suppress(detections: list[Detection]) -> list[Detection]:
    kept: list[Detection] = []
    for candidate in sorted(detections, key=lambda d: -d.score):
        overlaps = (overlap(candidate.box, other.box) for other in kept)
        if not any(iou > 0.4 or contained > 0.75 for iou, contained in overlaps):
            kept.append(candidate)
    return kept


def detect_scaled(session, image: Image.Image, edge: int) -> list[Detection]:
    scale = min(1.0, edge / max(image.size))
    resized = image.resize((max(1, round(image.width * scale)), max(1, round(image.height * scale))))
    height, width = (-(-side // 32) * 32 for side in (resized.height, resized.width))
    canvas = np.zeros((height, width, 3), np.float32)
    canvas[: resized.height, : resized.width] = (np.asarray(resized, np.float32) - 127.5) / 128
    blob = canvas.transpose(2, 0, 1)[None]
    outputs = session.run(None, {session.get_inputs()[0].name: blob})
    detections = decode(outputs, (height, width))
    for detection in detections:
        detection.box /= scale
        detection.points /= scale
    return detections


def tiles(width: int, height: int) -> list[tuple[int, int, int, int]]:
    w, h = round(width * 0.6), round(height * 0.6)
    return [(x, y, x + w, y + h) for y in (0, height - h) for x in (0, width - w)]


def detect_all(session, image: Image.Image) -> list[Detection]:
    found = detect_scaled(session, image, 640)
    if max(image.size) <= 800:
        return suppress(found)
    found = suppress(found + detect_scaled(session, image, 1280))
    if len(found) >= 4:
        for left, top, right, bottom in tiles(*image.size):
            crop = image.crop((left, top, right, bottom))
            for detection in detect_scaled(session, crop, 960):
                cut = (
                    detection.box[0] < 2 and left > 0,
                    detection.box[1] < 2 and top > 0,
                    detection.box[2] > crop.width - 2 and right < image.width,
                    detection.box[3] > crop.height - 2 and bottom < image.height,
                )
                if any(cut):
                    continue
                detection.box += np.array([left, top, left, top], np.float32)
                detection.points += np.array([left, top], np.float32)
                found.append(detection)
        found = suppress(found)
    return found
