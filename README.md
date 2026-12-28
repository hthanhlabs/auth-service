# auth-service

Service quản lý tài khoản và phiên đăng nhập của hệ thống tuyển sinh: đăng ký, đăng nhập, cấp và xoay vòng token, đăng xuất.

Công nghệ: Java 21, Spring Boot (WebFlux), Spring Security, Spring Data JPA, Flyway, PostgreSQL, Redis, JWT (HS256).

## Vị trí trong hệ thống

```mermaid
flowchart LR
  C[Client] --> N[Nginx] --> G[API Gateway] --> A[auth-service]
  A --> DB[(PostgreSQL: auth_db)]
  A --> R[(Redis)]
  G --> R
  CS[config-server] -. cấu hình .-> A
  A -. đăng ký .-> E[eureka-server]
```

Port ứng dụng `9000`, port quản trị `9091`. Không port nào được publish ra ngoài Docker network.

## API

Base path: `/api/auth`. Body dạng `application/json`.

| Method | Path | Mục đích | Thành công |
|---|---|---|---|
| POST | `/register` | Tạo tài khoản | 201 |
| POST | `/login` | Đăng nhập bằng username hoặc email | 200 |
| POST | `/refresh` | Đổi refresh token lấy cặp token mới | 200 |
| POST | `/logout` | Thu hồi token | 200 |
| POST | `/users/{userId}/roles` | Gán role cho user (chỉ `ROLE_ADMIN`) | 200 |
| DELETE | `/users/{userId}/roles/{role}` | Gỡ role khỏi user (chỉ `ROLE_ADMIN`) | 200 |

### Đăng ký

```json
{ "username": "demo01", "email": "demo01@example.com", "password": "Passw0rd!123" }
```

Ràng buộc: `username` 3-50 ký tự; `email` đúng định dạng, tối đa 150; `password` 8-100 ký tự. Tài khoản mới có role `ROLE_USER`.

`data` trả về: `id`, `username`, `email`, `status`, `roles`, `createdAt`.

### Đăng nhập

```json
{ "identifier": "demo01", "password": "Passw0rd!123" }
```

`data` trả về: `tokenType`, `accessToken`, `issuedAt`, `accessExpiresInSeconds`, `accessExpiresAt`, `refreshToken`, `refreshExpiresInSeconds`, `refreshExpiresAt`, `user`.

### Refresh

```json
{ "refreshToken": "<refresh token>" }
```

### Logout

Header `Authorization: Bearer <access token>` và body `{ "refreshToken": "<refresh token>" }`. Cả hai đều tùy chọn; token không hợp lệ được bỏ qua và vẫn trả 200.

### Format response

Thành công:

```json
{
  "success": true,
  "status": 200,
  "code": "AUTH_LOGIN_SUCCESS",
  "message": "Authenticated successfully",
  "data": {},
  "path": "/api/auth/login",
  "traceId": "demo-trace-0001",
  "timestamp": "2026-12-25T08:26:01Z"
}
```

Lỗi có cùng cấu trúc, `success: false`, không có `data`, và có thêm `fieldErrors` khi validate thất bại.

| HTTP | Code | Khi nào |
|---|---|---|
| 400 | `AUTH_VALIDATION_FAILED` | Dữ liệu vi phạm ràng buộc |
| 400 | `AUTH_INVALID_INPUT` | JSON sai hoặc thiếu |
| 401 | `AUTH_INVALID_CREDENTIALS` | Sai tài khoản hoặc mật khẩu |
| 401 | `AUTH_INVALID_TOKEN` | Refresh token sai, hết hạn hoặc đã bị thu hồi |
| 401 | `AUTH_TOKEN_REUSE_DETECTED` | Refresh token đã bị thu hồi trước đó bị dùng lại — toàn bộ family bị thu hồi |
| 404 | `AUTH_RESOURCE_NOT_FOUND` | Thiếu dữ liệu hệ thống (role mặc định) |
| 403 | `AUTH_ACCESS_DENIED` | Không phải `ROLE_ADMIN` khi gọi API cấp/gỡ role |
| 409 | `AUTH_INVALID_ROLE_OPERATION` | Gỡ role cuối cùng của user |
| 409 | `AUTH_DUPLICATE_ACCOUNT` | Trùng username hoặc email |
| 423 | `AUTH_ACCOUNT_NOT_ACTIVE` | Tài khoản không ở trạng thái `ACTIVE` |
| 4xx | `AUTH_REQUEST_ERROR` | Lỗi request khác, ví dụ 415 |
| 500 | `AUTH_INTERNAL_ERROR` | Lỗi hệ thống, chi tiết chỉ nằm trong log |

## Bảo mật token

- **Access token:** JWT HS256, sống 15 phút. Claim: `jti`, `sub` (user id), `roles`, `ver`, `iat`, `exp`.
- **Refresh token:** chuỗi ngẫu nhiên, database chỉ lưu hash SHA-256. Cấu hình hiện tại sống 14 ngày.
- **Xoay vòng:** mỗi lần refresh, token cũ bị thu hồi và token mới giữ cùng `familyId`.
- **Phát hiện dùng lại:** dùng refresh token đã thu hồi trả `AUTH_TOKEN_REUSE_DETECTED`, thu hồi cả family và tăng `tokenVersion`; gateway so `ver` trong access token với `user:ver:<userId>` trong Redis để từ chối access token cũ ngay cả khi chưa hết hạn.
- **Logout:** thu hồi mọi refresh token của user; `jti` của access token được gửi kèm được ghi vào database và Redis (`revoked:jti:<jti>`). Gateway từ chối token có `jti` này.
- Mật khẩu được hash bằng BCrypt.
- Gateway cho phép bốn API trên không cần access token. Nginx giới hạn tần suất `/login`.
- **Phân quyền:** `ROLE_ADMIN` cấp/gỡ role qua header `X-User-Roles` (gateway gắn từ JWT); hai endpoint này không nằm trong public-paths, luôn cần Bearer token hợp lệ.

## Database

Migration nằm ở `src/main/resources/db/migration`.

| Bảng | Nội dung |
|---|---|
| `users` | Tài khoản, trạng thái, `token_version` |
| `roles`, `user_roles` | `ROLE_USER`, `ROLE_ADMIN` |
| `refresh_tokens` | Hash, family, hạn dùng, trạng thái thu hồi |
| `revoked_access_tokens` | `jti` đã thu hồi |

## Cấu hình

Cấu hình chính nằm ở `config-repo/auth-service/application.yml`.

| Biến | Bắt buộc | Mặc định | Ghi chú |
|---|---|---|---|
| `AUTH_DB_PASSWORD` | Có | - | Khớp với biến cùng tên bên PostgreSQL |
| `JWT_SECRET` | Có | - | Tối thiểu 32 byte, giống hệt gateway |
| `REDIS_PASSWORD` | Có | - | Giống Redis và gateway |
| `AUTH_DB_HOST`, `AUTH_DB_PORT`, `AUTH_DB_NAME`, `AUTH_DB_USERNAME` | Không | `postgres`, `5432`, `auth_db`, `auth_user` | |
| `JWT_ACCESS_TTL_SECONDS`, `JWT_REFRESH_TTL_DAYS` | Không | `900`, `14` | |
| `IMAGE_TAG` | Không | `latest` | Nên đặt `sha-<commit>` khi deploy |

## Chạy bằng Docker

Cần chạy trước: PostgreSQL, Redis, config-server, eureka-server.

```bash
cp .env.example .env      # điền giá trị thật, không commit
chmod 600 .env
docker compose pull
docker compose up -d --wait
```

## Phát triển và test

```bash
./gradlew spotlessApply                                      # sửa định dạng
./gradlew spotlessCheck test jacocoTestCoverageVerification  # giống CI
```

| Test | Kiểm tra |
|---|---|
| `JwtServiceTest` | Claim, chữ ký sai, token hết hạn |
| `AuthServiceSecurityTest` | Logout và phát hiện dùng lại token |
| `AuthApiIntegrationTest` | Luồng API trên PostgreSQL thật (cần Docker, không có thì bị bỏ qua) |
| `CorrelationIdTest` | Correlation ID ở response và log |
| `GlobalExceptionHandlerTest` | Content type sai trả 415 |

Coverage tối thiểu 50% số dòng. Report: `build/reports/jacoco/test/html/index.html`.

## Quan sát

- **Log:** JSON (ECS) khi chạy bằng Compose. Trường `correlationId` lấy từ `X-Correlation-Id`, `X-Request-Id` hoặc `X-Trace-Id`; không có thì tự sinh.
- **Health:** `http://localhost:9091/actuator/health` (trong container).
- **Metrics:** `http://localhost:9091/actuator/prometheus`.

```bash
docker compose logs | grep <correlation-id>
```

## CI

Mỗi PR vào `main`: quality check, test, coverage, build image, quét Trivy (chặn lỗi CRITICAL/HIGH đã có bản vá).

Sau khi merge: push image lên Docker Hub với tag `sha-<commit>` và `latest`.

## Lịch sử và hạn chế

Xem [CHANGELOG.md](CHANGELOG.md).
