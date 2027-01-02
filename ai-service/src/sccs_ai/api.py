from __future__ import annotations

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel

from .models import ActionEvent, DetectionFrame, ZoneConfig
from .tracker_engine import ActionTrackingEngine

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
    flushed = engine.flush()
    return {
        "session_id": session_id,
        "status": "ENDED",
        "flushed_events": [e.model_dump(mode="json") for e in flushed],
        "total_events": len(engine.events),
    }
