# ST-12 (SCCS-31) – Model YOLO26 & Dataset Mapping

## Đầu ra bàn giao
- Model weights: `ai-service/models/best.pt` (copy từ `best1.pt` đã train trên Google Colab).
- Dataset mapping: `ai-service/config/dataset.yaml` khớp thứ tự class ID với `ai-service/config/zones.example.json`:
  - `0: PEPSI`
  - `1: COCA`
  - `2: SKU3`
- Ngưỡng confidence mặc định: `0.55` (trong `config/zones.example.json`).

## Chạy test trực tiếp với camera + ByteTrack (tích hợp ST-13)

```powershell
cd d:\SCCS\demo\SCCS_demp\ai-service
.\.venv\Scripts\python.exe -m sccs_ai.yolo_runner --model models/best.pt --source 0 --show --config config/zones.example.json --session-id TEST-01
```
