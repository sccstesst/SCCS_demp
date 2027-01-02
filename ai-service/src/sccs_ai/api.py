from __future__ import annotations

from fastapi import Body, FastAPI, HTTPException, Query
from pydantic import BaseModel

from .models import ActionEvent, DetectionFrame, ZoneConfig
from .tracker_engine import ActionTrackingEngine
from .vision import detect_image, release_vision, vision_status

app = FastAPI(title="SCCS AI Tracking Service", version="0.1.0")

_sessions: dict[str, ActionTrackingEngine] = {}


class StartTrackingRequest(BaseModel):
    session_id: str
    cabinet_id: str = "CAB-01"
    config: ZoneConfig | None = None


class FrameBatchResponse(BaseModel):
    session_id: str
    frame_index: int
    emitted_events: list[ActionEvent]


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok", "service": "sccs-ai-tracking"}


@app.get("/vision/status")
def get_vision_status() -> dict[str, object]:
    return vision_status()


@app.post("/vision/sessions/{session_id}/frame")
def vision_frame(session_id: str, image: bytes = Body(default=b"", media_type="image/jpeg"),
                 frame_index: int = Query(ge=0), timestamp_ms: int = Query(ge=0)) -> dict:
    engine = _sessions.get(session_id)
    if engine is None:
        raise HTTPException(404, "Tracking session not found")
    if not image or len(image) > 5_000_000:
        raise HTTPException(400, "Invalid image size.")
    detections = detect_image(image, session_id, engine.config)
    frame = DetectionFrame(frame_index=frame_index, timestamp_ms=timestamp_ms, detections=detections)
    events = engine.process_frame(frame)
    return {"frame_index": frame_index, "detections": detections, "events": events,
            "config": engine.config}


@app.post("/sessions/start", status_code=201)
def start_tracking_session(req: StartTrackingRequest) -> dict[str, str]:
    if req.session_id in _sessions:
        raise HTTPException(status_code=409, detail="Tracking session already exists")
    cfg = req.config or ZoneConfig(cabinet_id=req.cabinet_id)
    if req.config is None:
        cfg.cabinet_id = req.cabinet_id
    _sessions[req.session_id] = ActionTrackingEngine(session_id=req.session_id, config=cfg)
    return {"session_id": req.session_id, "cabinet_id": cfg.cabinet_id, "status": "TRACKING"}


@app.post("/sessions/{session_id}/frames", response_model=FrameBatchResponse)
def ingest_frame(session_id: str, frame: DetectionFrame) -> FrameBatchResponse:
    engine = _sessions.get(session_id)
    if engine is None:
        raise HTTPException(status_code=404, detail="Tracking session not found")
    emitted = engine.process_frame(frame)
    return FrameBatchResponse(
        session_id=session_id,
        frame_index=frame.frame_index,
        emitted_events=emitted,
    )


@app.get("/sessions/{session_id}/events", response_model=list[ActionEvent])
def list_session_events(session_id: str) -> list[ActionEvent]:
    engine = _sessions.get(session_id)
    if engine is None:
        raise HTTPException(status_code=404, detail="Tracking session not found")
    return engine.events


@app.post("/sessions/{session_id}/end")
def end_tracking_session(session_id: str) -> dict[str, object]:
    engine = _sessions.pop(session_id, None)
    if engine is None:
        raise HTTPException(status_code=404, detail="Tracking session not found")
    release_vision(session_id)
    flushed = engine.flush()
    return {
        "session_id": session_id,
        "status": "ENDED",
        "flushed_events": [e.model_dump(mode="json") for e in flushed],
        "total_events": len(engine.events),
    }
