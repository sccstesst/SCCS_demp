import logging
from urllib.parse import quote

import httpx

from .models import DetectionFrame, ZoneConfig

logger = logging.getLogger(__name__)


class TrackingStream:
    """Mirror a camera's detection frames to the tracking API while it is running."""

    def __init__(self, base_url: str, session_id: str, config: ZoneConfig,
                 transport: httpx.BaseTransport | None = None) -> None:
        self.session_id = session_id
        self.config = config
        self.client = httpx.Client(base_url=base_url.rstrip("/"), timeout=2.0, transport=transport)
        self.started = False
        self.streaming = False
        self.session_path = f"/sessions/{quote(session_id, safe='')}"

    def start(self) -> None:
        response = self.client.post("/sessions/start", json={
            "session_id": self.session_id,
            "cabinet_id": self.config.cabinet_id,
            "config": self.config.model_dump(mode="json"),
        })
        response.raise_for_status()
        self.started = self.streaming = True

    def send(self, frame: DetectionFrame) -> None:
        if not self.streaming:
            return
        try:
            response = self.client.post(f"{self.session_path}/frames", json=frame.model_dump(mode="json"))
            response.raise_for_status()
        except httpx.HTTPError as exc:
            self.streaming = False
            logger.warning("AI dashboard stream stopped for %s: %s", self.session_id, exc)

    def close(self) -> None:
        try:
            if self.started:
                response = self.client.post(f"{self.session_path}/end")
                response.raise_for_status()
        except httpx.HTTPError as exc:
            logger.warning("Could not end AI dashboard session %s: %s", self.session_id, exc)
        finally:
            self.client.close()
            self.started = self.streaming = False
