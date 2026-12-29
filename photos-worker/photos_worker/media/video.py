import io
import logging
import os
from pathlib import Path

import numpy as np
from PIL import Image

from ..config import Config
from ..errors import CorruptFile, JobError, Stopped
from .ffmpeg import INSTALL_HINT, Capabilities, Runner
from .probe import VideoInfo

log = logging.getLogger(__name__)
MAX_LONG, MAX_SHORT = 1920, 1080
MAX_COPY_BITRATE = 12_000_000
TRANSCODE_TIMEOUT = 5.5 * 3600
UNSPECIFIED_COLOR = 2
TONEMAP = (
    "zscale=t=linear:npl=100,format=gbrpf32le,zscale=p=bt709,tonemap=tonemap=hable:desat=0,"
    "zscale=t=bt709:m=bt709:r=tv"
)


def target_size(width: int, height: int) -> tuple[int, int]:
    scale = min(1.0, MAX_LONG / max(width, height), MAX_SHORT / min(width, height))
    return max(2, int(width * scale / 2) * 2), max(2, int(height * scale / 2) * 2)


def input_options(info: VideoInfo) -> list[str]:
    if not info.reserved_colors or info.codec not in ("h264", "hevc"):
        return []
    values = ":".join(f"{option}={UNSPECIFIED_COLOR}" for option in info.reserved_colors)
    return [f"-bsf:{info.index}", f"{info.codec}_metadata={values}"]


class Transcoder:
    def __init__(self, config: Config, capabilities: Capabilities, runner: Runner) -> None:
        self.config = config
        self.capabilities = capabilities
        self.runner = runner

    def _require(self, info: VideoInfo) -> None:
        caps = self.capabilities
        if not caps.available or (info.codec in ("h264", "hevc") and info.codec not in caps.decoders):
            raise JobError(INSTALL_HINT)

    def _filters(self, info: VideoInfo, size: tuple[int, int]) -> list[str]:
        filters = [f"scale={size[0]}:{size[1]}", "setsar=1"]
        if info.hdr:
            if {"zscale", "tonemap"} <= self.capabilities.filters:
                filters.append(TONEMAP)
            else:
                log.warning("ffmpeg has no zscale, HDR video is converted without tone mapping")
        return filters

    def can_copy(self, info: VideoInfo) -> bool:
        return (
            info.codec == "h264"
            and info.pix_fmt in ("yuv420p", "yuvj420p")
            and not info.hdr
            and max(info.width, info.height) <= MAX_LONG
            and min(info.width, info.height) <= MAX_SHORT
            and 0 < info.bit_rate <= MAX_COPY_BITRATE
        )

    def encoders(self) -> list[str]:
        available = self.capabilities.encoders
        chosen = self.config.video_encoder
        hardware = []
        if chosen in ("auto", "vaapi") and "h264_vaapi" in available and Path(self.config.vaapi_device).exists():
            hardware.append("h264_vaapi")
        if chosen == "qsv" and "h264_qsv" in available:
            hardware.append("h264_qsv")
        return [*hardware, *(["libx264"] if "libx264" in available else [])]

    def command(self, source: Path, target: Path, info: VideoInfo, encoder: str) -> list[str]:
        command = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-nostdin", "-y"]
        if encoder == "h264_vaapi":
            command += ["-vaapi_device", self.config.vaapi_device]
        command += [*input_options(info), "-i", str(source), "-map", f"0:{info.index}"]
        if info.audio_index is not None:
            command += ["-map", f"0:{info.audio_index}"]
        if encoder == "copy":
            command += ["-c:v", "copy"]
        else:
            filters = self._filters(info, target_size(info.width, info.height))
            if encoder == "h264_vaapi":
                filters += ["format=nv12", "hwupload"]
                command += ["-vf", ",".join(filters), "-c:v", encoder, "-qp", "23"]
            elif encoder == "h264_qsv":
                filters.append("format=nv12")
                command += ["-vf", ",".join(filters), "-c:v", encoder, "-global_quality", "23"]
            else:
                filters.append("format=yuv420p")
                command += ["-vf", ",".join(filters), "-c:v", encoder, "-preset", "veryfast", "-crf", "23"]
                command += ["-maxrate", "10M", "-bufsize", "20M"]
        if info.audio_index is not None:
            command += ["-c:a", "copy"] if info.audio_codec == "aac" else ["-c:a", "aac", "-b:a", "128k", "-ac", "2"]
        command += ["-map_metadata", "-1", "-map_metadata:s", "-1", "-map_chapters", "-1", "-dn", "-sn"]
        command += ["-threads", str(self.config.ffmpeg_threads), "-movflags", "+faststart", "-f", "mp4", str(target)]
        return command

    def convert(self, source: Path, target: Path, info: VideoInfo) -> None:
        self._require(info)
        attempts = (["copy"] if self.can_copy(info) else []) + self.encoders()
        if not attempts:
            raise JobError(INSTALL_HINT)
        temp = target.with_name(f".tmp-{target.name}")
        try:
            for position, encoder in enumerate(attempts):
                try:
                    self.runner.run(self.command(source, temp, info, encoder), TRANSCODE_TIMEOUT)
                    break
                except Stopped:
                    raise
                except JobError as error:
                    if position == len(attempts) - 1:
                        raise
                    log.warning("%s failed, falling back: %s", encoder, error)
            os.replace(temp, target)
        finally:
            temp.unlink(missing_ok=True)

    def _frame(self, source: Path, info: VideoInfo, at: float) -> Image.Image | None:
        scale = min(1.0, 2048 / max(info.width, info.height))
        size = max(2, round(info.width * scale)), max(2, round(info.height * scale))
        filters = ",".join([*self._filters(info, size), "format=rgb24"])
        command = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-nostdin", "-ss", f"{at:.3f}"]
        command += [*input_options(info), "-i", str(source)]
        command += ["-map", f"0:{info.index}", "-frames:v", "1", "-vf", filters]
        command += ["-f", "image2pipe", "-c:v", "png", "-"]
        data = self.runner.run(command, 300)
        if not data:
            return None
        image = Image.open(io.BytesIO(data))
        image.load()
        return image.convert("RGB")

    def poster(self, source: Path, info: VideoInfo) -> Image.Image:
        self._require(info)
        duration = (info.duration_ms or 0) / 1000
        best: tuple[float, Image.Image] | None = None
        for at in (min(0.5, duration / 3), duration * 0.1, duration * 0.25, duration * 0.5, 0.0):
            frame = self._frame(source, info, at)
            if frame is None:
                continue
            brightness = float(np.asarray(frame.resize((64, 64)).convert("L")).mean())
            if best is None or brightness > best[0]:
                best = brightness, frame
            if brightness > 24:
                break
        if best is None:
            raise CorruptFile("no decodable video frame")
        return best[1]
