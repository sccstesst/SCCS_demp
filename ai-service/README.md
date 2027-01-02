# SCCS AI Service — Tracking & Action Event Detection (`SCCS-32` / `ST-13`)

Service Python 3.11 triển khai **UC-05.01 (phần tracking và phát hiện hành động lấy/đặt lại)** kết hợp `best.pt` từ ST-12 và Ultralytics YOLO26 + ByteTrack (`bytetrack.yaml`).

## Cài đặt môi trường (Python 3.11)

```powershell
cd "d:\sccs demo\SCCS_demp\ai-service"
py -3.11 -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
pip install -e .
```

Nếu chạy trực tiếp với camera và model `best.pt` từ ST-12:

```powershell
pip install -r requirements-yolo.txt
```

## Chạy kiểm thử (`pytest`) và báo cáo đánh giá

```powershell
pytest -v
python -m sccs_ai.evaluator --output docs/SCCS-32-tracking-evaluation-report.md
```

## Chạy FastAPI Service

```powershell
uvicorn sccs_ai.api:app --host 127.0.0.1 --port 8090 --reload
```

Endpoints chính:
- `GET /health`
- `POST /sessions/start`
- `POST /sessions/{session_id}/frames`
- `GET /sessions/{session_id}/events`
- `POST /sessions/{session_id}/end`

## Chạy live Webcam với YOLO + ByteTrack (`--show`)

- **Khi chưa có `best.pt` từ ST-12 (demo nhanh bằng webcam laptop — nhận diện chai nước/ly/điện thoại):**
  ```powershell
  python -m sccs_ai.yolo_runner --model yolo11n.pt --source 0 --show --demo-coco --session-id DEMO-CAM-01
  ```
- **Khi đã có `best.pt` từ ST-12:**
  ```powershell
  python -m sccs_ai.yolo_runner --model path/to/best.pt --source 0 --show --config config/zones.example.json --session-id SESS-001 --backend-url http://127.0.0.1:8080/api/ai/events
  ```
  Nhấn phím `Q` hoặc `ESC` trên cửa sổ webcam để thoát.
