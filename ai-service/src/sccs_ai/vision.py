"""Optional local-model inference for browser camera frames."""
import importlib.util
import os
from pathlib import Path
from threading import Lock

from fastapi import HTTPException

from .models import TrackDetection, ZoneConfig

_lock = Lock()
_model = None
_owner = None


def vision_status() -> dict[str, object]:
    path = os.getenv("SCCS_VISION_MODEL", "")
    model_present = bool(path and Path(path).is_file())
    runtime_present = importlib.util.find_spec("ultralytics") is not None
    return {"ready": model_present and runtime_present, "model_present": model_present,
            "runtime_present": runtime_present}


def detect_image(data: bytes, session_id: str, config: ZoneConfig) -> list[TrackDetection]:
    global _model, _owner
    if not vision_status()["ready"]:
        raise HTTPException(503, "Vision model or runtime is not configured.")
    with _lock:
        if _owner not in (None, session_id):
            raise HTTPException(409, "Another camera session is using the tracker.")
        try:
            import cv2
            import numpy as np
            from ultralytics import YOLO
            image = cv2.imdecode(np.frombuffer(data, dtype=np.uint8), cv2.IMREAD_COLOR)
            if image is None:
                raise HTTPException(400, "Invalid JPEG image.")
            if _model is None:
                _model = YOLO(os.environ["SCCS_VISION_MODEL"])
            _owner = session_id
            result = _model.track(image, persist=True, tracker="bytetrack.yaml", verbose=False)[0]
            boxes = result.boxes
            if boxes is None or boxes.id is None:
                return []
            from .yolo_runner import resolve_sku
            detections = []
            for tid, cid, conf, box in zip(boxes.id.int().tolist(), boxes.cls.int().tolist(),
                                            boxes.conf.tolist(), boxes.xyxyn.tolist()):
                sku = resolve_sku(int(cid), config, model_names=result.names,
                                  demo_coco=os.getenv("SCCS_VISION_DEMO_COCO") == "1")
                detections.append(TrackDetection(track_id=int(tid), sku=sku, confidence=float(conf), bbox=tuple(box)))
            return detections
        except HTTPException:
            raise
        except Exception as exc:
            raise HTTPException(503, "Vision inference failed. Check the model and runtime logs.") from exc


def release_vision(session_id: str) -> None:
    global _model, _owner
    with _lock:
        if _owner == session_id:
            _model = None
            _owner = None
