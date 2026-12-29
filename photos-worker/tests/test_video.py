import json
import subprocess

import pytest
from PIL import Image

from photos_worker.errors import CorruptFile
from photos_worker.media.motion import find_video
from photos_worker.media.probe import local_time, parse_probe
from photos_worker.media.video import target_size

from .samples import CONTENT_ID, two_tone, with_xmp


def probe(path):
    command = ["ffprobe", "-v", "error", "-print_format", "json", "-show_streams", "-show_format", str(path)]
    return json.loads(subprocess.check_output(command))


def video_stream(path):
    return next(s for s in probe(path)["streams"] if s["codec_type"] == "video")


def clip(ffmpeg, path, *options, size="640x360", source="testsrc2="):
    ffmpeg(
        "-f", "lavfi", "-i", f"{source}size={size}:rate=25:duration=2",
        "-f", "lavfi", "-i", "sine=duration=2",
        "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac", *options, str(path),
    )
    return path


def test_target_size():
    assert target_size(3840, 2160) == (1920, 1080)
    assert target_size(2160, 3840) == (1080, 1920)
    assert target_size(641, 361) == (640, 360)


def test_local_time():
    apple = {"com.apple.quicktime.creationdate": "2024-03-01T23:10:00+0900", "creation_time": "2024-03-01T14:10:00Z"}
    assert local_time(apple, "Europe/Amsterdam") == "2024-03-01T23:10:00"
    assert local_time({"creation_time": "2024-07-01T12:00:00.000000Z"}, "Europe/Amsterdam") == "2024-07-01T14:00:00"
    assert local_time({"creation_time": "1904-01-01T00:00:00Z"}, "Europe/Amsterdam") is None
    assert local_time({}, "Europe/Amsterdam") is None


def test_iphone_like_mov(tmp_path, handlers, ffmpeg):
    source = clip(
        ffmpeg, tmp_path / "a.mov", "-movflags", "use_metadata_tags",
        "-metadata", "com.apple.quicktime.content.identifier=" + CONTENT_ID,
        "-metadata", "com.apple.quicktime.creationdate=2024-06-15T14:30:05+0200",
        "-metadata", "com.apple.quicktime.location.ISO6709=+52.0917+005.1200+003.000/",
        "-metadata", "com.apple.quicktime.make=Apple", "-metadata", "com.apple.quicktime.model=iPhone 15",
    )
    result = handlers.deriver.derive(source, "video", tmp_path / "out")
    assert result["contentId"] == CONTENT_ID
    assert result["takenAt"] == "2024-06-15T14:30:05"
    assert (result["lat"], result["lon"]) == (52.0917, 5.12)
    assert result["camera"] == "Apple iPhone 15"
    assert 1900 <= result["durationMs"] <= 2100
    output = probe(tmp_path / "out/video.mp4")
    assert "com.apple" not in json.dumps(output["format"].get("tags", {}))
    assert [s["codec_name"] for s in output["streams"]] == ["h264", "aac"]
    for name in ("thumb.webp", "screen.webp"):
        assert (tmp_path / "out" / name).is_file()


def test_rotated_video(tmp_path, handlers, ffmpeg):
    flat = clip(ffmpeg, tmp_path / "flat.mp4")
    ffmpeg("-display_rotation", "90", "-i", str(flat), "-c", "copy", str(tmp_path / "r.mp4"))
    result = handlers.deriver.derive(tmp_path / "r.mp4", "video", tmp_path / "out")
    assert (result["width"], result["height"]) == (360, 640)
    with Image.open(tmp_path / "out/screen.webp") as poster:
        assert poster.size == (360, 640)


def test_hevc_hdr_is_tonemapped_and_scaled(tmp_path, handlers, ffmpeg):
    source = tmp_path / "hdr.mp4"
    ffmpeg(
        "-f", "lavfi", "-i", "testsrc2=size=2560x1440:rate=10:duration=1",
        "-vf", "format=yuv420p10le", "-c:v", "libx265", "-preset", "ultrafast",
        "-x265-params", "log-level=error:colorprim=bt2020:transfer=smpte2084:colormatrix=bt2020nc",
        "-color_primaries", "bt2020", "-color_trc", "smpte2084", "-colorspace", "bt2020nc", str(source),
    )
    handlers.deriver.derive(source, "video", tmp_path / "out")
    stream = video_stream(tmp_path / "out/video.mp4")
    assert (stream["codec_name"], stream["pix_fmt"]) == ("h264", "yuv420p")
    assert (stream["width"], stream["height"]) == (1920, 1080)
    assert stream.get("color_transfer") == "bt709"


def test_poster_skips_black_start(tmp_path, handlers, ffmpeg):
    source = clip(ffmpeg, tmp_path / "fade.mp4", "-vf", "drawbox=c=black:t=fill:enable='lt(t,1)'", source="color=c=white:")
    handlers.deriver.derive(source, "video", tmp_path / "out")
    with Image.open(tmp_path / "out/screen.webp") as poster:
        assert poster.convert("L").getpixel((10, 10)) > 200


def test_small_h264_is_copied(tmp_path, handlers, ffmpeg):
    source = clip(ffmpeg, tmp_path / "a.mp4")
    handlers.deriver.derive(source, "video", tmp_path / "out")

    def packets(path):
        args = ["ffmpeg", "-v", "error", "-i", str(path), "-map", "0:v", "-c", "copy", "-f", "md5", "-"]
        return subprocess.check_output(args)

    assert packets(source) == packets(tmp_path / "out/video.mp4")


def test_reserved_color_tags_are_reset_before_decoding(tmp_path, handlers):
    stream = {
        "index": 1, "codec_type": "video", "codec_name": "h264", "width": 478, "height": 850,
        "color_space": "reserved", "color_transfer": "smpte170m", "color_primaries": "reserved",
    }
    info = parse_probe({"streams": [stream]}, "Europe/Amsterdam")
    command = handlers.transcoder.command(tmp_path / "a.mp4", tmp_path / "b.mp4", info, "copy")
    filters = command.index("-bsf:1")
    assert command[filters + 1] == "h264_metadata=matrix_coefficients=2:colour_primaries=2"
    assert filters < command.index("-i")
    normal = parse_probe({"streams": [{**stream, "color_space": "bt709", "color_primaries": "bt709"}]}, "UTC")
    assert "-bsf:1" not in handlers.transcoder.command(tmp_path / "a.mp4", tmp_path / "b.mp4", normal, "copy")


@pytest.mark.parametrize(("codec", "size"), [("libx264", "640x360"), ("libx264", "2048x1152"), ("libx265", "640x360")])
def test_reserved_color_tags(tmp_path, handlers, ffmpeg, codec, size):
    plain = clip(ffmpeg, tmp_path / "plain.mp4", "-c:v", codec, size=size)
    source = tmp_path / "reserved.mp4"
    name = "h264" if codec == "libx264" else "hevc"
    tags = f"{name}_metadata=matrix_coefficients=3:colour_primaries=3:transfer_characteristics=6"
    ffmpeg("-i", str(plain), "-c", "copy", "-bsf:v", tags, str(source))
    handlers.deriver.derive(source, "video", tmp_path / "out")
    stream = video_stream(tmp_path / "out/video.mp4")
    assert "reserved" not in (stream.get("color_space"), stream.get("color_primaries"))
    assert stream.get("color_transfer") == "smpte170m"
    assert (tmp_path / "out/thumb.webp").is_file()


def test_hardware_failure_falls_back(tmp_path, handlers, ffmpeg, monkeypatch):
    source = clip(ffmpeg, tmp_path / "a.mp4", size="2048x1152")
    monkeypatch.setattr(handlers.transcoder, "encoders", lambda: ["h264_does_not_exist", "libx264"])
    handlers.deriver.derive(source, "video", tmp_path / "out")
    assert video_stream(tmp_path / "out/video.mp4")["width"] == 1920


def test_corrupt_video_is_permanent(tmp_path, handlers, ffmpeg):
    (tmp_path / "bad.mp4").write_bytes(b"not a video" * 100)
    with pytest.raises(CorruptFile):
        handlers.deriver.derive(tmp_path / "bad.mp4", "video", tmp_path / "out")


@pytest.mark.parametrize("style", ["container", "micro", "samsung"])
@pytest.mark.parametrize("codec", ["libx264", "libx265"])
def test_motion_photo(tmp_path, handlers, ffmpeg, style, codec):
    movie = tmp_path / "m.mp4"
    ffmpeg("-f", "lavfi", "-i", "testsrc2=size=640x480:rate=10:duration=1", "-c:v", codec, "-pix_fmt", "yuv420p",
           "-tag:v", "hvc1" if codec == "libx265" else "avc1", str(movie))
    video = movie.read_bytes()
    two_tone().save(tmp_path / "plain.jpg")
    jpeg = (tmp_path / "plain.jpg").read_bytes()
    if style == "container":
        jpeg = with_xmp(
            jpeg,
            '<Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary" Item:Length="0" Item:Padding="0"/>'
            f'<Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="{len(video)}"/>',
        )
    elif style == "micro":
        jpeg = with_xmp(jpeg, f'<rdf:Description GCamera:MicroVideo="1" GCamera:MicroVideoOffset="{len(video)}"/>')
    else:
        jpeg += b"MotionPhoto_Data"
    source = tmp_path / "PXL.MP.jpg"
    source.write_bytes(jpeg + video)
    assert find_video(source) == len(jpeg)
    result = handlers.deriver.derive(source, "image", tmp_path / "out")
    assert result["hasLive"] is True
    assert video_stream(tmp_path / "out/live.mp4")["codec_name"] == "h264"
    assert not list((tmp_path / "out").glob(".tmp*"))


def test_plain_jpeg_has_no_motion(tmp_path):
    two_tone().save(tmp_path / "p.jpg")
    assert find_video(tmp_path / "p.jpg") is None
