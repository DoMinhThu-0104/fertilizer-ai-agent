# App di động

Có hai cách, đều dùng chính giao diện web trong `frontend/`.

## Cách 1: PWA (không cần cài thêm gì)
1. Chạy web trên HTTPS (Vercel, hoặc máy chủ riêng).
2. Mở bằng Chrome trên Android hoặc Safari trên iPhone, chọn "Thêm vào màn hình chính".
   Ứng dụng mở toàn màn hình, có biểu tượng riêng (xem `frontend/public/manifest.webmanifest`).

## Cách 2: gói APK bằng Capacitor (cần Android Studio)
1. Triển khai web trước, rồi điền địa chỉ vào `server.url` trong `capacitor.config.json`.
2. Trong thư mục `mobile/`:
   ```
   npm init -y
   npm i @capacitor/core @capacitor/cli @capacitor/android
   npx cap add android
   npx cap sync
   npx cap open android   # build APK trong Android Studio
   ```
Ứng dụng chỉ là vỏ mở trang web đã triển khai; đăng nhập backend vẫn do proxy phía máy chủ xử lý.
Chưa build thử APK trong môi trường này (không có Android SDK).
