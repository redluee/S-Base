import numpy as np
from PIL import Image

from ..constants import COLOR_KEYS

MIN_SHARE = {"wit": 0.35, "zwart": 0.35, "bruin": 0.15}
DEFAULT_SHARE = 0.10
MAX_COLORS = 4
HUES = (
    ("rood", 0, 14),
    ("oranje", 14, 42),
    ("geel", 42, 68),
    ("groen", 68, 170),
    ("blauw", 170, 255),
    ("paars", 255, 300),
    ("roze", 300, 345),
    ("rood", 345, 361),
)


def _pixels(image: Image.Image) -> tuple[np.ndarray, np.ndarray]:
    small = image.copy()
    small = small.convert("RGB")
    small.thumbnail((160, 160), Image.Resampling.BILINEAR)
    hsv = np.asarray(small.convert("HSV"), dtype=np.float32).reshape(-1, 3)
    ycc = np.asarray(small.convert("YCbCr"), dtype=np.float32).reshape(-1, 3)
    hsv = np.stack([hsv[:, 0] * 360 / 256, hsv[:, 1] / 255, hsv[:, 2] / 255], axis=1)
    return hsv, ycc


def classify(image: Image.Image) -> dict[str, float]:
    hsv, ycc = _pixels(image)
    hue, sat, val = hsv[:, 0], hsv[:, 1], hsv[:, 2]
    cb, cr = ycc[:, 1], ycc[:, 2]
    skin = (
        (cb >= 77) & (cb <= 127) & (cr >= 135) & (cr <= 175)
        & (hue >= 5) & (hue <= 45) & (sat >= 0.15) & (sat <= 0.68) & (val >= 0.35)
    )
    black = val < 0.18
    white = ~black & (sat < 0.12) & (val > 0.82)
    chromatic = ~black & ~white & (sat >= 0.28) & (val >= 0.2)
    light_red = ((hue < 14) | (hue >= 345)) & (sat < 0.6) & (val > 0.75)
    rose = (hue >= 300) & (hue < 345) & (sat >= 0.28)
    pink = ~black & ~white & ~skin & (val >= 0.2) & (sat >= 0.2) & (rose | light_red)
    brown = chromatic & (hue >= 10) & (hue < 45) & (val < 0.65)
    masks: dict[str, np.ndarray] = {key: np.zeros(hue.shape, bool) for key in COLOR_KEYS}
    for key, low, high in HUES:
        masks[key] |= chromatic & (hue >= low) & (hue < high) & ~skin
    for key in ("rood", "oranje", "geel"):
        masks[key] &= ~brown & ~pink
    masks["roze"] = pink
    masks["bruin"] = brown
    masks["wit"] = white
    masks["zwart"] = black
    return {key: float(mask.mean()) for key, mask in masks.items()}


def colors(image: Image.Image) -> list[str]:
    shares = classify(image)
    found = [key for key, share in shares.items() if share >= MIN_SHARE.get(key, DEFAULT_SHARE)]
    return sorted(found, key=lambda key: -shares[key])[:MAX_COLORS]


def tint(image: Image.Image) -> str:
    small = image.copy()
    small.thumbnail((96, 96), Image.Resampling.BILINEAR)
    quantized = small.convert("RGB").quantize(6, method=Image.Quantize.MEDIANCUT)
    palette = quantized.getpalette() or [0, 0, 0]
    _, index = max(quantized.getcolors() or [(1, 0)])
    rgb = np.array(palette[index * 3 : index * 3 + 3], dtype=np.float32)
    grey = float(rgb @ np.array([0.299, 0.587, 0.114]))
    muted = grey + (rgb - grey) * 0.6
    level = min(max(grey, 40.0), 150.0)
    muted = muted * (level / grey) if grey > 1 else np.full(3, level)
    return "#" + "".join(f"{int(v):02x}" for v in np.clip(muted, 0, 255))
