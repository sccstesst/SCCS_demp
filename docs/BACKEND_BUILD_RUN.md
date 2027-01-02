# Build và chạy backend SCCS

## Yêu cầu

- Windows PowerShell
- Java 21
- Maven
- Mã nguồn SCCS và cấu hình cục bộ phù hợp với môi trường của bạn

## Kiểm tra công cụ

```powershell
java -version
mvn -version
```

## Build

```powershell
cd E:\A_Ki8\SCCSdm\backend
mvn -DskipTests package
```

Khi build thành công, tệp JAR được tạo trong thư mục `target`.
Lệnh trên bỏ qua kiểm thử.

## Chạy chế độ phát triển

```powershell
cd E:\A_Ki8\SCCSdm\backend
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Khi thấy `Started SccsApplication`, ứng dụng đã khởi động.
Cổng HTTP mặc định trong lần chạy phát triển là 8080.
Nhấn Ctrl+C để dừng tiến trình.

## Lưu ý

Hướng dẫn này chỉ bao gồm build và chạy ứng dụng. Cấu hình mạng,
thông tin xác thực và chứng chỉ được quản lý riêng trong môi trường cục bộ.
Không đưa mật khẩu, khóa hoặc dữ liệu chạy vào Git.
