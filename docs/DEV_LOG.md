# Nhật ký Phát triển theo Ngữ cảnh & Thời gian (DEV_LOG.md)

Tài liệu này ghi lại chi tiết **từng thay đổi, từng file đã tạo/sửa, lý do kỹ thuật, quyết định thiết kế và kết quả xác minh** theo đúng mốc thời gian thực trong quá trình phát triển **Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ** trên nhánh `feat/ai-driven-mvp`.

- **Tài liệu liên quan:** [AGENTS.md](../AGENTS.md) | [SRS.md](./SRS.md) | [SPEC.md](./SPEC.md) | [PLAN.md](./PLAN.md) | [AI_DRIVEN_WORKFLOW.md](./AI_DRIVEN_WORKFLOW.md) | [CHANGELOG.md](../CHANGELOG.md)

---

## [2026-12-21 03:50:53 +07:00] — Khởi động phiên AI-Driven & Nhánh `feat/ai-driven-mvp`

### Ngữ cảnh
- Người dùng cho phép triển khai tối đa toàn bộ dự án theo các phương án khuyến nghị, áp dụng quy trình AI-Driven, test trực tiếp trên MySQL local (`MySQL80`), ghi lại toàn bộ thay đổi theo thời gian & ngữ cảnh, đẩy code lên nhánh mới (không sửa `main`), và dùng Graphify vẽ sơ đồ dự án trực quan.

### Khảo sát môi trường thực tế
- **Git:** Nhánh ban đầu `main`, remote `origin = https://github.com/HigaWateru/review-knowlegde-for-student-app.git`. Đã tạo và chuyển sang nhánh `feat/ai-driven-mvp`.
- **Java:** OpenJDK Temurin `21.0.11+10` LTS. Không có global `mvn` → quyết định tạo Maven Wrapper (`backend/mvnw`, `backend/mvnw.cmd`, Maven `3.9.9`).
- **Flutter / Dart:** Flutter `3.50.2` (stable) / Dart `3.14.2`.
- **MySQL:** Dịch vụ Windows `MySQL80` đang `Running` trên `localhost:3306` (`root` / `123456`).
- **Docker:** CLI có sẵn nhưng Docker Desktop daemon đang tắt → vẫn xây dựng đầy đủ file Docker/Compose/Nginx/Certbot/CI-CD, đồng thời hỗ trợ `STORAGE_MODE=local` cho dev không Docker và test tích hợp trực tiếp trên `MySQL80`.
- **Graphify MCP:** Repo `HigaWateru/review-knowlegde-for-student-app` ở trạng thái `ready`.

### Các file khởi tạo ban đầu
- `.gitignore`: Chặn secrets (`.env`, `.env.prod`, keystore, key), `local-storage/`, `backups/`, `backend/target/`, `frontend/build/`, `.dart_tool/`, v.v.
- `.env.example`: Mẫu biến môi trường cho MySQL 8, JWT, CORS, `STORAGE_MODE` (`s3`/`local`), `MINIO_INTERNAL_ENDPOINT`/`MINIO_PUBLIC_ENDPOINT`, Gemini API, VPS SSL/GHCR.
- `docs/AI_DRIVEN_WORKFLOW.md`: Tài liệu quy trình AI-Driven & Ma trận truy vết `FR-*` ↔ Backend ↔ Frontend ↔ Test.
- `docs/DEV_LOG.md`: File nhật ký này.

---

## [2026-12-21 03:52:00 +07:00] — Hoàn thành Phase 0 (Hạ tầng Docker, Nginx, VPS Scripts, CI/CD)

### Ngữ cảnh
- Thiết lập toàn bộ hạ tầng dev/prod theo `docs/SPEC.md §7.4` & `§8` và `docs/PLAN.md` (Phase 0).

### Files đã tạo
- `infra/docker-compose.yml`: Stack dev gồm MySQL 8.0 (`utf8mb4_unicode_ci`), MinIO, `minio-init` tạo bucket, và `nginx-proxy` (port `8088` gộp `/api/*` + `/storage/*` cho test iPhone thật).
- `infra/docker-compose.prod.yml`: Stack production VPS Ubuntu (Nginx + Certbot Auto-Renew + Flutter Web + Spring Boot + MySQL 8 không publish `3306` + MinIO không publish `9001`), có healthcheck, giới hạn RAM JVM `-Xmx1280m` & `innodb-buffer-pool-size=1G`, xoay vòng log `max-size: 10m`.
- `infra/nginx/nginx.dev.conf`, `infra/nginx/nginx.prod.conf`: Cấu hình Reverse Proxy SSL TLSv1.2/1.3, chặn `/actuator/` public, proxy `/storage/` tắt buffering để Presigned URL mượt.
- `infra/scripts/deploy-vps.sh`: Script CD tự động backup MySQL trước khi nâng cấp, pull GHCR, lưu `PREVIOUS_TAG`, poll `/actuator/health` 90s và tự động rollback nếu lỗi.
- `infra/scripts/backup-mysql.sh`: Script cron backup MySQL `--single-transaction | gzip` với retention 14 ngày.
- `backend/Dockerfile`, `frontend/Dockerfile`: Multi-stage Dockerfiles tối ưu kích thước image, user non-root `spring`.
- `.github/workflows/ci-backend.yml`: CI Backend dùng service MySQL 8.0, `./mvnw verify`, verify Docker build.
- `.github/workflows/ci-frontend.yml`: CI Flutter Web + `flutter analyze` + `flutter test` + build & upload artifact Android APK.
- `.github/workflows/cd-vps.yml`: CD push GHCR + SSH deploy qua `deploy-vps.sh`.
- `.github/workflows/release-ios.yml`: Workflow thủ công / release tag tách riêng tiết kiệm quota macOS runner.

### Quyết định kỹ thuật
- Trong `infra/docker-compose.prod.yml`, cổng `8080` của `backend` chỉ bind `127.0.0.1:8080:8080` để script deploy probe `/actuator/health` cục bộ trên VPS mà không mở cổng ra internet.

