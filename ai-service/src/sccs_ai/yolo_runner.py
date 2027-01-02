from __future__ import annotations

import argparse
import logging
from pathlib import Path
import time

from .backend_client import BackendEventClient
from .models import ActionEvent, ActionType, DetectionFrame, TrackDetection, ZoneConfig
from .tracker_engine import ActionTrackingEngine
from .tracking_stream import TrackingStream

logger = logging.getLogger(__name__)

# Helpful COCO class mapping when testing with a pretrained model before ST-12 best.pt is ready
COCO_DEMO_SKU_MAP: dict[str, str] = {
    "39": "PEPSI",   # COCO bottle
    "41": "COCA",    # COCO cup
    "67": "SKU3",    # COCO cell phone
}


def resolve_sku(
    class_id: int,
    config: ZoneConfig,
    model_names: dict[int, str] | None = None,
    demo_coco: bool = False,
) -> str:
    key = str(class_id)
    if demo_coco and key in COCO_DEMO_SKU_MAP:
        return COCO_DEMO_SKU_MAP[key]
    if not demo_coco and key in config.class_to_sku:
        return config.class_to_sku[key]
    if model_names and class_id in model_names:
        return str(model_names[class_id]).upper()
    return f"CLASS_{class_id}"


def draw_overlay(
    frame_bgr,
    config: ZoneConfig,
    detections: list[TrackDetection],
    recent_events: list[ActionEvent],
):
    """Draw tray zones, interaction zone, tracked boxes, and recent action events on a BGR frame."""
    import cv2  # type: ignore

    img = frame_bgr.copy()
    h, w = img.shape[:2]

    def to_px(box: tuple[float, float, float, float]) -> tuple[int, int, int, int]:
        return (int(box[0] * w), int(box[1] * h), int(box[2] * w), int(box[3] * h))

    # Draw interaction zone (orange/yellow)
    ix1, iy1, ix2, iy2 = to_px(config.interaction_zone)
    cv2.rectangle(img, (ix1, iy1), (ix2, iy2), (0, 180, 255), 2)
    cv2.putText(img, "INTERACTION ZONE", (ix1 + 6, max(20, iy1 + 22)),
                cv2.FONT_HERSHEY_SIMPLEX, 0.6, (0, 180, 255), 2)

    # Draw tray zones (green)
    for name, box in config.tray_zones.items():
        tx1, ty1, tx2, ty2 = to_px(box)
        cv2.rectangle(img, (tx1, ty1), (tx2, ty2), (60, 210, 60), 2)
        cv2.putText(img, name, (tx1 + 6, max(20, ty1 + 22)),
                    cv2.FONT_HERSHEY_SIMPLEX, 0.6, (60, 210, 60), 2)

    # Draw tracked detections
    for det in detections:
        x1, y1, x2, y2 = to_px(det.bbox)
        cx, cy = det.center
        px, py = int(cx * w), int(cy * h)
        zone, tray = config.classify_point(cx, cy)
        zone_label = tray if tray else zone
        cv2.rectangle(img, (x1, y1), (x2, y2), (255, 160, 0), 2)
        cv2.circle(img, (px, py), 4, (0, 0, 255), -1)
        label = f"ID:{det.track_id} {det.sku} {det.confidence:.2f} [{zone_label}]"
        cv2.putText(img, label, (x1, max(18, y1 - 8)),
                    cv2.FONT_HERSHEY_SIMPLEX, 0.52, (255, 255, 255), 2)

    # Draw top HUD for recent events
    cv2.rectangle(img, (0, 0), (w, 30 + 22 * min(len(recent_events), 4)), (20, 20, 20), -1)
    cv2.putText(img, "SCCS AI Tracking (ST-13) | Press Q to quit", (10, 20),
                cv2.FONT_HERSHEY_SIMPLEX, 0.55, (230, 230, 230), 1)
    for idx, ev in enumerate(recent_events[-4:]):
        color = (0, 120, 255) if ev.action == ActionType.TAKE else (
            (80, 230, 80) if ev.action == ActionType.RETURN else (0, 230, 230)
        )
        text = f"{ev.action.value}: {ev.sku} (track={ev.track_id}, conf={ev.confidence:.2f})"
        cv2.putText(img, text, (10, 44 + idx * 22),
                    cv2.FONT_HERSHEY_SIMPLEX, 0.55, color, 2)

    return img


def run_yolo_tracking(
    model_path: str,
    source: str | int,
    session_id: str,
    config: ZoneConfig,
    tracker: str = "bytetrack.yaml",
    evidence_dir: str | None = None,
    backend_url: str | None = None,
    bearer_token: str | None = None,
    show: bool = False,
    demo_coco: bool = False,
    classes: list[int] | None = None,
    tracking_api_url: str | None = None,
) -> list[ActionEvent]:
    """Run Ultralytics YOLO tracking (best.pt from ST-12 or pretrained) with ByteTrack."""
    try:
        from ultralytics import YOLO  # type: ignore
    except ImportError as exc:
        raise RuntimeError(
            "Ultralytics is not installed. Install with: pip install -r requirements-yolo.txt"
        ) from exc

    cv2 = None
    if show or evidence_dir:
        import cv2 as _cv2  # type: ignore
        cv2 = _cv2

    engine = ActionTrackingEngine(session_id=session_id, config=config)
    client = BackendEventClient(backend_url, bearer_token=bearer_token) if backend_url else None
    evidence_root = Path(evidence_dir) if evidence_dir else None
    if evidence_root:
        evidence_root.mkdir(parents=True, exist_ok=True)

    model = YOLO(model_path)
    dashboard = TrackingStream(tracking_api_url, session_id, config) if tracking_api_url else None
    frame_index = 0
    track_kwargs: dict[str, object] = {
        "source": source,
        "stream": True,
        "tracker": tracker,
        "persist": True,
    }
    if classes:
        track_kwargs["classes"] = classes
    elif demo_coco:
        track_kwargs["classes"] = [39, 41, 67]

    try:
        if dashboard:
            dashboard.start()
        stream = model.track(**track_kwargs)
        for result in stream:
            now_ms = int(time.time() * 1000)
            model_names = getattr(result, "names", None)
            detections: list[TrackDetection] = []
            boxes = getattr(result, "boxes", None)
            if boxes is not None and getattr(boxes, "is_track", False) and boxes.id is not None:
                track_ids = boxes.id.int().tolist()
                class_ids = boxes.cls.int().tolist()
                confs = boxes.conf.tolist()
                xyxyn = boxes.xyxyn.tolist()
                for tid, cid, conf, coords in zip(track_ids, class_ids, confs, xyxyn):
                    sku = resolve_sku(int(cid), config, model_names=model_names, demo_coco=demo_coco)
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
            emitted = engine.process_frame(frame)
            if dashboard:
                dashboard.send(frame)

            annotated = None
            if (show or (emitted and evidence_root is not None)) and cv2 is not None:
                base_img = getattr(result, "orig_img", None)
                if base_img is not None:
                    annotated = draw_overlay(base_img, config, detections, engine.events)

            if emitted:
                for ev in emitted:
                    logger.info(
                        "EVENT %s | sku=%s track=%s conf=%.2f event_id=%s",
                        ev.action.value, ev.sku, ev.track_id, ev.confidence, ev.event_id,
                    )
                if evidence_root is not None and annotated is not None and cv2 is not None:
                    out_file = evidence_root / f"{session_id}_frame_{frame_index}.jpg"
                    cv2.imwrite(str(out_file), annotated)
                    for ev in emitted:
                        ev.evidence["evidence_path"] = str(out_file)

            if client:
                for ev in emitted:
                    client.send_event(ev)

            if show and annotated is not None and cv2 is not None:
                cv2.imshow("SCCS AI Tracking (ST-13)", annotated)
                key = cv2.waitKey(1) & 0xFF
                if key in (ord("q"), ord("Q"), 27):
                    logger.info("User exited live webcam preview.")
                    break

            frame_index += 1
    except Exception as exc:
        logger.error("Camera/YOLO stream interrupted for session_id=%s: %s", session_id, exc)
        raise
    finally:
        if dashboard:
            dashboard.close()
        if show and cv2 is not None:
            cv2.destroyAllWindows()
        final_events = engine.flush()
        if client:
            for ev in final_events:
                client.send_event(ev)

    return engine.events


def main() -> None:
    parser = argparse.ArgumentParser(description="Run SCCS YOLO26 + ByteTrack action detector")
    parser.add_argument("--model", default="yolo11n.pt", help="Path to best.pt from ST-12 (or pretrained model)")
    parser.add_argument("--source", default="0", help="Camera index (e.g. 0) or video file path")
    parser.add_argument("--config", default="config/zones.example.json", help="Zone config JSON")
    parser.add_argument("--session-id", default="DEMO-CAM-01", help="Active shopping session ID from EP04")
    parser.add_argument("--tracker", default="bytetrack.yaml", help="Ultralytics tracker config")
    parser.add_argument("--evidence-dir", default="evidence", help="Directory for evidence snapshots")
    parser.add_argument("--backend-url", default=None, help="Backend REST endpoint for AI events")
    parser.add_argument("--tracking-api-url", default=None, help="AI tracking service URL for the live dashboard")
    parser.add_argument("--show", action="store_true", help="Display live OpenCV webcam window with zones & events")
    parser.add_argument("--demo-coco", action="store_true", help="Map COCO bottle/cup/phone to PEPSI/COCA/SKU3 for demo")
    args = parser.parse_args()

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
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
        tracking_api_url=args.tracking_api_url,
        show=args.show,
        demo_coco=args.demo_coco,
    )
    logger.info("Tracking finished. Total emitted events: %d", len(events))


if __name__ == "__main__":
    main()
