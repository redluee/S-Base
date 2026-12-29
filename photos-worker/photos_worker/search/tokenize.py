import json
import string
from pathlib import Path

import numpy as np
from tokenizers import Tokenizer

PUNCTUATION = str.maketrans("", "", string.punctuation)


class TextTokenizer:
    def __init__(self, directory: Path) -> None:
        config = json.loads((directory / "config.json").read_text())
        text = config.get("text_cfg", {})
        self.length = int(text.get("context_length", 77))
        self.clean = text.get("tokenizer_kwargs", {}).get("clean")
        self.tokenizer = Tokenizer.from_file(str(directory / "textual/tokenizer.json"))
        settings = json.loads((directory / "textual/tokenizer_config.json").read_text())
        pad = settings.get("pad_token")
        pad = pad.get("content") if isinstance(pad, dict) else pad
        pad_id = self.tokenizer.token_to_id(pad) if pad else None
        self.tokenizer.enable_truncation(max_length=self.length)
        self.tokenizer.enable_padding(length=self.length, pad_id=pad_id or 0, pad_token=pad or "[PAD]")

    def __call__(self, text: str) -> tuple[np.ndarray, np.ndarray]:
        text = " ".join(text.split())
        if self.clean == "canonicalize":
            text = " ".join(text.translate(PUNCTUATION).lower().split())
        encoded = self.tokenizer.encode(text)
        return np.array([encoded.ids]), np.array([encoded.attention_mask])
