# Đối chiếu AI và cân

Mở `/admin-ai.html` trên frontend Docker và đăng nhập Admin. Mục **Đối chiếu AI + cân** có ba kịch bản mô phỏng độc lập với phần cứng.

## Kiểm thử mô phỏng

1. Chọn **Demo khớp** để xem TAKE, chênh lệch khối lượng và giỏ dự kiến.
2. Chọn **Demo lệch** để xem trạng thái cần kiểm tra.
3. Chọn **Demo lấy rồi trả** để thấy giỏ dự kiến trở về rỗng.
4. Chọn phiên đã lưu để xem lại dữ liệu trong DB.

## Kiểm thử trực tiếp

1. Cần ESP32 gửi số cân đã hiệu chuẩn và dịch vụ AI có model/runtime nhận diện sẵn sàng.
2. Mở **Tạo phiên đối chiếu trực tiếp**, nhập mã phiên, mã tủ MQTT và khối lượng tham chiếu theo SKU. Mỗi khối lượng tính bằng gram, gồm cả bao bì.
3. Bắt đầu đối chiếu. Chờ ít nhất ba mẫu cân ổn định trước khi lấy hàng.
4. Trong Camera AI, bật camera và bắt đầu nhận diện bằng cùng mã phiên. Giữ trang mở để trình duyệt chuyển sự kiện AI tới Spring Boot.
5. Lấy hoặc đặt sản phẩm, chờ cân ổn định. Xem giỏ dự kiến và sai lệch trong mục đối chiếu.
6. Dừng ghi đối chiếu khi kiểm thử xong.

Phiên trực tiếp lấy mẫu từ snapshot cân của tủ MQTT mặc định đang theo dõi. Mỗi phiên lưu sự kiện và mẫu cân riêng. Các hành động cách nhau tối đa 2,5 giây được ghép thành nhóm. Mỗi nhóm tìm ba mẫu ổn định trước và sau hành động trong cửa sổ 10 giây. Ngưỡng mặc định chỉ phục vụ thử nghiệm và cần đo lại trên thiết bị thực tế.

Đặt model sản phẩm tại `ai-service/models/best.pt`. Khi dựng lại dịch vụ AI với runtime YOLO, đặt `SCCS_VISION_ENABLED=1` trong môi trường build Compose. Runtime được cài khi build, còn model phải do dự án cung cấp.

AI web chuyển tiếp sự kiện qua trình duyệt. Nếu đóng trang trước khi gửi xong, hàng đợi chưa gửi sẽ mất. Luồng này chưa kết nối thanh toán, tồn kho chính thức hoặc tự xác nhận phiên mua hàng.
