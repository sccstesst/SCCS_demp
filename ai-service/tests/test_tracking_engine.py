from sccs_ai.evaluator import build_standard_scenarios, evaluate_scenarios
from sccs_ai.models import ActionType, DetectionFrame, TrackDetection, ZoneConfig
from sccs_ai.tracker_engine import ActionTrackingEngine


def _box(cx: float, cy: float, w: float = 0.08, h: float = 0.10) -> tuple[float, float, float, float]:
    return (cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)


def test_single_take_emits_exactly_one_event_with_stable_id():
    cfg = ZoneConfig(cabinet_id="CAB-01")
    engine = ActionTrackingEngine(session_id="SESS-100", config=cfg)
    t0 = 1_780_000_000_000

    frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.92, bbox=_box(0.30, 0.55))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.91, bbox=_box(0.30, 0.55))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.90, bbox=_box(0.30, 0.25))]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.89, bbox=_box(0.30, 0.05))]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.89, bbox=_box(0.30, 0.04))]),
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.89, bbox=_box(0.30, 0.04))]),
    ]
    for f in frames:
        engine.process_frame(f)
    engine.flush()

    assert len(engine.events) == 1
    ev = engine.events[0]
    assert ev.sku == "PEPSI"
    assert ev.action == ActionType.TAKE
    assert ev.cabinet_id == "CAB-01"
    assert ev.session_id == "SESS-100"
    assert ev.track_id == 1

    # Re-running the exact same sequence produces the exact same deterministic event_id
    engine_replay = ActionTrackingEngine(session_id="SESS-100", config=cfg)
    for f in frames:
        engine_replay.process_frame(f)
    assert engine_replay.events[0].event_id == ev.event_id


def test_take_then_return_emits_take_and_return_without_frame_duplicates():
    engine = ActionTrackingEngine(session_id="SESS-101")
    t0 = 1_780_000_000_000

    frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.91, bbox=_box(0.40, 0.56))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.91, bbox=_box(0.40, 0.56))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.90, bbox=_box(0.40, 0.25))]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.89, bbox=_box(0.40, 0.05))]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.89, bbox=_box(0.40, 0.05))]),
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.90, bbox=_box(0.40, 0.25))]),
        DetectionFrame(frame_index=6, timestamp_ms=t0 + 600, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.92, bbox=_box(0.42, 0.56))]),
        DetectionFrame(frame_index=7, timestamp_ms=t0 + 700, detections=[TrackDetection(track_id=3, sku="COCA", confidence=0.92, bbox=_box(0.42, 0.56))]),
    ]
    for f in frames:
        engine.process_frame(f)

    assert [(e.sku, e.action) for e in engine.events] == [
        ("COCA", ActionType.TAKE),
        ("COCA", ActionType.RETURN),
    ]
    assert engine.events[0].event_id != engine.events[1].event_id


def test_movement_inside_tray_never_emits_take():
    engine = ActionTrackingEngine(session_id="SESS-102")
    t0 = 1_780_000_000_000
    coords = [(0.15, 0.55), (0.35, 0.58), (0.70, 0.60), (0.70, 0.80), (0.30, 0.82)]
    for idx, (cx, cy) in enumerate(coords):
        engine.process_frame(
            DetectionFrame(
                frame_index=idx,
                timestamp_ms=t0 + idx * 100,
                detections=[TrackDetection(track_id=8, sku="PEPSI", confidence=0.94, bbox=_box(cx, cy))],
            )
        )
    engine.flush()
    assert engine.events == []


def test_short_occlusion_with_track_id_switch_reassociates_without_false_events():
    engine = ActionTrackingEngine(session_id="SESS-103")
    t0 = 1_780_000_000_000
    frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=10, sku="SKU3", confidence=0.92, bbox=_box(0.50, 0.58))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=10, sku="SKU3", confidence=0.92, bbox=_box(0.50, 0.58))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=77, sku="SKU3", confidence=0.91, bbox=_box(0.52, 0.59))]),
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[TrackDetection(track_id=77, sku="SKU3", confidence=0.91, bbox=_box(0.52, 0.59))]),
    ]
    for f in frames:
        engine.process_frame(f)
    engine.flush()
    assert engine.events == []


def test_track_lost_in_tray_without_exit_evidence_marks_unknown():
    engine = ActionTrackingEngine(session_id="SESS-104")
    t0 = 1_780_000_000_000
    frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=15, sku="PEPSI", confidence=0.90, bbox=_box(0.30, 0.58))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=15, sku="PEPSI", confidence=0.90, bbox=_box(0.30, 0.58))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[]),
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[]),
        DetectionFrame(frame_index=6, timestamp_ms=t0 + 600, detections=[]),
    ]
    for f in frames:
        engine.process_frame(f)

    assert len(engine.events) == 1
    assert engine.events[0].action == ActionType.UNKNOWN
    assert engine.events[0].evidence["reason"] == "TRACK_LOST_IN_TRAY_WITHOUT_EXIT_EVIDENCE"


def test_low_confidence_exit_marks_unknown_instead_of_take():
    engine = ActionTrackingEngine(session_id="SESS-105")
    t0 = 1_780_000_000_000
    frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=20, sku="COCA", confidence=0.40, bbox=_box(0.30, 0.58))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=20, sku="COCA", confidence=0.42, bbox=_box(0.30, 0.58))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[TrackDetection(track_id=20, sku="COCA", confidence=0.41, bbox=_box(0.30, 0.25))]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[TrackDetection(track_id=20, sku="COCA", confidence=0.40, bbox=_box(0.30, 0.05))]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=20, sku="COCA", confidence=0.40, bbox=_box(0.30, 0.04))]),
    ]
    for f in frames:
        engine.process_frame(f)

    assert len(engine.events) == 1
    assert engine.events[0].action == ActionType.UNKNOWN


def test_standard_benchmark_metrics_meet_precision_recall_and_zero_duplicates():
    summary = evaluate_scenarios(build_standard_scenarios())
    assert summary["precision"] == 1.0
    assert summary["recall"] == 1.0
    assert summary["f1"] == 1.0
    assert summary["duplicate_count"] == 0
