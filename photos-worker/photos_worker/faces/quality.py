import numpy as np
from PIL import Image


def size_score(side: float) -> float:
    return float(np.clip((side - 24) / (80 - 24), 0, 1))


def sharpness_score(aligned: Image.Image) -> float:
    grey = np.asarray(aligned.convert("L"), np.float32)[16:96, 16:96]
    laplacian = grey[:-2, 1:-1] + grey[2:, 1:-1] + grey[1:-1, :-2] + grey[1:-1, 2:] - 4 * grey[1:-1, 1:-1]
    return float(np.clip((float(laplacian.var()) - 8) / (60 - 8), 0, 1))


def pose_score(points: np.ndarray) -> float:
    left_eye, right_eye, nose, left_mouth, right_mouth = points.astype(np.float64)
    axis = right_eye - left_eye
    distance = float(np.linalg.norm(axis))
    if distance < 1e-3:
        return 0.0
    axis /= distance
    down = np.array([-axis[1], axis[0]])
    eyes, mouth = (left_eye + right_eye) / 2, (left_mouth + right_mouth) / 2
    yaw = abs(float((nose - (eyes + mouth) / 2) @ axis)) / distance
    height = float((mouth - eyes) @ down)
    pitch = abs(float((nose - eyes) @ down) / height - 0.55) if height > 1e-3 else 1.0
    frontal = np.clip(1 - max(0.0, yaw - 0.08) / 0.45, 0, 1) * np.clip(1 - max(0.0, pitch - 0.15) / 0.45, 0, 1)
    return float(frontal * np.clip(distance / height if height > 1e-3 else 0, 0.2, 0.6) / 0.6)


def confidence_score(score: float) -> float:
    return float(np.clip((score - 0.55) / 0.3, 0.15, 1))


def quality(side: float, aligned: Image.Image, points: np.ndarray, score: float = 1.0) -> float:
    parts = (size_score(side), sharpness_score(aligned), pose_score(points))
    return float(np.prod([0.15 + 0.85 * part for part in parts])) * confidence_score(score)
