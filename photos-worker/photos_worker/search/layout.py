from pathlib import Path

IMAGE_FILES = ("visual/model.onnx", "visual/preprocess_cfg.json")
TEXT_FILES = ("config.json", "textual/model.onnx", "textual/tokenizer.json", "textual/tokenizer_config.json")


def model_dir(models_dir: Path, name: str) -> Path:
    return models_dir / name.split("/")[-1]


def available(directory: Path) -> bool:
    return all((directory / file).is_file() for file in (*IMAGE_FILES, *TEXT_FILES))
