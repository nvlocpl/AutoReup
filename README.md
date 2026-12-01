# AutoReup 95% — Android Studio / APK

Ứng dụng Android (Kotlin + Jetpack Compose + Media3 Transformer) thiết kế theo phong cách **Neo-Brutalism** giúp tự động hóa ~95% quy trình re-up video ngắn lên **TikTok** và **YouTube Shorts** (kèm chế độ **Chỉ tải sạch**).

## Luồng hoạt động

1. **Tải sạch (`TikTokDownloader`):**
   - Hỗ trợ **Chỉ tải sạch** (lưu thẳng vào `Movies/AutoReup` để dùng/edit ngoài) hoặc **Chạy 4 bước** khép kín.
   - Dán link hoặc **Share trực tiếp từ app TikTok sang AutoReup**.
   - Tự mở rộng link rút gọn (`vt.tiktok.com` / `vm.tiktok.com`) và gọi API miễn phí (`TikWM` dự phòng `TiklyDown`) tải MP4 gốc không dính logo/ID.
2. **Lách thuật toán (`VideoProcessor` với Media3 Transformer):**
   - Tăng nhẹ tốc độ đồng bộ cả hình lẫn tiếng (mặc định `1.03x`).
   - Zoom cắt viền trung tâm (mặc định `102%`) + tự giữ kích thước chẵn chuẩn H.264.
   - Chỉnh nhẹ ánh sáng, tương phản, bão hòa và xuất file mới không còn metadata cũ.
3. **Đóng nhãn thương hiệu (`WatermarkBitmapFactory`):**
   - Hỗ trợ chèn **Tên kênh**, **Logo PNG** chọn từ máy, hoặc **Logo + Tên**.
   - Chọn vị trí có mô phỏng **Safe Zone TikTok/Shorts**, chỉnh độ mờ (`Opacity`) và kích thước (`Scale`).
4. **Sẵn sàng xuất bản (`CaptionProcessor` & `SharePublisher`):**
   - Tự động lấy tiêu đề gốc, lọc bỏ `#hashtag` cũ (tùy chọn lọc `@mention`), gắn bộ hashtag mặc định của Lộc vào **Clipboard**.
   - Mở thẳng màn hình đăng **TikTok** hoặc **YouTube Shorts** (hoặc menu Share hệ thống) kèm file video đã lưu trong `Movies/AutoReup`.
5. **Tự kiểm tra & cập nhật trong app (`AppUpdater` + GitHub Releases):**
   - App tự kiểm tra bản mới tại `https://api.github.com/repos/<owner>/<repo>/releases/latest` (tự nhận repo khi build qua GitHub Actions, hoặc chỉnh trong chip phiên bản `v1.x.x` góc trên).
   - Bấm **"Tải & Cài đặt ngay"** để tải `.apk` và cài đè trực tiếp trong app.

---

## Cách build & bật Tự động cập nhật trên GitHub

### Bước 1: Đẩy code lên GitHub
Tạo 1 repo trên GitHub (có thể để **Public** hoặc **Private**; nếu để Public thì tính năng Check Update trong app không cần token), đẩy code lên nhánh `main`:
- Workflow [build-apk.yml](.github/workflows/build-apk.yml) sẽ tự động:
  1. Chạy unit test (`gradle testDebugUnitTest`)
  2. Tăng version tự động `v1.0.<run_number>`
  3. Build file `.apk` và đăng lên **GitHub Releases** kèm tên repo gắn sẵn vào app!

### Bước 2 (Rất quan trọng để "Cài đè" không bị lỗi xung đột chữ ký):
Nếu không có chữ ký cố định, mỗi lần chạy GitHub Actions sẽ tạo 1 `debug.keystore` ngẫu nhiên mới → Android sẽ báo xung đột chữ ký nếu cài đè bản mới lên bản cũ.

Để **cài đè trực tiếp mượt mà 100%** (không cần cài Java trên Windows):
1. Trên GitHub → tab **Actions** → chọn workflow **Generate Permanent Signing Keystore (Run Once)** → bấm **Run workflow**.
2. Tải artifact `keystore-setup-files` về máy, mở file `SIGNING_KEYSTORE_BASE64.txt` copy toàn bộ chuỗi bên trong, rồi **xóa artifact đó trên GitHub**.
3. Vào **Settings → Secrets and variables → Actions → New repository secret**, thêm 4 Secrets:
   - `SIGNING_KEYSTORE_BASE64`: chuỗi vừa copy
   - `SIGNING_STORE_PASSWORD`: `AutoReup123` (hoặc mật khẩu anh đã nhập)
   - `SIGNING_KEY_ALIAS`: `autoreup`
   - `SIGNING_KEY_PASSWORD`: `AutoReup123`
4. Từ đó về sau, mỗi lần push code lên `main`, GitHub Actions tự ký bản Release bằng cùng 1 chữ ký → trên điện thoại chỉ cần mở app bấm **Cập nhật** là cài đè thẳng!

---

## Xem trước giao diện trên máy tính (Web Preview)
Chạy:
```bash
node preview/server.mjs
```
Sau đó mở `http://localhost:4173` (hoặc mở trực tiếp file `preview/index.html`).
