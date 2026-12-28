import hashlib
import json
import logging
import os
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

from .config import Config
from .faces.insight import DETECTOR, RECOGNIZER
from .models import Models
from .search.layout import available, model_dir

log = logging.getLogger(__name__)
BUFFALO_URL = "https://github.com/deepinsight/insightface/releases/download/v0.7/buffalo_l.zip"
BUFFALO_SHA = "80ffe37d8a5940d59a7384c201a2a38d4741f2f3c51eef46ebb28218a7b0ca2f"
FACE_FILES = {DETECTOR: "5838f7fe053675b1c7a08b633df49e7af5495cee0493c7dcf6697200b85b5b91", RECOGNIZER: "4c06341c33c2ca1f86781dab0e829f88ad5b64be9fba56e56bc9ebdefc619e43"}
HUB = "https://huggingface.co"
SKIPPED_SUFFIXES = (".armnn", ".rknn", ".md", ".gitattributes", ".png", ".jpg")


class SetupError(Exception):
    pass


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as file:
        while chunk := file.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def download(url: str, target: Path, expected: str | None) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    partial = target.with_name(f"{target.name}.part")
    log.info("downloading %s", url)
    try:
        with urllib.request.urlopen(url, timeout=120) as response, partial.open("wb") as output:
            while chunk := response.read(1024 * 1024):
                output.write(chunk)
        if expected and sha256(partial) != expected:
            raise SetupError(f"checksum mismatch for {url}")
        os.replace(partial, target)
    finally:
        partial.unlink(missing_ok=True)


def setup_faces(models_dir: Path) -> None:
    if all((models_dir / name).is_file() and sha256(models_dir / name) == digest for name, digest in FACE_FILES.items()):
        log.info("face models are present")
        return
    archive = models_dir / "buffalo_l.zip"
    download(BUFFALO_URL, archive, BUFFALO_SHA)
    with zipfile.ZipFile(archive) as bundle:
        for name, digest in FACE_FILES.items():
            target = models_dir / name
            target.parent.mkdir(parents=True, exist_ok=True)
            temp = target.with_suffix(".part")
            with bundle.open(target.name) as source, temp.open("wb") as output:
                while chunk := source.read(1024 * 1024):
                    output.write(chunk)
            if sha256(temp) != digest:
                temp.unlink()
                raise SetupError(f"checksum mismatch for {name}")
            os.replace(temp, target)
    archive.unlink()


def wanted(name: str) -> bool:
    top = name.split("/")[0]
    return (name == "config.json" or top in ("visual", "textual")) and not name.endswith(SKIPPED_SUFFIXES) and (
        "rknpu" not in name and ".." not in name
    )


def setup_search(models_dir: Path, repo: str, hub: str = HUB) -> None:
    directory = model_dir(models_dir, repo)
    with urllib.request.urlopen(f"{hub}/api/models/{repo}?blobs=true", timeout=60) as response:
        files = json.load(response)["siblings"]
    for entry in files:
        name = entry["rfilename"]
        if not wanted(name):
            continue
        target = directory / name
        digest = (entry.get("lfs") or {}).get("sha256")
        size = entry.get("size")
        if target.is_file() and (size is None or target.stat().st_size == size):
            continue
        download(f"{hub}/{repo}/resolve/main/{urllib.parse.quote(name)}", target, digest)
    if not available(directory):
        raise SetupError(f"{repo} does not have the expected file layout, see README.md")


def setup(config: Config, skip_search: bool = False) -> None:
    setup_faces(config.models_dir)
    if skip_search:
        return
    setup_search(config.models_dir, config.search_model)
    labeller = Models(config).labeller
    if labeller:
        labeller.vectors()
