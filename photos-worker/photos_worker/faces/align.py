import numpy as np
from PIL import Image

TEMPLATE = np.array(
    [[38.2946, 51.6963], [73.5318, 51.5014], [56.0252, 71.7366], [41.5493, 92.3655], [70.7299, 92.2041]],
    dtype=np.float64,
)
SIZE = 112


def similarity(source: np.ndarray, target: np.ndarray) -> np.ndarray:
    source_mean, target_mean = source.mean(0), target.mean(0)
    source_centered, target_centered = source - source_mean, target - target_mean
    u, values, vt = np.linalg.svd(target_centered.T @ source_centered / len(source))
    signs = np.array([1.0, 1.0 if np.linalg.det(u @ vt) >= 0 else -1.0])
    rotation = u @ np.diag(signs) @ vt
    scale = float(values @ signs) / float((source_centered**2).sum() / len(source))
    matrix = np.eye(3)
    matrix[:2, :2] = scale * rotation
    matrix[:2, 2] = target_mean - scale * rotation @ source_mean
    return matrix


def align(image: Image.Image, points: np.ndarray) -> Image.Image:
    matrix = similarity(points.astype(np.float64), TEMPLATE)
    scale = float(np.hypot(matrix[0, 0], matrix[1, 0]))
    if scale < 0.5:
        factor = scale * 2
        image = image.resize((max(1, round(image.width * factor)), max(1, round(image.height * factor))))
        matrix = similarity(points.astype(np.float64) * factor, TEMPLATE)
    inverse = np.linalg.inv(matrix)
    return image.transform(
        (SIZE, SIZE), Image.Transform.AFFINE, tuple(inverse[:2].reshape(-1)), Image.Resampling.BILINEAR
    )
