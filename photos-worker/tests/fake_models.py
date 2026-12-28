import json
from pathlib import Path

import numpy as np
from onnx import TensorProto, helper, numpy_helper, save
from tokenizers import Tokenizer, models, pre_tokenizers

WORDS = ["<pad>", "<unk>", "hond", "dog", "taart", "cake", "een", "foto", "van", "a", "photo", "of"]


def _model(path: Path, inputs, nodes, initializers) -> None:
    output = helper.make_tensor_value_info("embedding", TensorProto.FLOAT, [1, 4])
    graph = helper.make_graph(nodes, "g", inputs, [output], initializers)
    model = helper.make_model(graph, opset_imports=[helper.make_opsetid("", 17)])
    model.ir_version = 9
    save(model, str(path))


def write(directory: Path) -> None:
    (directory / "visual").mkdir(parents=True)
    (directory / "textual").mkdir()
    _model(
        directory / "visual/model.onnx",
        [helper.make_tensor_value_info("image", TensorProto.FLOAT, [1, 3, 8, 8])],
        [
            helper.make_node("ReduceMean", ["image"], ["mean"], axes=[2, 3], keepdims=0),
            helper.make_node("Concat", ["mean", "zero"], ["embedding"], axis=1),
        ],
        [numpy_helper.from_array(np.zeros((1, 1), np.float32), "zero")],
    )
    table = np.full((len(WORDS), 4), 0.0, np.float32)
    table[2:4] = [1, 0, 0, 0]
    table[4:6] = [0, 1, 0, 0]
    _model(
        directory / "textual/model.onnx",
        [helper.make_tensor_value_info("text", TensorProto.INT32, [1, 16])],
        [
            helper.make_node("Gather", ["table", "text"], ["rows"]),
            helper.make_node("ReduceSum", ["rows", "axis"], ["embedding"], keepdims=0),
        ],
        [numpy_helper.from_array(table, "table"), numpy_helper.from_array(np.array([1]), "axis")],
    )
    tokenizer = Tokenizer(models.WordLevel({word: i for i, word in enumerate(WORDS)}, unk_token="<unk>"))
    tokenizer.pre_tokenizer = pre_tokenizers.Whitespace()
    tokenizer.save(str(directory / "textual/tokenizer.json"))
    (directory / "textual/tokenizer_config.json").write_text(json.dumps({"pad_token": "<pad>"}))
    (directory / "config.json").write_text(json.dumps({"text_cfg": {"context_length": 16}}))
    preprocess = {"size": [8, 8], "mean": [0.5] * 3, "std": [0.5] * 3, "resize_mode": "shortest"}
    (directory / "visual/preprocess_cfg.json").write_text(json.dumps(preprocess))
