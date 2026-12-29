from collections.abc import Callable

from .config import Config
from .faces.base import FaceModel
from .faces.insight import InsightFaceModel, model_files
from .holder import Lazy
from .search.base import ImageTextModel
from .search.clip import ClipModel
from .search.labels import Labeller
from .search.layout import available, model_dir


class Models:
    def __init__(
        self,
        config: Config,
        faces: Callable[[], FaceModel] | None = None,
        search: ImageTextModel | None = None,
    ) -> None:
        directory = model_dir(config.models_dir, config.search_model)
        self.idle_seconds = config.idle_seconds
        self._faces_ready = faces is not None or all(path.is_file() for path in model_files(config.models_dir))
        self.faces: Lazy[FaceModel] = Lazy(
            "face models", faces or (lambda: InsightFaceModel(config.models_dir, config.threads))
        )
        if search is None and available(directory):
            search = ClipModel(config.search_model, directory, config.threads)
        self.search = search
        self.labeller = Labeller(search, directory) if search else None

    def ready(self, job_type: str) -> bool:
        if job_type == "faces":
            return self._faces_ready
        if job_type == "embed":
            return self.search is not None
        return True

    def unload_idle(self) -> None:
        self.faces.unload_if_idle(self.idle_seconds)
        for holder in (getattr(self.search, "visual", None), getattr(self.search, "textual", None)):
            if holder:
                holder.unload_if_idle(self.idle_seconds)
