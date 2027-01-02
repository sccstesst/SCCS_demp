# Báo cáo đánh giá Tracking & Action Event Detection (`SCCS-32` / `ST-13`)

## 1. Tổng hợp chỉ số

| Chỉ số | Kết quả |
|---|---|
| Event Precision | **1.0000** |
| Event Recall | **1.0000** |
| Event F1 | **1.0000** |
| True Positives (TP) | 6 |
| False Positives (FP) | 0 |
| False Negatives (FN) | 0 |
| Lỗi đếm trùng (Duplicate Count) | **0** |
| Độ trễ trung bình / frame | 0.0086 ms |
| Độ trễ P95 / frame | 0.0377 ms |

## 2. Kết quả theo từng kịch bản

| Kịch bản | Mô tả | Kỳ vọng | Dự đoán | TP/FP/FN | Trùng | Latency TB (ms) |
|---|---|---|---|---|---|---|
| `single_take_pepsi` | Lấy 1 lon Pepsi (nhiều frame ngoài khay) | PEPSI:TAKE | PEPSI:TAKE | 1/0/0 | 0 | 0.0265 |
| `multi_item_take` | Lấy nhiều sản phẩm (Pepsi + Coca) | PEPSI:TAKE, COCA:TAKE | PEPSI:TAKE, COCA:TAKE | 2/0/0 | 0 | 0.0132 |
| `take_then_return` | Lấy rồi đặt lại trước checkout | PEPSI:TAKE, PEPSI:RETURN | PEPSI:TAKE, PEPSI:RETURN | 2/0/0 | 0 | 0.0060 |
| `in_tray_reposition` | Di chuyển lon trong khay và giữa 2 khay | (none) | (none) | 0/0/0 | 0 | 0.0019 |
| `short_occlusion_id_switch` | Che khuất ngắn + đổi Track ID (10 -> 99) | (none) | (none) | 0/0/0 | 0 | 0.0026 |
| `prolonged_occlusion_unknown` | Mất track trong khay không đủ bằng chứng | PEPSI:UNKNOWN | PEPSI:UNKNOWN | 1/0/0 | 0 | 0.0030 |
