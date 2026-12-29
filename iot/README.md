# Demo một tủ SCCS-29

Demo dùng React, Spring Boot và ESP32 qua USB serial. MQTT TLS vẫn có trong firmware cho tích hợp sau. Demo local không cần broker, Wi-Fi hoặc MySQL. API phần cứng chỉ bật với profile dev và quyền ADMIN.

## Đấu dây

Ngắt nguồn trước khi đấu. Đối chiếu nhãn trên module thực tế.

| Thiết bị | Nối tới |
|---|---|
| HX711 DT | ESP32 GPIO19 |
| HX711 SCK | ESP32 GPIO18 |
| HX711 VCC / GND | ESP32 3V3 / GND |
| Loadcell | E+, E−, A+, A− trên HX711 theo nhãn/datasheet |
| Nút tare thường hở | Một chân GPIO25, chân kia GND |
| Relay IN1 | ESP32 GPIO27, kiểm tra mức logic 3,3V tương thích |
| Relay VCC / GND | LM2596 OUT+ 5V / OUT− |
| Relay IN2, NC1 | Để trống |
| Adapter +12V | LM2596 IN+ và relay COM1 |
| Adapter GND | LM2596 IN− và dây âm khóa |
| LM2596 OUT+ / OUT− | VIN/5V và GND ESP32 |
| Relay NO1 | Dây dương khóa LY-03 |
| Diode 1N4007 | Vạch bạc vào dây dương khóa, đầu còn lại vào dây âm khóa |

Nút tare dùng INPUT_PULLUP nội bộ và chống dội 40 ms. Nhấn nối GPIO25 xuống GND, thả nút thì mạch hở. Bấm khi khay trống để lưu mốc zero. Nút này không thay thế hiệu chuẩn counts-per-gram.

GPIO21 là SDA của OLED tùy chọn. OLED còn cần SCL GPIO22, VCC 3V3 và GND. Mặc định OLED tắt. Có thể đặt SCCS_OLED_ENABLED thành 1 trong file cấu hình local nếu có đủ dây. GPIO21 không phải dây tín hiệu thứ ba của HX711.

Đo đầu ra LM2596 trước khi nối, chỉnh khoảng 5,0V. Kiểm tra dòng khóa, định mức nguồn và tiếp điểm relay. Với module có JD-VCC/VCC, chỉ nối jumper theo hướng dẫn của chính module. Không đưa 5V hoặc 12V vào GPIO. Nếu relay không tương thích mức 3,3V, cần mạch đệm phù hợp. Dùng điện trở giữ relay ở mức tắt khi khởi động theo loại module. Tránh cấp đồng thời USB và VIN nếu board không hỗ trợ. Để kiểm tra lần đầu, ngắt tải khóa và xác minh cực kích relay.

## Nạp firmware

Cài PlatformIO Core. Relay module của bộ demo được xác minh kích LOW trên GPIO27. Mặc định PlatformIO chọn demo-low và script chọn LOW. Dùng -RelayPolarity DISABLED để nạp bản tắt relay. Chỉ dùng HIGH với bo đã xác minh mức kích và tương thích logic 3,3V.

~~~powershell
& "$env:USERPROFILE/.platformio/penv/Scripts/pio.exe" device list
# Relay demo kích LOW
.\scripts\flash-cabinet.ps1 -Port COM3 -RelayPolarity LOW
# Tắt relay khi cần
.\scripts\flash-cabinet.ps1 -Port COM3 -RelayPolarity DISABLED
~~~

Đóng kết nối serial trong web hoặc dừng demo trước khi nạp. Khi chưa rõ cực kích, dùng -RelayPolarity DISABLED để nạp bản tắt relay.

## Chạy demo

Cần JDK 21, Maven, Node.js và npm. Từ thư mục gốc

~~~powershell
.\scripts\run-cabinet-demo.ps1
~~~

Mở http://127.0.0.1:5173 . Tài khoản dev được điền sẵn, admin@sccs.test và SccsDemo123!. Chọn cổng COM của ESP32 rồi bấm Kết nối. Mỗi cổng chỉ được một chương trình sử dụng. Bấm Quét lại nếu vừa cắm board. Nếu chưa có board, chế độ Mô phỏng cho phép thử tải và xung relay mô phỏng, có nhãn rõ trên giao diện.

Để hiệu chuẩn cân, làm trống khay rồi bấm Tare về 0. Đặt vật chuẩn, nhập số gram và bấm Hiệu chuẩn. Hệ số lưu vào NVS của ESP32. Nút Mở khóa gửi lệnh tới ESP32, kích relay trong 3 giây khi firmware đã bật relay. ACK xác nhận lệnh kích, chưa xác nhận chốt khóa thực sự mở. Dừng bằng Ctrl+C.

## Kiểm thử

~~~powershell
cd backend
mvn.cmd test
cd ../frontend
npm.cmd ci
npm.cmd run build
cd ../iot/firmware
pio run -e esp32dev -e demo-low -e demo-high
~~~

Bản demo dùng USB serial tại máy chạy backend. Không triển khai profile dev hoặc tài khoản mẫu ra Internet. Việc đo cân, kích relay và điện áp cần xác minh trên phần cứng thực tế.


## Kết nối Wi-Fi cho demo

Firmware demo dùng Wi-Fi 2,4 GHz và HTTP nội bộ có chữ ký HMAC. Web gọi ESP32 qua backend trên máy tính. Hai thiết bị cần cùng mạng LAN, không bật cô lập thiết bị. Dữ liệu không được mã hóa trên LAN, chỉ dùng trong mạng tin cậy.

1. Ngắt nguồn 12V của khóa trước khi nạp. Chạy `./scripts/setup-cabinet-network.ps1` tại thư mục gốc để tạo cặp khóa cục bộ. Giữ kín hai file khóa, không đưa lên Git.

2. Bấm Mô phỏng trên web nếu COM đang được dùng, cắm USB ESP32 và chạy `cd iot/firmware` rồi `pio run -e demo-low -t upload --upload-port COM3`. Đây là lần nạp ban đầu cho tính năng Wi-Fi.

3. Chạy `./scripts/setup-cabinet-network.ps1 -ShowSetupPassword` tại thư mục gốc để xem mật khẩu điểm truy cập SCCS-Cabinet-Setup. Khi ESP32 chưa kết nối Wi-Fi khoảng 15 giây, dùng điện thoại kết nối điểm truy cập này rồi mở http://192.168.4.1/setup.

4. Nhập tên và mật khẩu Wi-Fi 2,4 GHz của bạn. Trang hiển thị IP ESP32 khi kết nối thành công. Mật khẩu Wi-Fi được lưu trên ESP32. Không gửi mật khẩu lên Git hoặc chat.

5. Khởi động lại demo bằng `./scripts/run-cabinet-demo.ps1` để backend và giao diện nhận bản mới. Mở web, nhập IP vào mục Kết nối ESP32 qua mạng rồi bấm Kết nối Wi-Fi. Sau đó không cần COM3 để điều khiển. Giữ nguồn phù hợp cho ESP32, relay và khóa.

Nếu ESP32 đã lưu mạng nhưng cần đổi mạng, khi mạng cũ không truy cập được điểm thiết lập sẽ xuất hiện lại. Nếu đổi khóa HMAC, phải nạp lại firmware và dùng đúng cặp khóa ở backend.

ACK xác nhận ESP32 đã kích relay, chưa xác nhận chốt khóa thực sự mở. Chỉ nối khóa 12V sau khi kiểm tra dây, cực tính, định mức và thời gian cấp điện.
