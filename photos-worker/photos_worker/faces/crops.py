from pathlib import Path

from PIL import Image

from ..media.images import save_webp
from .base import Face

CROP_SIZE = 256
MARGIN = 0.35


def crop_face(image: Image.Image, face: Face) -> Image.Image:
    cx, cy = (face.x + face.w / 2) * image.width, (face.y + face.h / 2) * image.height
    side = max(face.w * image.width, face.h * image.height) * (1 + 2 * MARGIN)
    side = min(side, image.width, image.height)
    left = min(max(cx - side / 2, 0), image.width - side)
    top = min(max(cy - side / 2, 0), image.height - side)
    box = (round(left), round(top), round(left + side), round(top + side))
    return image.crop(box).resize((CROP_SIZE, CROP_SIZE), Image.Resampling.LANCZOS)


def save_crops(image: Image.Image, faces: list[Face], output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    for index, face in enumerate(faces):
        save_webp(crop_face(image, face), output_dir / f"face_{index}.webp", 82)
