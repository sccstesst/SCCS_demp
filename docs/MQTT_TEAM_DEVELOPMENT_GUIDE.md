# Phát triển SCCS khi không có tủ thật

## Mục đích

Giải thích nhóm cần kết nối mạng nào, có thể làm gì khi không có phần cứng và cách mô phỏng thiết bị để kiểm tra MQTT.

## Tóm tắt

- Không phải mọi thành viên đều cần ở cùng mạng LAN với ESP32.
- Khi chỉ làm giao diện hoặc nghiệp vụ backend, mỗi người có thể chạy stack Docker trên máy mình. Browser, frontend, backend và broker MQTT giao tiếp qua localhost và mạng Docker nội bộ.
- Khi ESP32 thật tham gia, ESP32 phải truy cập được máy chạy Mosquitto qua LAN/VPN. Cấu hình hiện tại dùng TLS cổng `8883` cho ESP32.
- Nút **Mô phỏng** hiện có trong dashboard chỉ giả lập trạng thái trong `CabinetDemoService`; nó không publish MQTT. MQTT console hiện cần thiết bị gửi telemetry và ACK thật.
- Giải pháp nhóm nên dùng là thêm một MQTT cabinet simulator chạy cùng Docker Compose, nói cùng topic/payload với firmware nhưng không điều khiển relay vật lý.

## Mạng theo cách chạy

| Cách chạy | Cần LAN tới tủ thật? | Luồng chính | Dùng để |
| --- | --- | --- | --- |
| UI simulator hiện có | Không | Browser → Frontend → Backend simulator | Làm UI, thử cân và tương tác demo |
| MQTT simulator đề xuất | Không cần tủ; các service ở cùng Docker network | Simulator → Mosquitto → Backend → UI | Kiểm tra broker, topic, auth, telemetry, command và ACK |
| ESP32 thật | Có đường mạng từ ESP32 tới broker host | ESP32 → Mosquitto → Backend → UI | Tích hợp cân, relay và khóa thật |

### Làm việc độc lập trên laptop

Mỗi thành viên chạy `docker compose --env-file mqtt/local-credentials.env up -d --build` trên máy của mình. Backend truy cập broker qua hostname Compose `mosquitto:1883`; frontend gọi backend qua Nginx `/api`. Không cần IP LAN hay board ESP32.

Nếu chưa có MQTT simulator, dùng **Mô phỏng** để phát triển UI và logic dashboard. Không chọn **Kết nối MQTT** để mong thấy số cân giả lập: MQTT console chỉ báo online khi backend nhận status/telemetry mới từ ESP32 hoặc simulator.

### Dùng ESP32 thật

ESP32 và máy chạy Docker phải liên lạc được. ESP32 cấu hình broker là `mqtts://<IP-LAN-máy-chạy-Docker>:8883`; mở cổng này trên Windows Firewall cho mạng Private. Chứng thư broker phải có IP đó trong SAN. Không dùng `localhost` trong cấu hình ESP32 vì localhost của ESP32 là chính nó.

Điện thoại quét QR chỉ cần truy cập frontend bằng IP LAN. Việc QR mở được web không chứng minh ESP32 đang nối MQTT; đây là hai đường kết nối riêng.

## Simulator hiện tại và phần còn thiếu

### Đang có

`CabinetDemoService` có endpoint `/api/admin/cabinet-demo/*` cho simulator, USB và kết nối LAN trực tiếp. Chế độ simulator tạo dữ liệu trong backend để UI thử cân/relay không cần ESP32.

`MqttCabinetService` kết nối broker và subscribe:

- `sccs/cabinets/<cabinetId>/status`
- `sccs/cabinets/<cabinetId>/weight/+`
- `sccs/cabinets/<cabinetId>/ack`

Backend publish command lên `sccs/cabinets/<cabinetId>/command`, rồi đợi ACK tối đa 5 giây. Status/weight được xem là mới trong khoảng 15 giây. Một MQTT test đầy đủ vì thế cần tiến trình thiết bị giả gửi telemetry và ACK, không chỉ một lệnh `mosquitto_pub` rời rạc.

### Chưa có

Repo hiện chưa có chương trình giả lập thiết bị MQTT. Nút simulator không kiểm thử broker ACL, payload, reconnect, retained status hoặc ACK. MQTT firmware hiện hỗ trợ lệnh relay `UNLOCK`/`LOCK`; Tare/CAL chưa hỗ trợ qua MQTT.

## Thiết kế MQTT simulator đề xuất

Tạo service phát triển riêng, ví dụ `mqtt-simulator`, chạy trong Compose và chỉ bật bằng profile `simulator`. Service dùng credential thiết bị, kết nối `mosquitto:1883` trong Docker network. Listener nội bộ 1883 không publish ra host; broker vẫn yêu cầu username/password và ACL.

Simulator cần:

1. Publish retained status `online=true` lúc kết nối và heartbeat định kỳ dưới 15 giây.
2. Publish cân ở topic `weight/A`, gồm `cabinetId`, `trayId`, `eventId`, `timestampMs`, `raw`, `calibrated`, `grams`.
3. Subscribe `command`, xác thực `cabinetId`, `sequence` và thời hạn lệnh.
4. Khi nhận `UNLOCK`, giả lập relay active 3 giây rồi ACK `pulse_started`; với `LOCK`, giả lập relay nhả rồi ACK `relay_off`.
5. Có Last Will retained `{"online":false}` khi mất kết nối bất thường.
6. Cho phép đổi tải và tạo lỗi mạng để thử telemetry, offline, reconnect và timeout ACK.
7. Chỉ chạy simulator **hoặc** ESP32 thật cho cùng `cabinetId`, không chạy cả hai cùng lúc.

Payload mẫu theo firmware:

**Status — `sccs/cabinets/cabinet-001/status`**

```json
{
  "cabinetId": "cabinet-001",
  "online": true,
  "door": "UNKNOWN",
  "relayPulseActive": false,
  "trayACalibrated": true,
  "trayBCalibrated": false,
  "timestamp": 1798700000
}
```

**Weight — `sccs/cabinets/cabinet-001/weight/A`**

```json
{
  "cabinetId": "cabinet-001",
  "trayId": "A",
  "eventId": "cabinet-001-sim-1",
  "sessionId": null,
  "timestampMs": 1798700000000,
  "raw": 838421,
  "calibrated": true,
  "grams": 0.0
}
```

Backend command có dạng:

```json
{
  "cabinetId": "cabinet-001",
  "sessionId": "demo-session-id",
  "requestId": "request-id-from-backend",
  "action": "UNLOCK",
  "sequence": 42,
  "issuedAt": 1798700000,
  "expiresAt": 1798700020
}
```

Simulator phải echo `requestId`, `sessionId`, `sequence` và `cabinetId` trong ACK ở topic `ack`, cùng `result` là `pulse_started` hoặc `relay_off`. Backend không tự giả lập ACK khi đang ở MQTT mode.

## Cách nhóm kiểm thử

### UI không phụ thuộc MQTT

1. Chạy Docker Compose local.
2. Đăng nhập Admin/Restocker, mở dashboard và chọn **Mô phỏng**.
3. Thử tải cân, Tare/CAL demo và các trạng thái UI.
4. Kết quả chỉ xác minh UI/backend demo, chưa xác minh broker MQTT.

### MQTT end-to-end không có ESP32

Sau khi simulator được thêm vào Compose:

1. Chạy broker, backend, frontend và MQTT simulator bằng profile `simulator`.
2. Mở dashboard, chọn **Kết nối MQTT**.
3. Kiểm tra broker/device/scale online, cân và thời điểm cập nhật.
4. Đổi tải từ simulator, xác nhận UI nhận giá trị mới.
5. Bấm mở khóa, xác nhận simulator nhận command, trả ACK và giả lập pulse 3 giây.
6. Dừng simulator; sau khi heartbeat cũ quá 15 giây, backend phải báo offline. Chạy lại simulator để kiểm tra reconnect.

`mqtt-simulator` chưa được implement. Hiện tại bước MQTT end-to-end cần ESP32 thật hoặc công cụ MQTT thủ công có tiến trình theo dõi command và publish ACK đúng `requestId`.

### Phần cứng thật

Sau khi simulator và backend demo ổn định, cấu hình ESP32 tới broker TLS trên IP LAN, bật board và kiểm tra telemetry/ACK. Không dùng simulator với cùng `cabinetId` lúc ESP32 đang chạy vì backend có thể nhận dữ liệu từ hai nguồn.

## Làm việc theo nhóm

- **Phát triển riêng:** mỗi thành viên chạy broker/backend local và dùng UI simulator hoặc MQTT simulator riêng. Không cần mạng LAN chung.
- **Tích hợp nhóm:** chỉ cần broker dùng chung khi mọi người cần xem cùng thiết bị/topic. Thành viên truy cập qua mạng riêng/VPN và dùng credential riêng theo ACL.
- Không mở broker MQTT trực tiếp ra Internet. Không commit `mqtt/local-credentials.env`, password file, private key, `device_config.h` hoặc credential thật.
- Nếu dùng chung broker, cấp `cabinetId` riêng cho từng simulator, cấu hình ACL và `SCCS_CABINET_ID` tương ứng. Không cho nhiều simulator/ESP32 điều khiển cùng một tủ trong cùng phiên test.
- MQTT simulator nên là issue riêng dưới EP04/IoT hoặc SCCS-29; không trộn simulator vào firmware sản phẩm.

## Kết luận

Nhóm có thể code hàng ngày mà không có tủ bên cạnh. UI simulator hiện tại giúp làm giao diện và luồng demo cơ bản. Muốn kiểm tra tích hợp MQTT không có ESP32, cần bổ sung MQTT device simulator riêng trong Compose. ESP32 thật chỉ cần ở vòng xác minh phần cứng cuối.
