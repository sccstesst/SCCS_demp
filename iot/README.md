# SCCS-29 — Firmware và đấu dây tủ

Firmware ESP32 DevKit V1, PlatformIO Arduino, hai HX711, OLED SSD1306, reed cửa, nút tare và relay 2 kênh dùng kênh 1. Sơ đồ tham chiếu là [Wokwi-Matched.fzz](hardware/Smart-Campus-Cabinet-Wokwi-Matched.fzz). Code cũ trong demo dùng một HX711 và relay GPIO26. Theo sơ đồ Fritzing, GPIO26 dành cho reed và relay dùng GPIO27.

## Đấu dây

Ngắt nguồn trước khi đấu. Đối chiếu nhãn chân thực tế trên từng module. Số GPIO bên dưới là số GPIO của ESP32, không phải thứ tự chân trên đầu cắm.

| Thiết bị | Chân | Nối tới |
|---|---|---|
| HX711 A | VCC / GND | 3V3 / GND ESP32 |
| HX711 A | DT / SCK | GPIO19 / GPIO18 |
| HX711 B | VCC / GND | 3V3 / GND ESP32 |
| HX711 B | DT / SCK | GPIO32 / GPIO33 |
| Loadcell A | E+, E−, A+, A− | Cùng nhãn trên HX711 A |
| Loadcell B | E+, E−, A+, A− | Cùng nhãn trên HX711 B |
| OLED | VCC / GND | 3V3 / GND |
| OLED | SDA / SCL | GPIO21 / GPIO22 |
| Reed cửa | SW1 / SW2 | GPIO26 / GND |
| Nút TARE | Hai tiếp điểm | GPIO25 / GND |
| Relay 5V | IN1 / GND | GPIO27 / GND chung |
| Relay 5V | VCC | 5V từ đầu ra buck đã đo và chỉnh |
| Buck LM2596 | IN+ / IN− | Nguồn 12V + / − |
| Buck LM2596 | OUT+ / OUT− | VIN 5V của ESP32 / GND chung, kiểm tra định mức board |
| Relay và khóa 12V | COM1 / NO1 | COM1 nối +12V, NO1 nối cực + khóa |
| Khóa 12V | Cực − | GND nguồn 12V |
| Diode dập xung | K / A | K vào cực + khóa, A vào cực − khóa |

Chỉ dùng sơ đồ diode trên cho khóa DC phù hợp. Kiểm tra dòng khóa, định mức tiếp điểm relay, nguồn và cầu chì. Không cấp 12V vào ESP32, HX711 hoặc GPIO. Đo OUT của buck trước khi nối ESP32. Không cấp cuộn khóa trực tiếp từ GPIO. Xác minh đầu vào relay tương thích logic 3,3V, cực kích hoạt và điện trở giữ trạng thái tắt khi ESP32 khởi động. Dùng mạch đệm phù hợp nếu module yêu cầu 5V. Không đồng thời cấp nguồn USB và VIN nếu board không hỗ trợ. Màu dây loadcell không thống nhất giữa nhà sản xuất, hãy xác nhận nhãn hoặc datasheet.

Reed chỉ cho biết cửa đóng/mở, không xác nhận chốt khóa đã khóa. Kiểm tra tiếp điểm bằng đồng hồ và chỉnh SCCS_REED_CLOSED_LEVEL nếu cần.

## Build và cấu hình

Trong thư mục `iot/firmware` với PlatformIO Core

~~~powershell
Copy-Item include/device_config.example.h include/device_config.h
# Điền Wi-Fi, URI mqtts://, CA PEM và tài khoản broker vào file local
pio run
pio run -t upload
pio device monitor -b 115200
~~~

`device_config.h` được Git bỏ qua. Mỗi tủ dùng một SCCS_CABINET_ID duy nhất. MQTT chỉ khởi động khi có Wi-Fi, URI TLS và CA. Relay mặc định bị vô hiệu hóa. Sau khi kiểm tra mức điện và cực kích hoạt, đặt SCCS_RELAY_ENABLED thành 1 và SCCS_RELAY_ACTIVE_LEVEL đúng với module trong file local. Không commit mật khẩu hoặc CA private key. Broker cần ACL chỉ cho backend được gửi lệnh đến đúng tủ.

## Hiệu chuẩn

Để hai khay trống và ổn định, gửi `TARE A` hoặc `TARE B` qua Serial. Nút GPIO25 tare cả hai khay. Đặt vật có khối lượng đã biết lên từng khay, gửi `CAL A 500` hoặc `CAL B 500` với số gram thực tế. Hệ số và điểm 0 được lưu trong NVS. Chỉ gửi gram khi khay đã hiệu chuẩn. Sau khi thay loadcell hoặc kết cấu, hiệu chuẩn lại. OLED hiển thị trạng thái cửa và số đo.

## MQTT

Topic gốc `sccs/cabinets/{cabinetId}`.

| Topic | Hướng | Nội dung |
|---|---|---|
| /command | Backend → ESP32 | JSON, QoS 1, không retain |
| /ack | ESP32 → Backend | requestId, sessionId, sequence, result |
| /weight/A và /weight/B | ESP32 → Backend | eventId, sessionId, timestampMs, trayId, raw, grams, calibrated |
| /status | ESP32 → Backend | online, door, relayPulseActive, trạng thái đo, timestamp; retain, có LWT offline |

Lệnh gồm `cabinetId`, `sessionId`, `requestId`, `sequence` tăng dần theo tủ, `issuedAt`, `expiresAt` tính bằng Unix giây và `action` là UNLOCK hoặc LOCK. Thời hạn tối đa 30 giây. ESP32 cần đồng bộ giờ qua NTP. Lệnh có cờ retained khi nhận, hết hạn, sai tủ hoặc sequence đã dùng bị từ chối. Broker phải cấm lưu retained command vì MQTT có thể bỏ cờ retained khi chuyển tiếp trực tiếp. Sequence được lưu trước khi kích relay. UNLOCK kích relay trong 3 giây. ACK pulse_started xác nhận xung điện đã được yêu cầu. LOCK tắt relay và kết thúc ngữ cảnh của phiên. Backend phải quản lý sequence bền vững và phiên, đồng thời xác nhận trạng thái cửa từ reed. Session trong firmware mất khi khởi động lại, cần backend đối soát. Khi chưa có phiên hoặc giờ chưa đồng bộ, trường tương ứng là null.

Contract này cần được backend EP04 và AI thống nhất trước khi tích hợp. Broker TLS, phần cứng thực và luồng backend chưa được kiểm thử trong môi trường phát triển này.

## Kiểm thử

Build bằng `pio run`. Test kiểm tra lệnh thuần C++ có thể chạy bằng g++ từ thư mục gốc

~~~powershell
g++ -std=c++17 iot/tests/command_guard_test.cpp -o iot/firmware/.pio/command_guard_test.exe
if ($LASTEXITCODE -eq 0) { & ./iot/firmware/.pio/command_guard_test.exe }
~~~

Trên bàn thử, kiểm tra từng khay, reed, nút tare, mất Wi-Fi, kết nối lại MQTT, ACK và lệnh trùng. Kiểm tra relay không nối tải trước khi thử khóa. Firmware mặc định không kích relay.
