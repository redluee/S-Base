import json
import urllib.error
import urllib.request
from dataclasses import dataclass


class BackendUnavailable(Exception):
    pass


class BackendRejected(Exception):
    def __init__(self, status: int, message: str) -> None:
        super().__init__(f"HTTP {status}: {message}")
        self.status = status


@dataclass(frozen=True)
class Job:
    id: str
    type: str
    asset_id: str
    kind: str
    source_path: str
    output_dir: str

    @classmethod
    def parse(cls, data: dict) -> "Job":
        return cls(
            id=str(data["id"]),
            type=data["type"],
            asset_id=data["assetId"],
            kind=data["kind"],
            source_path=data["sourcePath"],
            output_dir=data["outputDir"],
        )


class Backend:
    def __init__(self, url: str, token: str, timeout: float = 60) -> None:
        self.url = url
        self.token = token
        self.timeout = timeout
        self._opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def _post(self, path: str, body: dict) -> dict:
        request = urllib.request.Request(
            f"{self.url}/api/photos/worker/{path}",
            data=json.dumps(body).encode(),
            headers={"Authorization": f"Bearer {self.token}", "Content-Type": "application/json"},
            method="POST",
        )
        try:
            with self._opener.open(request, timeout=self.timeout) as response:
                return json.loads(response.read() or b"{}")
        except urllib.error.HTTPError as error:
            message = error.read(500).decode("utf-8", "replace")
            if error.code >= 500 or error.code in (401, 403, 408, 429):
                raise BackendUnavailable(f"HTTP {error.code}: {message}") from error
            raise BackendRejected(error.code, message) from error
        except (OSError, ValueError) as error:
            raise BackendUnavailable(str(error)) from error

    def claim(self, types: list[str]) -> list[Job]:
        data = self._post("claim", {"types": types, "limit": 1})
        return [Job.parse(job) for job in data.get("jobs", [])]

    def complete(self, job: Job, result: dict) -> None:
        self._post(f"jobs/{job.id}/{job.type}", result)

    def fail(self, job: Job, error: str, permanent: bool) -> None:
        self._post(f"jobs/{job.id}/fail", {"error": error[:500], "permanent": permanent})
