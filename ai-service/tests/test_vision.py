from fastapi.testclient import TestClient

from sccs_ai import api
from sccs_ai.models import TrackDetection


def test_camera_frame_uses_tracking_engine(monkeypatch):
    monkeypatch.setattr(api, "detect_image", lambda image, session, config: [
        TrackDetection(track_id=1, sku="PEPSI", confidence=0.92, bbox=(0.26, 0.50, 0.34, 0.60))
    ])
    client = TestClient(api.app)
    assert client.post("/sessions/start", json={"session_id": "CAM-TEST", "cabinet_id": "CAB-01"}).status_code == 201
    try:
        response = client.post("/vision/sessions/CAM-TEST/frame?frame_index=0&timestamp_ms=1780000000000",
                               content=b"test-image", headers={"Content-Type": "image/jpeg"})
        assert response.status_code == 200
        assert response.json()["detections"][0]["sku"] == "PEPSI"
        assert response.json()["config"]["cabinet_id"] == "CAB-01"
    finally:
        client.post("/sessions/CAM-TEST/end")


def test_camera_frame_requires_session_and_image():
    client = TestClient(api.app)
    assert client.post("/vision/sessions/missing/frame?frame_index=0&timestamp_ms=1",
                       content=b"x", headers={"Content-Type": "image/jpeg"}).status_code == 404
    assert client.post("/sessions/start", json={"session_id": "EMPTY-CAM"}).status_code == 201
    try:
        assert client.post("/vision/sessions/EMPTY-CAM/frame?frame_index=0&timestamp_ms=1",
                           content=b"", headers={"Content-Type": "image/jpeg"}).status_code == 400
    finally:
        client.post("/sessions/EMPTY-CAM/end")
