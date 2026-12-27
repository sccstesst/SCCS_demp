# Quy trình Git và commit SCCS

## Nhánh và quan hệ

- `main` là bản ổn định.
- `dev` tích hợp các Epic đã hoàn thành.
- `epic/SCCS-14-identity-authentication` được tạo từ `dev`, tích hợp các US của EP01.
- `feature/SCCS-16-jwt-auth-session` triển khai ST-02, PR vào nhánh Epic.
- `fix/SCCS-<id>-<mô-tả>` dùng cho lỗi, tạo từ nhánh đích phù hợp.

Luồng PR của nhóm

~~~text
feature/SCCS-16-jwt-auth-session
  -> epic/SCCS-14-identity-authentication
  -> dev
  -> main
~~~

Tạo nhánh Epic trước từ dev. Tạo từng nhánh US từ nhánh Epic tương ứng. Mỗi PR US cần review và test trước khi merge vào Epic. Khi Epic đã tích hợp và nghiệm thu, mở PR Epic vào dev. Khi bản tích hợp ổn định, mở PR dev vào main.

## Commit

Dùng mã Jira thực tế ở đầu commit

~~~text
SCCS-<id> <type>(<scope>): <mô tả ngắn>
~~~

Ví dụ

~~~text
SCCS-16 feat(auth): implement JWT login
SCCS-16 refactor(auth): separate JPA repository
SCCS-16 test(auth): verify logout and token expiry
SCCS-31 feat(ai): add YOLO26 inference
SCCS-29 fix(iot): handle MQTT reconnect
~~~

| Type | Khi dùng |
|---|---|
| feat | Thêm tính năng |
| fix | Sửa lỗi |
| test | Thêm hoặc sửa test |
| docs | Cập nhật tài liệu |
| refactor | Tổ chức lại code giữ nguyên hành vi |
| build | Thay đổi build hoặc dependency |
| ci | Thay đổi pipeline |
| chore | Bảo trì cấu hình |

Scope là tên module ngắn như auth, identity, cabinet, inventory, iot, ai, cart, payment hoặc refund.

## Ví dụ tạo nhánh

Chỉ chạy lệnh tạo nhánh khi nhánh chưa tồn tại. Dùng tên Epic và US thực tế trên Jira.

~~~powershell
git switch dev
git pull --ff-only origin dev
git switch -c epic/SCCS-14-identity-authentication
git push -u origin epic/SCCS-14-identity-authentication
git switch -c feature/SCCS-16-jwt-auth-session
~~~

Sau khi code và test

~~~powershell
git add backend docs/SCCS-16-auth.postman_collection.json
git commit -m "SCCS-16 feat(auth): implement JWT authentication"
git push -u origin feature/SCCS-16-jwt-auth-session
~~~

Chọn đúng file thuộc US khi stage. Với nhánh đã tồn tại, dùng git switch để chuyển vào nhánh và kiểm tra git status.

## Pull Request

- PR US chọn base là nhánh Epic và compare là nhánh US.
- Tiêu đề chứa mã Jira, ví dụ `SCCS-16 Implement JWT authentication`.
- Mô tả ghi link Jira, thay đổi, kết quả test và phần cần review.
- Sau khi merge, cập nhật Jira theo quy trình nghiệm thu của nhóm.
- PR Epic vào dev dùng mã Epic, ví dụ `SCCS-14 Integrate identity and authentication`.

Commit và PR chứa mã Jira giúp GitHub for Atlassian liên kết hoạt động phát triển với issue. Trạng thái Jira chỉ tự chuyển nếu nhóm đã cấu hình automation hoặc workflow trigger.
