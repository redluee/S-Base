import io
import os
from dataclasses import dataclass
from pathlib import Path

from PIL import Image, ImageCms, ImageOps, UnidentifiedImageError
from pillow_heif import register_heif_opener

from ..errors import CorruptFile, JobError

register_heif_opener(thumbnails=False)
Image.MAX_IMAGE_PIXELS = 200_000_000

THUMB_EDGE = 512
SCREEN_EDGE = 2048
SRGB = ImageCms.createProfile("sRGB")


@dataclass
class Picture:
    image: Image.Image
    width: int
    height: int
    exif: Image.Exif


def fit(size: tuple[int, int], edge: int) -> tuple[int, int]:
    scale = min(1.0, edge / max(size))
    return max(1, round(size[0] * scale)), max(1, round(size[1] * scale))


def to_srgb(image: Image.Image, icc: bytes | None) -> Image.Image:
    if image.mode in ("I", "I;16", "I;16B", "I;16L", "F"):
        image = image.convert("I").point(lambda v: v * (1 / 256)).convert("L")
    if image.mode == "P":
        image = image.convert("RGBA")
    alpha = image.getchannel("A") if "A" in image.getbands() else None
    if alpha is not None:
        image = image.convert("L" if image.mode == "LA" else "RGB")
    if icc:
        try:
            source = ImageCms.ImageCmsProfile(io.BytesIO(icc))
            image = ImageCms.profileToProfile(image, source, SRGB, outputMode="RGB")
        except (ImageCms.PyCMSError, OSError, ValueError):
            pass
    image = image.convert("RGB")
    if alpha is not None:
        image = Image.composite(image, Image.new("RGB", image.size, "white"), alpha)
    return image


def _load_raw(path: Path) -> Picture:
    try:
        import rawpy
    except ImportError as error:
        raise JobError("rawpy is not installed, cannot read DNG") from error
    try:
        with rawpy.imread(str(path)) as raw:
            width, height = raw.sizes.width, raw.sizes.height
            if raw.sizes.flip in (5, 6):
                width, height = height, width
            preview = None
            try:
                thumb = raw.extract_thumb()
                if thumb.format == rawpy.ThumbFormat.JPEG:
                    preview = Image.open(io.BytesIO(thumb.data))
                    preview.load()
            except rawpy.LibRawError:
                preview = None
            if preview is None or max(preview.size) < 1024:
                preview = Image.fromarray(raw.postprocess(half_size=True, use_camera_wb=True))
    except rawpy.LibRawError as error:
        raise CorruptFile(f"unreadable raw file: {error}") from error
    with Image.open(path) as tiff:
        exif = tiff.getexif()
        exif.get_ifd(0x8769)
        exif.get_ifd(0x8825)
    image = to_srgb(ImageOps.exif_transpose(preview), preview.info.get("icc_profile"))
    image.thumbnail((SCREEN_EDGE, SCREEN_EDGE), Image.Resampling.LANCZOS)
    return Picture(image, width, height, exif)


def load_picture(path: Path, edge: int = SCREEN_EDGE) -> Picture:
    if not path.is_file():
        raise JobError(f"source file missing: {path.name}")
    if path.suffix.lower() == ".dng":
        return _load_raw(path)
    try:
        with Image.open(path) as source:
            width, height = source.size
            exif = source.getexif()
            if source.format in ("JPEG", "MPO"):
                source.draft(source.mode, fit(source.size, edge))
            source.load()
            icc = source.info.get("icc_profile")
            oriented = ImageOps.exif_transpose(source)
            exif.get_ifd(0x8769)
            exif.get_ifd(0x8825)
            if exif.get(0x0112, 1) in (5, 6, 7, 8):
                width, height = height, width
            image = to_srgb(oriented, icc)
    except (UnidentifiedImageError, Image.DecompressionBombError, SyntaxError) as error:
        raise CorruptFile(f"unreadable image: {error}") from error
    except OSError as error:
        if error.errno is not None:
            raise JobError(f"cannot read file: {error.strerror}") from error
        raise CorruptFile(f"damaged image: {error}") from error
    except (ValueError, RuntimeError, EOFError) as error:
        raise CorruptFile(f"damaged image: {error}") from error
    image.thumbnail((edge, edge), Image.Resampling.LANCZOS)
    return Picture(image, width, height, exif)


def save_webp(image: Image.Image, target: Path, quality: int) -> None:
    temp = target.with_name(f".tmp-{target.name}")
    try:
        image.save(temp, "WEBP", quality=quality, method=4, exif=b"", icc_profile=None, xmp=b"")
        os.replace(temp, target)
    finally:
        temp.unlink(missing_ok=True)


def save_twins(screen: Image.Image, output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    screen = screen.copy()
    screen.info.clear()
    screen.thumbnail((SCREEN_EDGE, SCREEN_EDGE), Image.Resampling.LANCZOS)
    save_webp(screen, output_dir / "screen.webp", 82)
    thumb = screen.copy()
    thumb.thumbnail((THUMB_EDGE, THUMB_EDGE), Image.Resampling.LANCZOS)
    save_webp(thumb, output_dir / "thumb.webp", 78)
