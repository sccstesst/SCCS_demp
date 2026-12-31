from fastapi.testclient import TestClient

from sccs_ai.api import app


def _box(cx: float, cy: float, w: float = 0.08, h: float = 0.10) -> list[float]:
    return [cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2]


def test_fastapi_tracking_session_lifecycle():
    client = TestClient(app)

    assert client.get("/health").status_code == 200

    res = client.post("/sessions/start", json={"session_id": "API-SESS-1", "cabinet_id": "CAB-01"})
    assert res.status_code == 201
    assert res.json()["status"] == "TRACKING"

    # Duplicate session_id rejected
    dup = client.post("/sessions/start", json={"session_id": "API-SESS-1", "cabinet_id": "CAB-01"})
    assert dup.status_code == 409

    t0 = 1_780_000_000_000
    coords = [(0.30, 0.55), (0.30, 0.55), (0.30, 0.25), (0.30, 0.05), (0.30, 0.04)]
    for idx, (cx, cy) in enumerate(coords):
        frame_res = client.post(
            "/sessions/API-SESS-1/frames",
            json={
                "frame_index": idx,
                "timestamp_ms": t0 + idx * 100,
                "detections": [
                    {"track_id": 1, "sku": "PEPSI", "confidence": 0.92, "bbox": _box(cx, cy)}
                ],
            },
        )
        assert frame_res.status_code == 200

    events_res = client.get("/sessions/API-SESS-1/events")
    assert events_res.status_code == 200
    events = events_res.json()
    assert len(events) == 1
    assert events[0]["sku"] == "PEPSI"
    assert events[0]["action"] == "TAKE"
    assert events[0]["session_id"] == "API-SESS-1"

    end_res = client.post("/sessions/API-SESS-1/end")
    assert end_res.status_code == 200
    assert end_res.json()["total_events"] == 1
