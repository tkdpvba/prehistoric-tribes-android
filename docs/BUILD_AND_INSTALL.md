# Build và cài đặt

## Cách 1: để GitHub build (không cần cài gì)

1. Mở tab **Actions** của repository, chọn **Build APK**. Mỗi lần đẩy mã sẽ tự chạy; sau khi gộp vào
   nhánh chính còn có thể bấm **Run workflow**.
2. Khi chạy xong (dấu xanh), mở lần chạy đó, tải tệp **bo-lac-thoi-tien-su-debug-apk** ở mục
   *Artifacts*, giải nén được `app-debug.apk`.
3. Chép vào điện thoại, mở tệp, cho phép "cài ứng dụng không rõ nguồn gốc".

Repository riêng tư dùng phút Actions miễn phí có giới hạn của tài khoản.

## Chạy thử trên máy ảo (GitHub)

Workflow **Chạy thử trên máy ảo** cài APK vào Android 11 1920×1080, chạy `tools/emulator_smoke.py`
và in ảnh thu nhỏ vào log (dòng `B64`). Nó chạy khi chính workflow hoặc script đó thay đổi; sau khi
gộp vào nhánh chính có thể bấm **Run workflow**. Máy ảo tắt tiếng nên không kiểm được âm thanh.

## Cách 2: build trên máy

Cần JDK 17, Android SDK (platform 35) và Gradle 8.9 trở lên, hoặc mở thư mục bằng Android Studio.

```bash
python3 tools/build_game_jar.py      # sinh lại jar và tài nguyên
gradle :app:assembleDebug
# kết quả: app/build/outputs/apk/debug/app-debug.apk
```

Chưa có Gradle wrapper trong repository.

## Lưu ý

- Android 5.0 (API 21) trở lên, màn hình ngang.
- Dữ liệu lưu nằm trong bộ nhớ riêng của app; gỡ app là mất.
- APK debug được ký bằng khóa tạm của máy build. Bản build sau có thể bị từ chối cài đè
  (khác chữ ký); khi đó phải gỡ bản cũ, mất dữ liệu lưu.
- Không bật `minifyEnabled`: lớp game được gọi bằng reflection.
