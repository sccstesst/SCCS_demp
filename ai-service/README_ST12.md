# Hướng dẫn test nhận diện SKU bằng Camera AI (ST-12 / SCCS-31)

## 1. Bàn giao & Mapping Class ID
- **Nhánh code:** `feature/SCCS-31-yolo-sku-detection` (kế thừa từ `feature/SCCS-32-ai-tracking-events`).
- **Model weights:** đặt file `best.pt` vào `ai-service/models/best.pt` *(file `.pt` là binary nên không commit lên Git, nhận trực tiếp từ nhóm AI / Google Drive)*.
- **Dataset config:** `ai-service/config/dataset.yaml` khớp thứ tự class ID trong `ai-service/config/zones.example.json`:
  - `0: PEPSI`
  - `1: COCA`
  - `2: SKU3`
- **Ngưỡng tin cậy mặc định:** `min_confidence = 0.55` (trong `config/zones.example.json`).

## 2. Cài đặt môi trường (Windows PowerShell)

```powershell
cd ai-service
py -3.10 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m pip install -r requirements-yolo.txt
```

> **Lưu ý Python version:** `pyproject.toml` yêu cầu `Python >= 3.11`.
> - Nếu dùng **Python 3.11+**: có thể cài `.\.venv\Scripts\python.exe -m pip install -e .`
> - Nếu dùng **Python 3.10**: dùng `$env:PYTHONPATH="src"` trước khi chạy (bên dưới).

## 3. Chạy test nhận diện với Webcam + ByteTrack

```powershell
cd ai-service
$env:PYTHONPATH="src"
.\.venv\Scripts\python.exe -m sccs_ai.yolo_runner --model models/best.pt --source 0 --show --config config/zones.example.json --session-id TEST-01
```

- Test bằng **video**: thay `--source 0` bằng `--source path\to\video.mp4`.
- Nhấn **`q`** trên cửa sổ OpenCV để thoát.

## 4. Checklist kiểm tra
1. Cửa sổ OpenCV hiển thị đủ 3 vùng: `TRAY_A`, `TRAY_B`, `INTERACTION_ZONE`.
2. Đưa sản phẩm vào khung hình → nhận diện đúng nhãn (`PEPSI`, `COCA`, `SKU3`) với confidence ≥ `0.55`.
3. Lấy sản phẩm từ khay qua vùng cửa → terminal ghi nhận sự kiện `TAKE`.
4. Đặt lại sản phẩm vào khay → terminal ghi nhận sự kiện `RETURN`.

## 5. Kết nối AI → Backend (ST-14)
- Phía `ai-service` đã sẵn sàng `BackendEventClient` (`backend_client.py`), có retry giữ nguyên `event_id` chống trùng.
- Khi Backend (`POST /api/ai/events`) hoàn tất, truyền thêm cờ:
  ```powershell
  --backend-url http://127.0.0.1:8080/api/ai/events
  ```
