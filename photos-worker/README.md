# Photos worker

Background worker for Momenten: makes the twins (`thumb.webp`, `screen.webp`, `video.mp4`, `live.mp4`), finds faces
and computes search embeddings. It runs next to the backend at low priority and never writes to originals.
After `setup` nothing leaves the machine.

```bash
./install.sh                 # venv, dependencies, models, systemd user unit (--enable, --start, --skip-search)
.venv/bin/python -m photos_worker setup
.venv/bin/python -m photos_worker        # run in the foreground (needs PHOTOS_WORKER_TOKEN)
.venv/bin/pip install -r requirements-dev.txt && .venv/bin/python -m pytest
```

## Settings (repo `.env`)

| Name | Default | |
|---|---|---|
| `PHOTOS_WORKER_TOKEN` | required | same value as the backend |
| `PHOTOS_BACKEND_URL` | `http://127.0.0.1:3001` | |
| `PHOTOS_WORKER_PORT` | `3003` | `POST /embed-text`, `GET /health` on 127.0.0.1 |
| `WORKER_HOURS` / `PHOTOS_WORKER_HOURS` | empty (always) | e.g. `23-07`: faces and search only then |
| `PHOTOS_WORKER_THREADS` | `2` | per model |
| `PHOTOS_FFMPEG_THREADS` | `4` | |
| `PHOTOS_MODEL_IDLE_SECONDS` | `600` | unload models after this |
| `PHOTOS_VIDEO_ENCODER` | `auto` | `auto` (VAAPI, then software), `software`, `vaapi`, `qsv` |
| `PHOTOS_VAAPI_DEVICE` | `/dev/dri/renderD128` | |
| `PHOTOS_TIMEZONE` | `Europe/Amsterdam` | for videos that only store UTC |
| `PHOTOS_SEARCH_MODEL` | `immich-app/XLM-Roberta-Base-ViT-B-32__laion5b_s13b_b90k` | Hugging Face repo |
| `PHOTOS_MODELS_DIR` | `photos-worker/models` | |

Changing the search model changes the embeddings: all `embed` jobs have to run again.

## Search model layout

`models/<name after the slash>/` must contain the Immich export:

```
config.json                      text_cfg.context_length, text_cfg.tokenizer_kwargs.clean
visual/model.onnx                (plus external weight files next to it)
visual/preprocess_cfg.json       size, mean, std, interpolation, resize_mode
textual/model.onnx               (plus external weight files next to it)
textual/tokenizer.json
textual/tokenizer_config.json    pad_token
```

The image model gets one float32 NCHW input. Text model inputs are matched by name: those containing `mask` get the
attention mask, the others the token ids. The first output is the embedding.

## Faces

`setup` downloads InsightFace `buffalo_l` (non-commercial use only) and keeps `det_10g.onnx` and `w600k_r50.onnx`.
Another model only has to implement `FaceModel` in `photos_worker/faces/base.py`.
