# Changelog

## 2026-12-25

### Sửa lỗi bảo mật
- **Logout không thu hồi refresh token.** Nguyên nhân: điều kiện `if` bị ngược. Hậu quả: token vẫn dùng được sau logout; request không kèm token bị 500.
- **Phát hiện dùng lại token nhưng không thu hồi được.** Nguyên nhân: exception làm transaction rollback. Cách sửa: `noRollbackFor = InvalidTokenException.class`.

### Quan sát
- Thêm `CorrelationIdFilter` và truyền ID qua Reactor context vào MDC.
- Log JSON (ECS) khi chạy bằng Compose.
- Ghi log lỗi hệ thống, request bị từ chối, đăng ký, đăng nhập, logout. Không log mật khẩu, token, email.

### Test và chất lượng
- Thêm unit test, integration test với Testcontainers, JaCoCo, Spotless.

### Thu hồi và dọn token
- Ghi `tokenVersion` vào Redis khi logout hoặc phát hiện dùng lại token.
- Thêm job hằng ngày xoá token đã hết hạn.
- Gỡ dependency Spring Cloud Gateway không dùng đến.

### Khác
- Truyền `REDIS_PASSWORD` vào container.
- Lỗi phía client (ví dụ sai content type) trả 4xx thay vì 500.

## 2026-12-24

### CI và container
- CI thêm test report, quét Trivy, pin action theo commit SHA, giới hạn quyền, tag image theo commit.
- Image chạy bằng user non-root.
- Compose thêm giới hạn memory, xoay vòng log, `start_period` cho healthcheck.

## Hạn chế đã biết

| Vấn đề | Ảnh hưởng | Hướng xử lý |
|---|---|---|
| Chưa có CD | Deploy thủ công | Deploy, smoke test, rollback khi có VPS |
| Chưa có role người xét duyệt, chưa có API cấp role | Chưa phục vụ được `review-service` | Bổ sung trước khi làm `review-service` |
| Gateway không kiểm tra `ver` | Access token của phiên khác còn dùng được tới khi hết hạn | Lưu `tokenVersion` vào Redis để gateway so sánh |
| Mã `AUTH_TOKEN_REUSE_DETECTED` không bao giờ được trả | Client không phân biệt được token bị dùng lại | Dùng exception riêng thay vì dò chuỗi message |
| Đăng ký trùng đồng thời trả 500 | Sai mã lỗi | Bắt `DataIntegrityViolationException`, trả 409 |
| Refresh đồng thời cùng một token chưa được khóa | Có thể cấp hai cặp token | Khóa bản ghi khi đọc |
| Token hết hạn không được dọn | Bảng tăng dần | Job định kỳ |
| WebFlux chạy cùng JPA blocking | Nghẽn event loop khi tải cao | Chuyển sang WebMVC |
| Dependency Gateway không dùng đến | Image và bề mặt tấn công lớn hơn | Gỡ khỏi `build.gradle` |
