import json

import httpx
import pytest

from sccs_ai.models import DetectionFrame, ZoneConfig
from sccs_ai.tracking_stream import TrackingStream


def test_stream_starts_forwards_and_ends():
    calls = []

    def respond(request):
        calls.append((request.url.path, json.loads(request.content) if request.content else None))
        return httpx.Response(201 if request.url.path == "/sessions/start" else 200)

    stream = TrackingStream("http://ai.test", "SESS-1", ZoneConfig(cabinet_id="CAB-2"),
                            transport=httpx.MockTransport(respond))
    stream.start()
    stream.send(DetectionFrame(frame_index=0, timestamp_ms=100, detections=[]))
    stream.close()
    assert [path for path, _ in calls] == ["/sessions/start", "/sessions/SESS-1/frames", "/sessions/SESS-1/end"]
    assert calls[0][1]["config"]["cabinet_id"] == "CAB-2"
    assert calls[1][1]["frame_index"] == 0


def test_failed_start_does_not_end_another_session():
    calls = []

    def respond(request):
        calls.append(request.url.path)
        return httpx.Response(409)

    stream = TrackingStream("http://ai.test", "existing", ZoneConfig(), transport=httpx.MockTransport(respond))
    with pytest.raises(httpx.HTTPStatusError):
        stream.start()
    stream.close()
    assert calls == ["/sessions/start"]


def test_frame_failure_stops_forwarding():
    calls = []

    def respond(request):
        calls.append(request.url.path)
        return httpx.Response(500 if request.url.path.endswith("/frames") else 200)

    stream = TrackingStream("http://ai.test", "SESS-2", ZoneConfig(), transport=httpx.MockTransport(respond))
    stream.start()
    frame = DetectionFrame(frame_index=0, timestamp_ms=100)
    stream.send(frame)
    stream.send(frame)
    stream.close()
    assert calls.count("/sessions/SESS-2/frames") == 1
