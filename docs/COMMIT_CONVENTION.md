# Quy tắc commit SCCS

## Định dạng

Mỗi commit gắn với một issue Jira thực tế dùng định dạng

~~~text
SCCS-<số> <type>(<scope>): <mô tả ngắn>
~~~

Ví dụ

~~~text
SCCS-16 feat(auth): implement JWT login
SCCS-16 test(auth): add logout and expired token tests
SCCS-31 feat(ai): add YOLO26 inference
SCCS-29 fix(iot): handle MQTT reconnect
SCCS-33 fix(reconciliation): deduplicate weight events
~~~

Đặt mã Jira ở đầu để Jira nhận diện. Dùng mã US đang làm và mô tả thay đổi cụ thể.

## Type

| Type | Khi dùng |
|---|---|
| feat | Thêm tính năng |
| fix | Sửa lỗi |
| test | Thêm hoặc sửa test |
| docs | Cập nhật tài liệu |
| refactor | Tổ chức lại code mà giữ hành vi |
| build | Thay đổi công cụ build hoặc dependency |
| ci | Thay đổi pipeline |
| chore | Bảo trì cấu hình và công việc phụ trợ |

## Scope

Chọn tên module ngắn như auth, identity, cabinet, inventory, iot, ai, cart, payment, refund hoặc admin.

## Branch và PR

- Branch tính năng dùng feature/SCCS-16-jwt-auth-session.
- Branch sửa lỗi dùng fix/SCCS-<số>-<mô-tả>.
- Tạo branch từ dev sau khi dev đã được thiết lập.
- Mở PR về dev với tiêu đề chứa mã Jira, ví dụ SCCS-16 Implement JWT authentication.
- Ghi tóm tắt thay đổi, cách chạy test và Acceptance Criteria đã kiểm tra.
- Review và test trước khi merge. Chuyển dev lên main qua PR khi bản tích hợp ổn định.

## Lệnh mẫu

~~~powershell
git switch dev
git pull --ff-only origin dev
git switch -c feature/SCCS-16-jwt-auth-session
git add backend docs/SCCS-16-auth.postman_collection.json
git commit -m "SCCS-16 feat(auth): implement JWT authentication"
git push -u origin feature/SCCS-16-jwt-auth-session
~~~

Chỉ stage các file thuộc thay đổi của bạn. Nếu branch đã tồn tại, chuyển sang branch đó và kiểm tra trạng thái trước khi commit.
