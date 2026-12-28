# Yêu cầu công nghệ SCCS

## 1. Mục đích và trạng thái

Tài liệu này đề xuất cấu hình môi trường chung cho nhóm phát triển Smart Campus Cabinet System. Phạm vi là MVP một tủ vật lý, bắt đầu với 3 SKU, có Web, AI, IoT và thanh toán mô phỏng.

Đặc tả SCCS quy định Java Spring Boot, ReactJS, MySQL, ESP32, MQTT và AI dùng YOLO26. Các phiên bản cụ thể bên dưới là **baseline đề xuất để nhóm chốt**. Chúng chưa phải kết quả kiểm thử tích hợp của repo. Sau khi chạy thử thành công, ghi phiên bản chính xác vào các file khóa và cập nhật tài liệu này.

## 2. Phiên bản dùng chung

| Thành phần | Phiên bản đề xuất | Ghi chú |
|---|---|---|
| JDK | **Eclipse Temurin JDK 21 LTS**, bản vá 21.0.x mới nhất được nhóm kiểm thử | Cài JDK đầy đủ. Đặt JAVA_HOME trỏ đến JDK 21. |
| Java | **21** | Đặt release hoặc java.version bằng 21 trong Maven. |
| Spring Boot | **3.5.16** | Tương thích Java 21 theo tài liệu Spring Boot 3.5. |
| Maven | **3.9.11** qua Maven Wrapper | Commit wrapper để mọi người dùng cùng phiên bản. |
| React và React DOM | **19.3.1** | Dùng cùng phiên bản cho hai package. |
| Node.js | **24 LTS**, đề xuất 24.23.0 | Dùng để chạy công cụ frontend. |
| Vite | **8.4.6** | Yêu cầu Node 20.19+ hoặc 22.12+. Node 24 đáp ứng. |
| @vitejs/plugin-react | **6.4.0** | Peer dependency hỗ trợ Vite 8. |
| TypeScript | **5.9.3**, đề xuất | React có thể dùng JavaScript. Nhóm ưu tiên TypeScript cho contract API nếu thống nhất. |
| MySQL Community Server | **8.4 LTS**, bản vá 8.4.x | Khóa tag bản vá hoặc image digest khi triển khai chung. |
| MQTT Broker | **Eclipse Mosquitto 2.0.22**, đề xuất | Dùng cho môi trường phát triển và demo. Bật xác thực và giới hạn topic. |
| Python AI | **3.11.x** | Dùng virtual environment riêng. |
| Ultralytics | **8.4.263**, đề xuất | Dùng YOLO26 cho nhận diện SKU và tracking. Kiểm tra giấy phép trước khi chia sẻ hoặc triển khai. |
| PyTorch | **2.9.1**, đề xuất kiểm thử | Chọn wheel CPU hoặc CUDA phù hợp máy. Khóa thêm torchvision tương thích sau khi thử inference. |
| ESP32 Arduino core | **3.3.13**, đề xuất | Dùng Arduino framework. Chọn đúng biến thể board thực tế. |
| Git | Bản ổn định đang được nhóm sử dụng | Dùng GitHub để review qua Pull Request. |

Các số phiên bản package là đề xuất khởi đầu. Kiểm tra bản vá bảo mật và khả năng cài đặt trên máy nhóm trước khi khóa. Nếu thay đổi baseline, cập nhật lockfile và chạy lại kiểm thử liên quan.

## 3. Backend

### Công nghệ

- Java 21, Spring Boot 3.5, Maven, kiến trúc modular monolith.
- Spring Web cho REST API, Spring Validation để kiểm tra đầu vào.
- Spring Security cho xác thực và phân quyền Student, Operator, Admin.
- Spring Data JPA và MySQL Connector/J để lưu dữ liệu. Ưu tiên dependency management của Spring Boot.
- Flyway cho migration database. Mọi thay đổi schema dùng migration có phiên bản.
- Spring Mail với SMTP cho OTP email. Cấu hình SMTP qua biến môi trường.
- Spring Integration MQTT hoặc thư viện MQTT được nhóm thống nhất để giao tiếp broker.
- JUnit 5 và Spring Boot Test cho kiểm thử. Có thể dùng Testcontainers với MySQL khi môi trường cho phép.

### Trách nhiệm

Backend là nguồn dữ liệu nghiệp vụ chính cho tài khoản, tủ, sản phẩm, tồn kho, phiên mua, giỏ hàng, đơn hàng, thanh toán, trả hàng và hoàn tiền.

- Phân quyền tại API và kiểm tra quyền sở hữu dữ liệu.
- Không tự trừ tiền khi giỏ chưa được xác nhận.
- Chống xử lý trùng sự kiện và chống thanh toán, hoàn tiền trùng khi retry.
- Lưu giá tại thời điểm checkout. Giữ lịch sử giao dịch gốc.
- Ghi audit theo session, cabinet, event và transaction ID.
- Giữ trạng thái Unknown khi thiếu xác nhận. Chờ đối soát trước khi retry khoản tiền chưa rõ kết quả.

### Cấu hình và kiểm tra

Trong pom.xml đặt java.version bằng 21 và khóa phiên bản Spring Boot. Commit Maven Wrapper. Không ghi mật khẩu database, SMTP hoặc khóa ký token vào Git.

Lệnh kiểm tra từ thư mục backend sau khi có source và wrapper:

~~~powershell
java -version
javac -version
.\mvnw.cmd -version
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
~~~

## 4. Frontend

### Công nghệ

- React 19.3, React DOM 19.3, Vite 8 và Node.js 24 LTS.
- TypeScript là lựa chọn đề xuất. React vẫn hỗ trợ JavaScript nếu nhóm quyết định dùng JavaScript.
- React Router cho điều hướng. Fetch hoặc Axios cho REST API.
- WebSocket hoặc SSE nếu cần cập nhật giỏ hàng theo thời gian thực. Chốt một phương án với Backend.
- ESLint cho kiểm tra mã. Có thể dùng Vitest và React Testing Library cho kiểm thử giao diện.

### Phạm vi

- Student đăng nhập, quét QR, xem giỏ, thanh toán, trả hàng và xem lịch sử.
- Admin và Operator xem chức năng theo quyền, quản lý dữ liệu và theo dõi ngoại lệ.
- Hiển thị loading, empty, success và error. Không tự hiển thị Paid khi Backend chưa xác nhận.
- Không nhúng secret vào biến VITE_*. Các biến này có thể xuất hiện trong bundle trình duyệt.

### Cài và kiểm tra

Commit package.json và package-lock.json. Ghi Node 24 trong .nvmrc hoặc công cụ quản lý phiên bản tương đương.

~~~powershell
node --version
npm --version
npm ci
npm run dev
npm run build
~~~

Các lệnh npm chạy trong thư mục frontend sau khi tạo project Vite.

## 5. Database

Dùng MySQL 8.4 LTS với InnoDB và utf8mb4. Đồng bộ timezone lưu trữ, đề xuất UTC, và chuyển đổi khi hiển thị.

- Các nhóm dữ liệu chính gồm account, role, cabinet, location, product, inventory, shopping session, AI/IoT event, cart, order, payment, wallet, return, refund và audit.
- Dùng khóa ngoại và ràng buộc duy nhất cho các định danh cần chống trùng.
- Giao dịch cập nhật số dư, tồn kho và trạng thái cần có transaction phù hợp.
- Dùng kiểu số thập phân chính xác hoặc đơn vị tiền nguyên phù hợp. Không dùng số thực nhị phân để tính tiền.
- Tài khoản ứng dụng chỉ có quyền cần thiết. Tách thông tin kết nối theo môi trường.

## 6. AI Service với YOLO26

### 6.1. Công nghệ và model

| Thành phần | Baseline đề xuất |
|---|---|
| Python | 3.11.x, môi trường .venv riêng |
| Ultralytics | 8.4.263 |
| PyTorch | 2.9.1, chọn CPU hoặc CUDA theo máy |
| OpenCV | 4.x, khóa bản tương thích sau khi thử camera |
| Model khởi đầu | yolo26n.pt cho object detection |
| Model so sánh | yolo26s.pt nếu bản nano chưa đủ chính xác và máy đủ tài nguyên |
| Tracking | Thử ByteTrack qua Ultralytics, so sánh bằng lỗi đếm và độ trễ |
| Giao tiếp | REST với Backend, đề xuất FastAPI |

YOLO26 cung cấp nhận diện đối tượng. Model pretrained cần được fine-tune bằng ảnh SKU thực tế của tủ. Model không tự hiểu hành động lấy/trả hoặc quyết định thanh toán. Nhóm cần xây dựng logic theo dõi và xác nhận sự kiện riêng.

Phiên bản trên là đề xuất chưa được benchmark trên laptop nhóm. Khóa phiên bản Python packages và lưu thông tin CPU/GPU sau khi inference chạy thành công. Với GPU NVIDIA, chọn wheel PyTorch CUDA phù hợp driver theo hướng dẫn chính thức.

### 6.2. Thu thập và gán nhãn

- Bắt đầu với 3 SKU đã chốt. Ví dụ Pepsi, Coca và SKU thứ ba của nhóm.
- Dùng camera USB ở vị trí lắp thực tế. Thu ảnh nhiều góc, ánh sáng, vị trí khay A/B và khoảng cách.
- Thu video lấy, đặt lại, nhiều sản phẩm, che khuất, tay đi qua và rung cửa.
- Gán bounding box và class ID cho từng sản phẩm nhìn thấy. Quy ước class ID phải khớp mã SKU trong Backend.
- Chia train/validation/test theo phiên quay để các frame gần nhau không lọt vào cả train và test.
- Lưu nhãn YOLO dạng class_id, x_center, y_center, width, height. Tọa độ chuẩn hóa theo kích thước ảnh.
- Lưu dataset.yaml với đường dẫn các tập và danh sách class. Video có người cần được quản lý quyền truy cập và thời hạn lưu.

### 6.3. Huấn luyện và đánh giá

Ví dụ lệnh sau dùng khi đã cài Ultralytics và chuẩn bị dataset. Các tham số là điểm khởi đầu để thử nghiệm.

~~~powershell
yolo detect train model=yolo26n.pt data=dataset.yaml epochs=100 imgsz=640
yolo detect val model=runs/detect/train/weights/best.pt data=dataset.yaml
~~~

Đường dẫn best.pt thực tế phụ thuộc thư mục output của lần chạy. Dùng tập test độc lập để đánh giá cuối cùng. Lưu phiên bản dataset, cấu hình, seed, model và báo cáo kết quả.

- Đo precision, recall, F1 theo SKU và confusion matrix.
- Đo event precision/recall cho lấy/trả, số lần đếm trùng và bỏ sót.
- Đo độ trễ từ hành động đến event trên laptop chạy demo.
- Mục tiêu precision/recall 90% trong kế hoạch là đề xuất ban đầu. Nhóm cần chốt ngưỡng nghiệm thu sau thử nghiệm.
- Không dùng mAP hoặc accuracy từng frame làm bằng chứng duy nhất cho tính đúng của giỏ hàng.

### 6.4. Tracking và phát hiện hành động

- Vĩnh phụ trách dataset, huấn luyện, inference và đánh giá detection.
- Uyên phụ trách tracking và sự kiện lấy/trả. Tái sử dụng detection từ Vĩnh.
- Dùng model.track với tracker đã chọn. Kiểm tra track ID có thể mất hoặc đổi khi bị che khuất.
- Định nghĩa vùng khay và vùng thao tác. Kết hợp hướng di chuyển, thời gian và trạng thái phiên để đề xuất TAKE hoặc RETURN.
- Một vật xuất hiện nhiều frame chỉ tạo một sự kiện cho cùng hành động. Chuyển động trong khay không mặc định là lấy hàng.
- Khi không đủ bằng chứng, gửi UNKNOWN hoặc đánh dấu cần kiểm tra. Không tự coi một lần mất track là lấy hàng.

Ví dụ gọi tracking sau khi đã có model đã huấn luyện và camera phù hợp.

~~~python
from ultralytics import YOLO

model = YOLO("best.pt")
for result in model.track(source=0, stream=True, tracker="bytetrack.yaml"):
    if result.boxes is not None and result.boxes.is_track:
        track_ids = result.boxes.id.int().tolist()
        # Đưa detection và track ID vào logic sự kiện của SCCS.
~~~

Đây chỉ là ví dụ nhận track ID. Service còn cần quản lý phiên, đóng camera, phục hồi lỗi và gửi event.

### 6.5. Kết nối Backend và IoT

- AI Service gửi event ID, track ID nếu có, Cabinet ID, Session ID, SKU, loại hành động, timestamp và confidence.
- Backend nhận trọng lượng theo khay từ MQTT của ESP32, ghép theo phiên và thời gian.
- Đối chiếu thay đổi trọng lượng với SKU và số lượng. Sai số lấy từ hiệu chuẩn Loadcell.
- Backend lưu MATCHED, MISMATCH hoặc UNKNOWN và bằng chứng. Chỉ MATCHED mới cập nhật giỏ.
- Event lặp không được cộng hoặc trừ giỏ hai lần. Không checkout khi còn ngoại lệ chưa giải quyết.
- Khi camera mất kết nối hoặc không đủ dữ liệu, báo trạng thái và ghi log. Không tự chuyển thành công.

### 6.6. Kịch bản kiểm thử AI

| Kịch bản | Kết quả mong đợi |
|---|---|
| Lấy một lon Pepsi | Nhận đúng SKU và phát một TAKE khi đủ bằng chứng |
| Lấy nhiều sản phẩm | Theo dõi từng sản phẩm, không đếm lặp |
| Lấy rồi đặt lại trước checkout | Phát TAKE và RETURN phù hợp |
| Di chuyển lon trong khay | Không ghi nhận lấy nếu chưa đủ căn cứ |
| Pepsi và Coca gần bằng trọng lượng | Dùng AI phân biệt SKU, Loadcell kiểm tra biến động |
| Tay che sản phẩm hoặc mất frame | UNKNOWN nếu không đủ bằng chứng |
| AI và Loadcell không khớp | Chuyển MISMATCH, chờ kiểm tra |

### 6.7. Nguồn chính thức

- YOLO26 và các kích thước model — https://docs.ultralytics.com/models/yolo26/
- Tracking — https://docs.ultralytics.com/modes/track/
- Định dạng dataset — https://docs.ultralytics.com/datasets/detect/
- Huấn luyện — https://docs.ultralytics.com/modes/train/
- PyTorch CPU và CUDA — https://pytorch.org/get-started/locally/
- Giấy phép Ultralytics — https://www.ultralytics.com/license

## 7. IoT và MQTT

### Phần cứng

- ESP32, hai Loadcell và hai HX711 cho khay A/B.
- Reed sensor đọc trạng thái cửa, OLED hiển thị, khóa điện 12 V và mạch điều khiển phù hợp.
- Camera USB nối laptop chạy AI Service.
- Xác nhận tải trọng Loadcell, vị trí gá khóa, khả năng quan sát tầng dưới và sơ đồ GPIO trước khi đấu nối.
- Reed chỉ xác nhận cửa mở/đóng. Nếu không có cảm biến chốt khóa, không kết luận khóa đã chốt từ trạng thái cửa.

### Firmware

Dùng Arduino-ESP32 3.3.13 làm baseline đề xuất. Có thể dùng Arduino IDE hoặc PlatformIO. Thống nhất một cách build và khóa phiên bản thư viện HX711, OLED và MQTT sau khi thử trên board.

- Hiệu chuẩn từng Loadcell bằng vật chuẩn. Lưu baseline và đo nhiễu thực tế.
- Gửi số đo theo khay, timestamp, event ID, Cabinet ID và Session ID khi có.
- Nhận lệnh có request ID và thời hạn. Gửi ACK theo kết quả thực thi, xử lý lệnh trùng.
- Gửi heartbeat và phục hồi kết nối MQTT. Không giả định lệnh đã thực thi chỉ vì đã gửi.
- Không hardcode mật khẩu Wi-Fi hoặc MQTT trong source được commit.

### MQTT contract đề xuất

| Topic | Hướng | Dữ liệu |
|---|---|---|
| cabinet/{cabinetId}/command | Backend → ESP32 | requestId, command, expiresAt |
| cabinet/{cabinetId}/ack | ESP32 → Backend | requestId, result, error |
| cabinet/{cabinetId}/weight | ESP32 → Backend | eventId, sessionId, tray, weightGram, timestamp |
| cabinet/{cabinetId}/status | ESP32 → Backend | online, doorState, timestamp |

Đề xuất QoS 1, heartbeat 10 giây và offline sau 30 giây. Lệnh không retain. Status có thể retain và dùng Last Will. Chốt schema, timeout, đồng bộ thời gian và quy tắc chống trùng cùng Backend trước khi tích hợp.

## 8. Thanh toán và hoàn tiền mô phỏng

- Dùng Mock Bank và Mock FAP Wallet. MVP không yêu cầu kết nối ngân hàng thật.
- Thanh toán thủ công dùng OTP theo policy. Auto Payment chỉ dùng Mock FAP Wallet sau khi có consent và xác thực.
- Đơn chỉ Paid khi nhận xác nhận thành công. Unknown phải được đối soát trước khi thử lại.
- Trả hàng sau thanh toán cần kiểm tra thời hạn, SKU, số lượng và bằng chứng AI/Loadcell.
- Hoàn về Mock FAP Wallet theo giá đã lưu trên đơn. Retry không cộng tiền hoặc tồn kho hai lần.
- VietQR thật và xác minh giao dịch ngân hàng là PoC ngoài luồng MVP chính.

## 9. Cấu trúc repo đề xuất

~~~text
SCCSdm/
  backend/
  frontend/
  ai-service/
  firmware/
  docs/
  docker-compose.yml
  README.md
~~~

Đây là cấu trúc đề xuất. Tài liệu này chưa tạo các thư mục hoặc file cấu hình trên. Có thể dùng Docker Compose cho MySQL và Mosquitto. Camera và ESP32 cần cấu hình truy cập thiết bị phù hợp với máy chạy.

## 10. Biến môi trường và Git

- Backend dùng biến cho DB URL, DB username/password, MQTT, SMTP và secret xác thực.
- Frontend chỉ chứa URL API công khai trong biến VITE_*.
- AI dùng đường dẫn model, camera index và URL Backend qua cấu hình.
- Firmware dùng file cấu hình cục bộ hoặc cơ chế cấp thông tin thiết bị phù hợp.
- Commit file .env.example chứa giá trị mẫu. Bỏ qua .env thật, credentials, .venv, node_modules, target và dữ liệu sinh ra khi train.
- Dùng nhánh feature theo chức năng, tạo Pull Request và review trước khi merge vào nhánh tích hợp.

## 11. Kiểm tra trước khi chốt phiên bản

1. Mỗi thành viên chạy java -version, node --version và python --version theo phần mình làm.
2. Backend build bằng Maven Wrapper và chạy test với MySQL 8.4.
3. Frontend chạy npm ci và npm run build từ lockfile.
4. AI chạy inference trên camera và xuất event thử nghiệm.
5. ESP32 gửi weight, status và ACK qua broker. Kiểm tra mất kết nối và phục hồi.
6. Chạy một phiên mua, thanh toán, trả hàng và hoàn tiền. Kiểm tra retry và event lặp.
7. Ghi phiên bản thực tế đã kiểm thử trong tài liệu, khóa dependency và review thay đổi.

## 12. Nguồn tham khảo chính thức

- Java và Temurin — https://adoptium.net/
- Spring Boot 3.5 system requirements — https://docs.spring.io/spring-boot/3.5/system-requirements.html
- Maven — https://maven.apache.org/
- React versions — https://react.dev/versions
- Node.js releases — https://nodejs.org/en/about/previous-releases
- Vite — https://vite.dev/guide/
- MySQL 8.4 — https://dev.mysql.com/doc/refman/8.4/en/
- Mosquitto — https://mosquitto.org/download/
- Ultralytics YOLO26 — https://docs.ultralytics.com/models/yolo26/
- PyTorch — https://pytorch.org/get-started/locally/
- Arduino ESP32 — https://docs.espressif.com/projects/arduino-esp32/en/latest/
- MQTT — https://mqtt.org/

Nguồn nghiệp vụ của nhóm gồm SCCS_01_overview.md, SCCS_02_backlog.md, SCCS_03_plan.md và SCCS_IT_Use_Case_Design_v2.1.md.
