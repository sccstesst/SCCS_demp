from __future__ import annotations

import argparse
import logging
from pathlib import Path
import time

from .backend_client import BackendEventClient
from .models import ActionEvent, DetectionFrame, TrackDetection, ZoneConfig
from .tracker_engine import ActionTrackingEngine

logger = logging.getLogger(__name__)


def run_yolo_tracking(
    model_path: str,
    source: str | int,
    session_id: str,
    config: ZoneConfig,
    tracker: str = "bytetrack.yaml",
    evidence_dir: str | None = None,
    backend_url: str | None = None,
    bearer_token: str | None = None,
) -> list[ActionEvent]:
    """Run Ultralytics YOLO26 tracking (best.pt from ST-12) with ByteTrack and emit SCCS ActionEvents."""
    try:
        from ultralytics import YOLO  # type: ignore
    except ImportError as exc:
        raise RuntimeError(
            "Ultralytics is not installed. Install with: pip install -r requirements-yolo.txt"
        ) from exc

    engine = ActionTrackingEngine(session_id=session_id, config=config)
    client = BackendEventClient(backend_url, bearer_token=bearer_token) if backend_url else None
    evidence_root = Path(evidence_dir) if evidence_dir else None
    if evidence_root:
        evidence_root.mkdir(parents=True, exist_ok=True)

    model = YOLO(model_path)
    frame_index = 0

    try:
        stream = model.track(source=source, stream=True, tracker=tracker, persist=True)
        for result in stream:
            now_ms = int(time.time() * 1000)
            detections: list[TrackDetection] = []
            boxes = getattr(result, "boxes", None)
            if boxes is not None and getattr(boxes, "is_track", False) and boxes.id is not None:
                track_ids = boxes.id.int().tolist()
                class_ids = boxes.cls.int().tolist()
                confs = boxes.conf.tolist()
                xyxyn = boxes.xyxyn.tolist()
                for tid, cid, conf, coords in zip(track_ids, class_ids, confs, xyxyn):
                    sku = config.class_to_sku.get(str(cid), f"CLASS_{cid}")
                    detections.append(
                        TrackDetection(
                            track_id=int(tid),
                            sku=sku,
                            confidence=float(conf),
                            bbox=(float(coords[0]), float(coords[1]), float(coords[2]), float(coords[3])),
                        )
                    )

            frame = DetectionFrame(
                frame_index=frame_index,
                timestamp_ms=now_ms,
                detections=detections,
            )
            evidence_path: str | None = None
            emitted = engine.process_frame(frame)
            if emitted and evidence_root is not None:
                try:
                    import cv2  # type: ignore

                    img = result.plot()
                    out_file = evidence_root / f"{session_id}_frame_{frame_index}.jpg"
                    cv2.imwrite(str(out_file), img)
                    evidence_path = str(out_file)
                    for ev in emitted:
                        ev.evidence["evidence_path"] = evidence_path
                except Exception as exc:
                    logger.warning("Failed to save evidence frame %s: %s", frame_index, exc)

            if client:
                for ev in emitted:
                    client.send_event(ev)

            frame_index += 1
    except Exception as exc:
        logger.error("Camera/YOLO stream interrupted for session_id=%s: %s", session_id, exc)
        raise
    finally:
        final_events = engine.flush()
        if client:
            for ev in final_events:
                client.send_event(ev)

    return engine.events


def main() -> None:
    parser = argparse.ArgumentParser(description="Run SCCS YOLO26 + ByteTrack action detector")
    parser.add_argument("--model", required=True, help="Path to best.pt from ST-12")
    parser.add_argument("--source", default="0", help="Camera index (e.g. 0) or video file path")
    parser.add_argument("--config", default="config/zones.example.json", help="Zone config JSON")
    parser.add_argument("--session-id", required=True, help="Active shopping session ID from EP04")
    parser.add_argument("--tracker", default="bytetrack.yaml", help="Ultralytics tracker config")
    parser.add_argument("--evidence-dir", default="evidence", help="Directory for evidence snapshots")
    parser.add_argument("--backend-url", default=None, help="Backend REST endpoint for AI events")
    args = parser.parse_args()

    logging.basicConfig(level=logging.INFO)
    source: str | int = int(args.source) if args.source.isdigit() else args.source
    config = ZoneConfig.from_json_file(args.config)
    events = run_yolo_tracking(
        model_path=args.model,
        source=source,
        session_id=args.session_id,
        config=config,
        tracker=args.tracker,
        evidence_dir=args.evidence_dir,
        backend_url=args.backend_url,
    )
    logger.info("Tracking finished. Total emitted events: %d", len(events))


if __name__ == "__main__":
    main()
