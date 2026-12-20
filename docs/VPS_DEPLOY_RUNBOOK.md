# Cẩm nang Triển khai VPS Production (Ubuntu + Docker Compose + Nginx + Certbot)

Tài liệu hướng dẫn từng bước đưa **Hệ thống Ôn tập Kiến thức & Luyện thi Học kỳ** lên **VPS Ubuntu 22.04/24.04 LTS** với **GitHub Actions + GHCR + Auto-Rollback**.

> Yêu cầu tối thiểu khuyến nghị cho MVP: **2 vCPU / 4 GB RAM / 40 GB SSD**, 1 tên miền (ví dụ `edu.example.com`) đã trỏ bản ghi `A` về IP công khai của VPS.

---

## Bước 1 — Hardening VPS & Cài đặt Docker

```bash
# Cập nhật hệ thống & cài đặt công cụ cần thiết
sudo apt update && sudo apt upgrade -y
sudo apt install -y ca-certificates curl git ufw fail2ban

# Tạo Swap 2 GB dự phòng chống OOM khi build/migrate
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

# Cấu hình tường lửa UFW (KHÔNG mở port 3306, 8080, 9000, 9001)
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow 22/tcp
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable

# Cài đặt Docker Engine & Docker Compose plugin
curl -fsSL https://get.docker.com | sh

# Tạo user deploy chuyên biệt (không dùng root cho CD)
sudo adduser --disabled-password --gecos "" deploy
sudo usermod -aG docker deploy
sudo mkdir -p /opt/edu-app/backups /home/deploy/.ssh
sudo chown -R deploy:deploy /opt/edu-app /home/deploy/.ssh
```

---

## Bước 2 — Clone Repo & Tạo `.env.prod`

```bash
sudo -u deploy git clone https://github.com/HigaWateru/review-knowlegde-for-student-app.git /opt/edu-app
cd /opt/edu-app
cp .env.example .env.prod
chmod 600 .env.prod
nano .env.prod
```

Các biến **bắt buộc** sửa trong `.env.prod`:
- `DB_PASSWORD` và `MYSQL_ROOT_PASSWORD` (mạnh, ngẫu nhiên).
- `JWT_SECRET` (tối thiểu 32 ký tự ngẫu nhiên, ví dụ `openssl rand -base64 48`).
- `CORS_ALLOWED_ORIGINS=https://edu.example.com`.
- `STORAGE_MODE=s3`, `MINIO_INTERNAL_ENDPOINT=http://minio:9000`, `MINIO_PUBLIC_ENDPOINT=https://edu.example.com/storage`.
- `GEMINI_API_KEY=<key-thật-của-bạn>`.
- `GHCR_OWNER=higawateru`, `GHCR_REPO=review-knowlegde-for-student-app`.

Đồng thời thay `edu.example.com` trong `infra/nginx/nginx.prod.conf` bằng domain thật của bạn.

---

## Bước 3 — Cấp Chứng chỉ SSL Let's Encrypt lần đầu

```bash
cd /opt/edu-app
# Chạy certbot standalone lần đầu để lấy chứng chỉ
docker run --rm -p 80:80 \
  -v edu-app_certbot_conf:/etc/letsencrypt \
  -v edu-app_certbot_www:/var/www/certbot \
  certbot/certbot certonly --standalone \
  -d edu.example.com --email admin@example.com --agree-tos --no-eff-email

# Khởi động toàn bộ stack production
docker compose --env-file .env.prod -f infra/docker-compose.prod.yml up -d
```

Sau khi khởi động:
- Container `edu-certbot` tự động chạy `certbot renew` mỗi 12 giờ.
- Thêm cron reload Nginx mỗi ngày để nhận chứng chỉ mới:
  ```cron
  0 4 * * * docker exec edu-nginx-prod nginx -s reload >/dev/null 2>&1
  ```

---

## Bước 4 — Cron Backup MySQL hàng ngày & Diễn tập Restore

Thêm dòng sau vào `crontab -e` của user `deploy`:
```cron
# Chạy lúc 02:00 sáng UTC+7 (19:00 UTC)
0 19 * * * /opt/edu-app/infra/scripts/backup-mysql.sh daily >> /opt/edu-app/backups/backup.log 2>&1
```

Diễn tập khôi phục (Restore):
```bash
gunzip -c /opt/edu-app/backups/edu_review_daily_YYYYMMDD_HHMMSS.sql.gz \
  | docker exec -i edu-mysql-prod sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" edu_review'
```

---

## Bước 5 — Cấu hình GitHub Secrets cho CD (`.github/workflows/cd-vps.yml`)

Vào **GitHub Repo → Settings → Secrets and variables → Actions**:
- `VPS_HOST`: IP công khai của VPS
- `VPS_PORT`: `22`
- `VPS_USER`: `deploy`
- `VPS_SSH_KEY`: Private SSH key khớp với `/home/deploy/.ssh/authorized_keys`
- `GHCR_READ_TOKEN`: GitHub Personal Access Token (classic) có quyền `read:packages`
- (Variables) `API_BASE_URL`: `https://edu.example.com/api/v1`

Mỗi khi push lên `main`, CD tự động: Build & push Docker images → SSH vào VPS → backup MySQL → cập nhật container & chạy Flyway *Expand & Contract* → poll `/actuator/health` 90s → **tự rollback về `PREVIOUS_TAG` nếu healthcheck fail**.

---

## Bước 6 — Xử lý Sự cố Thường gặp

| Triệu chứng | Nguyên nhân & Cách khắc phục |
|---|---|
| Upload ảnh từ Web/Mobile báo lỗi SSL / `localhost` | Kiểm tra `MINIO_PUBLIC_ENDPOINT` trong `.env.prod` phải là `https://<domain>/storage` (không phải `localhost:9000` hay `minio:9000`). |
| Deploy bị rollback về bản cũ | Chạy `docker logs --tail 100 edu-backend-prod` để xem lỗi khởi động hoặc Flyway validation. |
| VPS báo hết dung lượng ổ đĩa | Chạy `docker image prune -a -f` và kiểm tra dung lượng `/opt/edu-app/backups` (cron mặc định tự xóa bản > 14 ngày). |
| AI chấm bài fallback sang `PENDING_MANUAL_REVIEW` | Kiểm tra `GEMINI_API_KEY`, bảng `ai_quota_configs` hoặc màn hình **Admin → AI Quota & Jobs**. |
