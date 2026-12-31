from __future__ import annotations

from datetime import datetime, timezone
from enum import Enum
from pathlib import Path
from typing import Any
import json
from pydantic import BaseModel, Field


class ActionType(str, Enum):
    TAKE = "TAKE"
    RETURN = "RETURN"
    UNKNOWN = "UNKNOWN"


class TrackDetection(BaseModel):
    track_id: int
    sku: str
    confidence: float = Field(ge=0.0, le=1.0)
    bbox: tuple[float, float, float, float]  # normalized (x1, y1, x2, y2) in [0, 1]
    occluded: bool = False

    @property
    def center(self) -> tuple[float, float]:
        x1, y1, x2, y2 = self.bbox
        return ((x1 + x2) / 2.0, (y1 + y2) / 2.0)


class DetectionFrame(BaseModel):
    frame_index: int = Field(ge=0)
    timestamp_ms: int = Field(ge=0)
    detections: list[TrackDetection] = Field(default_factory=list)


class ZoneConfig(BaseModel):
    cabinet_id: str = "CAB-01"
    class_to_sku: dict[str, str] = Field(
        default_factory=lambda: {"0": "PEPSI", "1": "COCA", "2": "SKU3"}
    )
    tray_zones: dict[str, tuple[float, float, float, float]] = Field(
        default_factory=lambda: {
            "TRAY_A": (0.05, 0.45, 0.95, 0.70),
            "TRAY_B": (0.05, 0.72, 0.95, 0.96),
        }
    )
    interaction_zone: tuple[float, float, float, float] = (0.05, 0.12, 0.95, 0.44)
    min_confidence: float = 0.55
    min_dwell_frames: int = 2
    exit_confirm_frames: int = 2
    occlusion_grace_frames: int = 4
    reid_max_distance: float = 0.16
    reid_max_gap_frames: int = 4

    @classmethod
    def from_json_file(cls, path: str | Path) -> "ZoneConfig":
        raw = json.loads(Path(path).read_text(encoding="utf-8"))
        return cls.model_validate(raw)

    def classify_point(self, cx: float, cy: float) -> tuple[str, str | None]:
        for name, (x1, y1, x2, y2) in self.tray_zones.items():
            if x1 <= cx <= x2 and y1 <= cy <= y2:
                return ("TRAY", name)
        ix1, iy1, ix2, iy2 = self.interaction_zone
        if ix1 <= cx <= ix2 and iy1 <= cy <= iy2:
            return ("INTERACTION", None)
        return ("OUTSIDE", None)


class ActionEvent(BaseModel):
    event_id: str
    track_id: int | None
    cabinet_id: str
    session_id: str
    sku: str
    action: ActionType
    timestamp: str
    confidence: float = Field(ge=0.0, le=1.0)
    evidence: dict[str, Any] = Field(default_factory=dict)

    @staticmethod
    def format_utc_ms(timestamp_ms: int) -> str:
        dt = datetime.fromtimestamp(timestamp_ms / 1000.0, tz=timezone.utc)
        return dt.isoformat().replace("+00:00", "Z")
