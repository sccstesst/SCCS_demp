from __future__ import annotations

from dataclasses import dataclass, field
import math
import uuid

from .models import ActionEvent, ActionType, DetectionFrame, TrackDetection, ZoneConfig


@dataclass
class _TrackedObject:
    logical_id: int
    primary_track_id: int
    sku: str
    state: str  # PRESENT_IN_TRAY, LEAVING_TRAY, TAKEN, EXTERNAL, ENTERING_TRAY, UNCERTAIN
    last_zone: str
    last_tray: str | None
    last_center: tuple[float, float]
    first_seen_frame: int
    last_seen_frame: int
    last_timestamp_ms: int
    confirmed_in_tray: bool = False
    tray_dwell_frames: int = 0
    exit_frames: int = 0
    return_dwell_frames: int = 0
    missing_frames: int = 0
    episode_seq: int = 1
    confidences: list[float] = field(default_factory=list)
    merged_track_ids: list[int] = field(default_factory=list)
    trajectory: list[str] = field(default_factory=list)

    def avg_confidence(self) -> float:
        if not self.confidences:
            return 0.0
        window = self.confidences[-8:]
        return round(sum(window) / len(window), 4)

    def record_zone(self, zone: str, tray: str | None) -> None:
        label = tray if tray else zone
        if not self.trajectory or self.trajectory[-1] != label:
            self.trajectory.append(label)


class ActionTrackingEngine:
    """Tracks SKU detections across frames and emits deduplicated TAKE / RETURN / UNKNOWN events."""

    def __init__(self, session_id: str, config: ZoneConfig | None = None) -> None:
        self.session_id = session_id
        self.config = config or ZoneConfig()
        self._next_logical_id = 1
        self._objects: dict[int, _TrackedObject] = {}
        self._raw_to_logical: dict[int, int] = {}
        self._emitted_events: list[ActionEvent] = []
        self._emitted_ids: set[str] = set()
        self._last_timestamp_ms: int = 0
        self._last_frame_index: int = -1

    @property
    def events(self) -> list[ActionEvent]:
        return list(self._emitted_events)

    def process_frame(self, frame: DetectionFrame, evidence_path: str | None = None) -> list[ActionEvent]:
        self._last_timestamp_ms = frame.timestamp_ms
        self._last_frame_index = frame.frame_index
        new_events: list[ActionEvent] = []
        seen_logical_ids: set[int] = set()

        for det in frame.detections:
            logical_id = self._resolve_logical_id(det, frame.frame_index)
            seen_logical_ids.add(logical_id)
            ev = self._update_object(self._objects[logical_id], det, frame, evidence_path)
            if ev is not None:
                new_events.append(ev)

        # Handle tracks missing in this frame
        for logical_id, obj in list(self._objects.items()):
            if logical_id in seen_logical_ids:
                continue
            ev = self._handle_missing(obj, frame, evidence_path)
            if ev is not None:
                new_events.append(ev)

        return new_events

    def flush(self, evidence_path: str | None = None) -> list[ActionEvent]:
        """Finalize any in-flight exit or unresolved occlusion when a session ends."""
        emitted: list[ActionEvent] = []
        for obj in self._objects.values():
            if obj.state == "LEAVING_TRAY":
                if obj.avg_confidence() >= self.config.min_confidence:
                    ev = self._emit(
                        obj,
                        ActionType.TAKE,
                        self._last_timestamp_ms,
                        reason="SESSION_END_CONFIRMED_EXIT",
                        evidence_path=evidence_path,
                    )
                    obj.state = "TAKEN"
                else:
                    ev = self._emit(
                        obj,
                        ActionType.UNKNOWN,
                        self._last_timestamp_ms,
                        reason="LOW_CONFIDENCE_AT_SESSION_END",
                        evidence_path=evidence_path,
                    )
                    obj.state = "UNCERTAIN"
                if ev is not None:
                    emitted.append(ev)
        return emitted

    def _resolve_logical_id(self, det: TrackDetection, frame_index: int) -> int:
        if det.track_id in self._raw_to_logical:
            return self._raw_to_logical[det.track_id]

        # Attempt occlusion re-association if a recently missing track of the same SKU is nearby
        cx, cy = det.center
        best_match: _TrackedObject | None = None
        best_dist = float("inf")
        for obj in self._objects.values():
            if obj.sku != det.sku:
                continue
            if obj.state in ("TAKEN", "UNCERTAIN"):
                continue
            gap = frame_index - obj.last_seen_frame
            if gap <= 0 or gap > self.config.reid_max_gap_frames:
                continue
            dist = math.hypot(cx - obj.last_center[0], cy - obj.last_center[1])
            if dist <= self.config.reid_max_distance and dist < best_dist:
                best_dist = dist
                best_match = obj

        if best_match is not None:
            self._raw_to_logical[det.track_id] = best_match.logical_id
            if det.track_id not in best_match.merged_track_ids:
                best_match.merged_track_ids.append(det.track_id)
            return best_match.logical_id

        # Create a brand new tracked object
        logical_id = self._next_logical_id
        self._next_logical_id += 1
        zone, tray = self.config.classify_point(cx, cy)
        initial_state = "PRESENT_IN_TRAY" if zone == "TRAY" else "EXTERNAL"
        obj = _TrackedObject(
            logical_id=logical_id,
            primary_track_id=det.track_id,
            sku=det.sku,
            state=initial_state,
            last_zone=zone,
            last_tray=tray,
            last_center=(cx, cy),
            first_seen_frame=frame_index,
            last_seen_frame=frame_index,
            last_timestamp_ms=self._last_timestamp_ms,
            merged_track_ids=[det.track_id],
        )
        obj.record_zone(zone, tray)
        self._objects[logical_id] = obj
        self._raw_to_logical[det.track_id] = logical_id
        return logical_id

    def _update_object(
        self,
        obj: _TrackedObject,
        det: TrackDetection,
        frame: DetectionFrame,
        evidence_path: str | None,
    ) -> ActionEvent | None:
        cx, cy = det.center
        zone, tray = self.config.classify_point(cx, cy)

        obj.last_center = (cx, cy)
        obj.last_zone = zone
        if tray is not None:
            obj.last_tray = tray
        obj.last_seen_frame = frame.frame_index
        obj.last_timestamp_ms = frame.timestamp_ms
        obj.missing_frames = 0
        obj.confidences.append(det.confidence)
        obj.record_zone(zone, tray)

        if zone == "TRAY":
            if obj.state == "PRESENT_IN_TRAY":
                # Moving within tray or across trays never triggers TAKE
                obj.tray_dwell_frames += 1
                if obj.tray_dwell_frames >= self.config.min_dwell_frames:
                    obj.confirmed_in_tray = True
                return None

            if obj.state == "LEAVING_TRAY":
                # Returned back into tray before exit was confirmed -> no TAKE emitted
                obj.state = "PRESENT_IN_TRAY"
                obj.exit_frames = 0
                obj.tray_dwell_frames += 1
                return None

            if obj.state in ("EXTERNAL", "TAKEN", "ENTERING_TRAY", "UNCERTAIN"):
                obj.state = "ENTERING_TRAY"
                obj.return_dwell_frames += 1
                if obj.return_dwell_frames >= self.config.min_dwell_frames:
                    if obj.avg_confidence() >= self.config.min_confidence:
                        ev = self._emit(
                            obj,
                            ActionType.RETURN,
                            frame.timestamp_ms,
                            reason="ITEM_PLACED_IN_TRAY",
                            evidence_path=evidence_path,
                        )
                        obj.state = "PRESENT_IN_TRAY"
                        obj.confirmed_in_tray = True
                        obj.tray_dwell_frames = self.config.min_dwell_frames
                        obj.return_dwell_frames = 0
                        obj.exit_frames = 0
                        obj.episode_seq += 1
                        return ev
                    else:
                        ev = self._emit(
                            obj,
                            ActionType.UNKNOWN,
                            frame.timestamp_ms,
                            reason="LOW_CONFIDENCE_RETURN",
                            evidence_path=evidence_path,
                        )
                        obj.state = "UNCERTAIN"
                        obj.return_dwell_frames = 0
                        obj.episode_seq += 1
                        return ev
                return None

        # Object is in INTERACTION or OUTSIDE zone
        obj.return_dwell_frames = 0
        if obj.state == "PRESENT_IN_TRAY" and obj.confirmed_in_tray:
            obj.state = "LEAVING_TRAY"
            obj.exit_frames = 1 if zone == "OUTSIDE" else 0
            return None

        if obj.state == "LEAVING_TRAY":
            if zone == "OUTSIDE":
                obj.exit_frames += 1
            if obj.exit_frames >= self.config.exit_confirm_frames:
                if obj.avg_confidence() >= self.config.min_confidence:
                    ev = self._emit(
                        obj,
                        ActionType.TAKE,
                        frame.timestamp_ms,
                        reason="ITEM_MOVED_OUT_OF_TRAY",
                        evidence_path=evidence_path,
                    )
                    obj.state = "TAKEN"
                    obj.exit_frames = 0
                    return ev
                else:
                    ev = self._emit(
                        obj,
                        ActionType.UNKNOWN,
                        frame.timestamp_ms,
                        reason="LOW_CONFIDENCE_TAKE",
                        evidence_path=evidence_path,
                    )
                    obj.state = "UNCERTAIN"
                    obj.exit_frames = 0
                    return ev
            return None

        return None

    def _handle_missing(
        self,
        obj: _TrackedObject,
        frame: DetectionFrame,
        evidence_path: str | None,
    ) -> ActionEvent | None:
        if obj.state in ("TAKEN", "UNCERTAIN", "EXTERNAL"):
            return None

        obj.missing_frames += 1

        if obj.state == "LEAVING_TRAY":
            # Object already exited tray into interaction zone and disappeared
            if obj.missing_frames >= self.config.exit_confirm_frames:
                if obj.avg_confidence() >= self.config.min_confidence:
                    ev = self._emit(
                        obj,
                        ActionType.TAKE,
                        frame.timestamp_ms,
                        reason="ITEM_EXITED_VIA_INTERACTION_ZONE",
                        evidence_path=evidence_path,
                    )
                    obj.state = "TAKEN"
                    obj.exit_frames = 0
                    return ev
                else:
                    ev = self._emit(
                        obj,
                        ActionType.UNKNOWN,
                        frame.timestamp_ms,
                        reason="LOW_CONFIDENCE_EXIT",
                        evidence_path=evidence_path,
                    )
                    obj.state = "UNCERTAIN"
                    obj.exit_frames = 0
                    return ev
            return None

        if obj.state == "PRESENT_IN_TRAY" and obj.confirmed_in_tray:
            # Missing directly inside tray without exit trajectory -> never assume TAKE!
            if obj.missing_frames > self.config.occlusion_grace_frames:
                ev = self._emit(
                    obj,
                    ActionType.UNKNOWN,
                    frame.timestamp_ms,
                    reason="TRACK_LOST_IN_TRAY_WITHOUT_EXIT_EVIDENCE",
                    evidence_path=evidence_path,
                )
                obj.state = "UNCERTAIN"
                return ev

        return None

    def _emit(
        self,
        obj: _TrackedObject,
        action: ActionType,
        timestamp_ms: int,
        reason: str,
        evidence_path: str | None,
    ) -> ActionEvent | None:
        episode_key = f"obj-{obj.logical_id}-ep-{obj.episode_seq}"
        event_id = self.build_event_id(
            session_id=self.session_id,
            cabinet_id=self.config.cabinet_id,
            sku=obj.sku,
            action=action,
            episode_key=episode_key,
        )
        if event_id in self._emitted_ids:
            return None

        self._emitted_ids.add(event_id)
        evidence = {
            "tray_zone": obj.last_tray,
            "start_frame": obj.first_seen_frame,
            "end_frame": self._last_frame_index,
            "trajectory": list(obj.trajectory),
            "track_ids_merged": list(obj.merged_track_ids),
            "reason": reason,
        }
        if evidence_path:
            evidence["evidence_path"] = evidence_path

        event = ActionEvent(
            event_id=event_id,
            track_id=obj.primary_track_id,
            cabinet_id=self.config.cabinet_id,
            session_id=self.session_id,
            sku=obj.sku,
            action=action,
            timestamp=ActionEvent.format_utc_ms(timestamp_ms),
            confidence=obj.avg_confidence(),
            evidence=evidence,
        )
        self._emitted_events.append(event)
        return event

    @staticmethod
    def build_event_id(
        session_id: str,
        cabinet_id: str,
        sku: str,
        action: ActionType,
        episode_key: str,
    ) -> str:
        raw = f"sccs://{session_id}/{cabinet_id}/{sku}/{action.value}/{episode_key}"
        return str(uuid.uuid5(uuid.NAMESPACE_URL, raw))
