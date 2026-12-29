import pytest
from PIL import Image

from photos_worker.errors import CorruptFile, JobError
from photos_worker.media.colors import colors, tint
from photos_worker.media.exif import camera_name, wall_clock

from .samples import CONTENT_ID, two_tone, write_heic, write_jpeg


def assert_twins(output, screen_size):
    with Image.open(output / "screen.webp") as screen, Image.open(output / "thumb.webp") as thumb:
        assert screen.size == screen_size
        assert max(thumb.size) == 512
        for image in (screen, thumb):
            assert not image.getexif() and "icc_profile" not in image.info and "xmp" not in image.info


@pytest.mark.parametrize("name,writer", [("a.heic", write_heic), ("a.jpg", write_jpeg)])
def test_derive_reads_metadata_and_leaves_original(tmp_path, handlers, name, writer):
    source = writer(tmp_path / name)
    before = source.read_bytes()
    result = handlers.deriver.derive(source, "image", tmp_path / "out")
    assert (result["width"], result["height"]) == (800, 600)
    assert result["takenAt"] == "2024-06-15T14:30:05"
    assert result["camera"] == "Apple iPhone 15"
    assert result["contentId"] == CONTENT_ID
    assert result["lat"] == pytest.approx(52.091667, abs=1e-5)
    assert result["lon"] == pytest.approx(5.12, abs=1e-5)
    assert result["durationMs"] is None and result["hasLive"] is False
    assert set(result["colors"]) == {"blauw", "groen"}
    assert result["tint"].startswith("#") and len(result["tint"]) == 7
    assert_twins(tmp_path / "out", (800, 600))
    assert source.read_bytes() == before
    assert not list((tmp_path / "out").glob(".tmp*"))


def test_derive_autorotates_and_downscales(tmp_path, handlers):
    source = write_jpeg(tmp_path / "r.jpg", orientation=6, size=(4000, 3000))
    result = handlers.deriver.derive(source, "image", tmp_path / "out")
    assert (result["width"], result["height"]) == (3000, 4000)
    assert_twins(tmp_path / "out", (1536, 2048))


@pytest.mark.parametrize("name", ["a.png", "a.webp", "a.gif", "a.bmp", "a.tif", "a.avif", "a.dng.png"])
def test_derive_other_formats(tmp_path, handlers, name):
    two_tone().save(tmp_path / name)
    assert handlers.deriver.derive(tmp_path / name, "image", tmp_path / "out")["width"] == 800


def test_transparency_and_16_bit(tmp_path, handlers):
    Image.new("RGBA", (600, 600), (0, 0, 0, 0)).save(tmp_path / "t.png")
    assert handlers.deriver.derive(tmp_path / "t.png", "image", tmp_path / "t")["colors"] == ["wit"]
    Image.new("I;16", (600, 600), 65535).save(tmp_path / "g.png")
    assert handlers.deriver.derive(tmp_path / "g.png", "image", tmp_path / "g")["colors"] == ["wit"]


def test_corrupt_is_permanent_and_missing_is_not(tmp_path, handlers):
    (tmp_path / "bad.jpg").write_bytes(b"\xff\xd8\xff\xe0 not really")
    with pytest.raises(CorruptFile):
        handlers.deriver.derive(tmp_path / "bad.jpg", "image", tmp_path / "out")
    with pytest.raises(JobError) as missing:
        handlers.deriver.derive(tmp_path / "gone.jpg", "image", tmp_path / "out")
    assert not missing.value.permanent


@pytest.mark.parametrize(
    "rgb,expected",
    [
        ((230, 40, 45), "rood"),
        ((247, 127, 0), "oranje"),
        ((255, 214, 10), "geel"),
        ((58, 157, 79), "groen"),
        ((43, 127, 255), "blauw"),
        ((139, 70, 216), "paars"),
        ((255, 112, 181), "roze"),
        ((255, 192, 203), "roze"),
        ((110, 70, 40), "bruin"),
        ((250, 250, 250), "wit"),
        ((20, 20, 22), "zwart"),
    ],
)
def test_flat_colours(rgb, expected):
    assert colors(Image.new("RGB", (100, 100), rgb)) == [expected]


@pytest.mark.parametrize("skin", [(241, 194, 165), (224, 172, 105), (198, 134, 96), (255, 219, 172)])
def test_skin_is_not_orange_or_pink(skin):
    assert not {"oranje", "roze", "rood"} & set(colors(Image.new("RGB", (100, 100), skin)))


def test_small_accent_is_ignored_and_tint_is_muted():
    image = Image.new("RGB", (100, 100), (43, 127, 255))
    image.paste((230, 40, 45), (0, 0, 20, 20))
    assert colors(image) == ["blauw"]
    red, green, blue = (int(tint(image)[i : i + 2], 16) for i in (1, 3, 5))
    assert blue > red and blue - red < 212


def test_exif_helpers():
    assert camera_name("Canon", "Canon EOS R6") == "Canon EOS R6"
    assert camera_name("NIKON CORPORATION", "NIKON Z 6") == "NIKON Z 6"
    assert camera_name("Google", "Pixel 8") == "Google Pixel 8"
    assert camera_name(None, None) is None
    assert wall_clock("0000:00:00 00:00:00") is None
