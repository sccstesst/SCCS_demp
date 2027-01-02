# Hướng dẫn sử dụng mã nguồn SCCS

## Lấy mã nguồn

Trên Windows, mở PowerShell tại thư mục bạn muốn lưu dự án.

```powershell
git clone --branch feature/SCCS-29-mqtt-team-testing-guide https://github.com/sccstesst/SCCS_demp.git
cd SCCS_demp
```

## Cấu trúc chính

| Thư mục | Nội dung |
|---|---|
| `backend` | Spring Boot, API và xử lý dữ liệu |
| `frontend` | Giao diện React |
| `iot/firmware` | Firmware ESP32 dùng PlatformIO |
| `docs` | Tài liệu dự án |

## Chạy ứng dụng khi phát triển

Cần Java 21, Maven, Node.js và npm. Từ thư mục dự án, mở PowerShell riêng
cho mỗi tiến trình.

Backend

```powershell
cd backend
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Frontend

```powershell
cd frontend
npm ci
npm run dev
```

Mở http://localhost:5173/ để xem giao diện.
Nhấn Ctrl+C trong cửa sổ tương ứng để dừng.

## Build firmware

Cài PlatformIO trước. Từ thư mục gốc của dự án

```powershell
pio run -d iot/firmware -e demo-low
```

Kết quả `SUCCESS` xác nhận build hoàn tất.
Môi trường `demo-low` dành cho phần cứng dùng mức kích relay LOW.
Xác nhận phiên bản phù hợp với phần cứng trước khi nạp.

Sau khi nạp bằng công cụ PlatformIO, có thể mở Serial Monitor với cổng USB
thực tế của máy. Ví dụ nếu thiết bị dùng COM3

```powershell
pio device monitor --port COM3 --baud 115200
```

## Xem dữ liệu

- Trang trạm phần cứng nằm tại http://localhost:5173/cabinet-demo.html.
- Chế độ mô phỏng dùng để xem giao diện khi không có thiết bị.
- Số đo trong Serial Monitor xác nhận dữ liệu tại thiết bị.
  Để xác nhận luồng MQTT, cần quan sát dữ liệu mới tại backend và trên web.

## Phạm vi

Tài liệu này hướng dẫn sử dụng mã nguồn và build. Cấu hình môi trường
mạng cần được cung cấp riêng. Chưa có hướng dẫn thiết lập MQTT/TLS
cho một môi trường mới trong tài liệu này.
