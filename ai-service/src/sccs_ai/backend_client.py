from __future__ import annotations

import logging
import time
import httpx

from .models import ActionEvent

logger = logging.getLogger(__name__)


class BackendEventClient:
    """Sends ActionEvents to Backend with idempotent retry preserving event_id."""

    def __init__(
        self,
        endpoint_url: str,
        bearer_token: str | None = None,
        timeout_seconds: float = 5.0,
        max_retries: int = 3,
    ) -> None:
        self.endpoint_url = endpoint_url
        self.bearer_token = bearer_token
        self.timeout_seconds = timeout_seconds
        self.max_retries = max_retries

    def send_event(self, event: ActionEvent) -> bool:
        headers = {"Content-Type": "application/json"}
        if self.bearer_token:
            headers["Authorization"] = f"Bearer {self.bearer_token}"

        payload = event.model_dump(mode="json")
        for attempt in range(1, self.max_retries + 1):
            try:
                with httpx.Client(timeout=self.timeout_seconds) as client:
                    response = client.post(self.endpoint_url, json=payload, headers=headers)
                    if 200 <= response.status_code < 300 or response.status_code == 409:
                        logger.info(
                            "Event delivered event_id=%s session_id=%s action=%s status=%s",
                            event.event_id,
                            event.session_id,
                            event.action.value,
                            response.status_code,
                        )
                        return True
                    logger.warning(
                        "Backend returned %s for event_id=%s (attempt %s/%s)",
                        response.status_code,
                        event.event_id,
                        attempt,
                        self.max_retries,
                    )
            except httpx.HTTPError as exc:
                logger.warning(
                    "Network error sending event_id=%s (attempt %s/%s): %s",
                    event.event_id,
                    attempt,
                    self.max_retries,
                    exc,
                )
            if attempt < self.max_retries:
                time.sleep(0.3 * attempt)
        return False
