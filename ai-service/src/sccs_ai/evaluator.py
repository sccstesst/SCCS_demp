from __future__ import annotations

import argparse
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
import time

from .models import ActionType, DetectionFrame, TrackDetection, ZoneConfig
from .tracker_engine import ActionTrackingEngine


@dataclass
class Scenario:
    name: str
    description: str
    frames: list[DetectionFrame]
    expected: list[tuple[str, ActionType]]


@dataclass
class ScenarioResult:
    name: str
    description: str
    expected: list[tuple[str, ActionType]]
    predicted: list[tuple[str, ActionType]]
    tp: int
    fp: int
    fn: int
    duplicates: int
    avg_latency_ms: float
    p95_latency_ms: float


def _box(cx: float, cy: float, w: float = 0.08, h: float = 0.10) -> tuple[float, float, float, float]:
    return (
        max(0.0, cx - w / 2),
        max(0.0, cy - h / 2),
        min(1.0, cx + w / 2),
        min(1.0, cy + h / 2),
    )


def build_standard_scenarios() -> list[Scenario]:
    t0 = 1_780_000_000_000

    # 1. Single Pepsi TAKE (stays outside for several frames -> must emit only 1 TAKE)
    s1_frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.92, bbox=_box(0.30, 0.55))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.91, bbox=_box(0.30, 0.55))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.89, bbox=_box(0.32, 0.30))]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.88, bbox=_box(0.35, 0.05))]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.87, bbox=_box(0.35, 0.04))]),
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[TrackDetection(track_id=1, sku="PEPSI", confidence=0.86, bbox=_box(0.35, 0.04))]),
    ]

    # 2. Multi-item TAKE (Pepsi + Coca)
    s2_frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[
            TrackDetection(track_id=1, sku="PEPSI", confidence=0.93, bbox=_box(0.25, 0.55)),
            TrackDetection(track_id=2, sku="COCA", confidence=0.90, bbox=_box(0.65, 0.80)),
        ]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[
            TrackDetection(track_id=1, sku="PEPSI", confidence=0.92, bbox=_box(0.25, 0.55)),
            TrackDetection(track_id=2, sku="COCA", confidence=0.91, bbox=_box(0.65, 0.80)),
        ]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[
            TrackDetection(track_id=1, sku="PEPSI", confidence=0.89, bbox=_box(0.25, 0.28)),
            TrackDetection(track_id=2, sku="COCA", confidence=0.88, bbox=_box(0.65, 0.30)),
        ]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[
            TrackDetection(track_id=1, sku="PEPSI", confidence=0.88, bbox=_box(0.25, 0.05)),
            TrackDetection(track_id=2, sku="COCA", confidence=0.87, bbox=_box(0.65, 0.05)),
        ]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[
            TrackDetection(track_id=1, sku="PEPSI", confidence=0.88, bbox=_box(0.25, 0.04)),
            TrackDetection(track_id=2, sku="COCA", confidence=0.87, bbox=_box(0.65, 0.04)),
        ]),
    ]

    # 3. Take then Return before checkout
    s3_frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.92, bbox=_box(0.40, 0.58))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.91, bbox=_box(0.40, 0.58))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.90, bbox=_box(0.40, 0.25))]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.89, bbox=_box(0.40, 0.05))]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.89, bbox=_box(0.40, 0.05))]),
        # Student puts Pepsi back into TRAY_A
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.90, bbox=_box(0.40, 0.25))]),
        DetectionFrame(frame_index=6, timestamp_ms=t0 + 600, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.91, bbox=_box(0.42, 0.58))]),
        DetectionFrame(frame_index=7, timestamp_ms=t0 + 700, detections=[TrackDetection(track_id=5, sku="PEPSI", confidence=0.92, bbox=_box(0.42, 0.58))]),
    ]

    # 4. Move inside tray / between trays -> 0 events
    s4_frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=7, sku="COCA", confidence=0.93, bbox=_box(0.20, 0.55))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=7, sku="COCA", confidence=0.93, bbox=_box(0.45, 0.58))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[TrackDetection(track_id=7, sku="COCA", confidence=0.92, bbox=_box(0.75, 0.60))]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[TrackDetection(track_id=7, sku="COCA", confidence=0.92, bbox=_box(0.75, 0.82))]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=7, sku="COCA", confidence=0.92, bbox=_box(0.50, 0.84))]),
    ]

    # 5. Brief hand occlusion + ByteTrack ID switch (10 -> 99) -> 0 false events
    s5_frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=10, sku="SKU3", confidence=0.91, bbox=_box(0.50, 0.58))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=10, sku="SKU3", confidence=0.91, bbox=_box(0.50, 0.58))]),
        # Hand occludes item for 2 frames
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[]),
        # Item reappears with a NEW ByteTrack track_id=99 near the same tray position
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[TrackDetection(track_id=99, sku="SKU3", confidence=0.90, bbox=_box(0.52, 0.59))]),
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[TrackDetection(track_id=99, sku="SKU3", confidence=0.91, bbox=_box(0.52, 0.59))]),
    ]

    # 6. Prolonged occlusion / track lost inside tray without exit trajectory -> UNKNOWN
    s6_frames = [
        DetectionFrame(frame_index=0, timestamp_ms=t0 + 0, detections=[TrackDetection(track_id=12, sku="PEPSI", confidence=0.90, bbox=_box(0.30, 0.58))]),
        DetectionFrame(frame_index=1, timestamp_ms=t0 + 100, detections=[TrackDetection(track_id=12, sku="PEPSI", confidence=0.90, bbox=_box(0.30, 0.58))]),
        DetectionFrame(frame_index=2, timestamp_ms=t0 + 200, detections=[]),
        DetectionFrame(frame_index=3, timestamp_ms=t0 + 300, detections=[]),
        DetectionFrame(frame_index=4, timestamp_ms=t0 + 400, detections=[]),
        DetectionFrame(frame_index=5, timestamp_ms=t0 + 500, detections=[]),
        DetectionFrame(frame_index=6, timestamp_ms=t0 + 600, detections=[]),
    ]

    return [
        Scenario("single_take_pepsi", "Lấy 1 lon Pepsi (nhiều frame ngoài khay)", s1_frames, [("PEPSI", ActionType.TAKE)]),
        Scenario("multi_item_take", "Lấy nhiều sản phẩm (Pepsi + Coca)", s2_frames, [("PEPSI", ActionType.TAKE), ("COCA", ActionType.TAKE)]),
        Scenario("take_then_return", "Lấy rồi đặt lại trước checkout", s3_frames, [("PEPSI", ActionType.TAKE), ("PEPSI", ActionType.RETURN)]),
        Scenario("in_tray_reposition", "Di chuyển lon trong khay và giữa 2 khay", s4_frames, []),
        Scenario("short_occlusion_id_switch", "Che khuất ngắn + đổi Track ID (10 -> 99)", s5_frames, []),
        Scenario("prolonged_occlusion_unknown", "Mất track trong khay không đủ bằng chứng", s6_frames, [("PEPSI", ActionType.UNKNOWN)]),
    ]


def evaluate_scenarios(scenarios: list[Scenario], config: ZoneConfig | None = None) -> dict[str, object]:
    cfg = config or ZoneConfig()
    results: list[ScenarioResult] = []
    total_tp = total_fp = total_fn = total_dup = 0
    all_latencies: list[float] = []

    for idx, sc in enumerate(scenarios, start=1):
        engine = ActionTrackingEngine(session_id=f"EVAL-{idx:02d}", config=cfg)
        latencies: list[float] = []
        for frame in sc.frames:
            t_start = time.perf_counter()
            engine.process_frame(frame)
            latencies.append((time.perf_counter() - t_start) * 1000.0)
        engine.flush()

        predicted = [(e.sku, e.action) for e in engine.events]
        exp_counter = Counter(sc.expected)
        pred_counter = Counter(predicted)

        tp = sum(min(exp_counter[k], pred_counter[k]) for k in exp_counter)
        fp = sum(max(0, pred_counter[k] - exp_counter[k]) for k in pred_counter)
        fn = sum(max(0, exp_counter[k] - pred_counter[k]) for k in exp_counter)
        duplicates = sum(max(0, pred_counter[k] - exp_counter[k]) for k in pred_counter if k in exp_counter)

        sorted_lat = sorted(latencies)
        avg_lat = sum(sorted_lat) / len(sorted_lat) if sorted_lat else 0.0
        p95_lat = sorted_lat[int(0.95 * (len(sorted_lat) - 1))] if sorted_lat else 0.0

        total_tp += tp
        total_fp += fp
        total_fn += fn
        total_dup += duplicates
        all_latencies.extend(latencies)

        results.append(
            ScenarioResult(
                name=sc.name,
                description=sc.description,
                expected=sc.expected,
                predicted=predicted,
                tp=tp,
                fp=fp,
                fn=fn,
                duplicates=duplicates,
                avg_latency_ms=round(avg_lat, 4),
                p95_latency_ms=round(p95_lat, 4),
            )
        )

    precision = total_tp / (total_tp + total_fp) if (total_tp + total_fp) else 1.0
    recall = total_tp / (total_tp + total_fn) if (total_tp + total_fn) else 1.0
    f1 = (2 * precision * recall / (precision + recall)) if (precision + recall) else 0.0
    sorted_all = sorted(all_latencies)
    overall_avg_ms = sum(sorted_all) / len(sorted_all) if sorted_all else 0.0
    overall_p95_ms = sorted_all[int(0.95 * (len(sorted_all) - 1))] if sorted_all else 0.0

    return {
        "precision": round(precision, 4),
        "recall": round(recall, 4),
        "f1": round(f1, 4),
        "tp": total_tp,
        "fp": total_fp,
        "fn": total_fn,
        "duplicate_count": total_dup,
        "avg_latency_ms": round(overall_avg_ms, 4),
        "p95_latency_ms": round(overall_p95_ms, 4),
        "scenarios": results,
    }


def render_markdown_report(summary: dict[str, object]) -> str:
    lines = [
        "# Báo cáo đánh giá Tracking & Action Event Detection (`SCCS-32` / `ST-13`)",
        "",
        "## 1. Tổng hợp chỉ số",
        "",
        "| Chỉ số | Kết quả |",
        "|---|---|",
        f"| Event Precision | **{summary['precision']:.4f}** |",
        f"| Event Recall | **{summary['recall']:.4f}** |",
        f"| Event F1 | **{summary['f1']:.4f}** |",
        f"| True Positives (TP) | {summary['tp']} |",
        f"| False Positives (FP) | {summary['fp']} |",
        f"| False Negatives (FN) | {summary['fn']} |",
        f"| Lỗi đếm trùng (Duplicate Count) | **{summary['duplicate_count']}** |",
        f"| Độ trễ trung bình / frame | {summary['avg_latency_ms']:.4f} ms |",
        f"| Độ trễ P95 / frame | {summary['p95_latency_ms']:.4f} ms |",
        "",
        "## 2. Kết quả theo từng kịch bản",
        "",
        "| Kịch bản | Mô tả | Kỳ vọng | Dự đoán | TP/FP/FN | Trùng | Latency TB (ms) |",
        "|---|---|---|---|---|---|---|",
    ]
    for r in summary["scenarios"]:  # type: ignore[index]
        exp_str = ", ".join(f"{sku}:{act.value}" for sku, act in r.expected) or "(none)"
        pred_str = ", ".join(f"{sku}:{act.value}" for sku, act in r.predicted) or "(none)"
        lines.append(
            f"| `{r.name}` | {r.description} | {exp_str} | {pred_str} | {r.tp}/{r.fp}/{r.fn} | {r.duplicates} | {r.avg_latency_ms:.4f} |"
        )
    lines.append("")
    return "\n".join(lines)


def main() -> None:
    parser = argparse.ArgumentParser(description="Run SCCS-32 tracking evaluation benchmark")
    parser.add_argument("--output", default=None, help="Optional Markdown report output path")
    args = parser.parse_args()

    summary = evaluate_scenarios(build_standard_scenarios())
    report = render_markdown_report(summary)
    if args.output:
        out = Path(args.output)
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(report, encoding="utf-8")
    print(report)


if __name__ == "__main__":
    main()
