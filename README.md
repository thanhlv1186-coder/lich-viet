# Lịch Việt – Đồng hồ & Lịch Âm Dương (Android)

App Android native (Kotlin, không dùng thư viện ngoài), giao diện tối.

**Màn hình chính**
- Đồng hồ lớn có giây, ngày dương, ngày âm, can chi ngày/tháng, tiết khí
- Thời tiết hiện tại + dự báo 7 ngày (Open-Meteo, miễn phí, không cần key) – tự lấy vị trí hoặc tìm tỉnh/thành
- Lịch tháng: ngày âm nằm dưới ngày dương, mùng 1 & rằm tô vàng, Chủ nhật và ngày lễ tô đỏ; vuốt trái/phải hoặc bấm ‹ › để đổi tháng, bấm tiêu đề để về hôm nay
- Bấm 1 ngày để xem: can chi, tiết khí, giờ hoàng đạo, ngày lễ, còn bao nhiêu ngày

**3 widget** (đặt cạnh nhau: đồng hồ + thời tiết bên trái, lịch tháng bên phải)
| Widget | Cỡ | Nội dung |
|---|---|---|
| Đồng hồ Âm Dương | 2×1 | Giờ:phút, ngày dương, ngày âm + năm can chi |
| Thời tiết & Châm ngôn | 2×1 | Icon 3D, nhiệt độ, cao/thấp, vị trí + 1 câu tục ngữ mỗi ngày |
| Lịch tháng Âm Dương | 2×2 | Cả tháng, ngày âm dưới ngày dương, "Tháng X âm lịch · Can chi", nút ‹ › |

Âm lịch tính theo thuật toán thiên văn của Hồ Ngọc Đức, múi giờ UTC+7 (đã đối chiếu Tết 2023–2027).

## Cách build APK

### Cách 1 – Android Studio (trên máy)
1. Cài Android Studio (bản mới bất kỳ).
2. File → Open → chọn thư mục `LichAmDuong`. Chờ Gradle sync (lần đầu tải SDK ~ vài phút).
3. Build → Build App Bundle(s) / APK(s) → **Build APK(s)**.
4. APK ở `app/build/outputs/apk/debug/app-debug.apk` → chép sang điện thoại, cài (cho phép "Cài ứng dụng không rõ nguồn gốc").
   Hoặc cắm điện thoại (bật USB debugging) và bấm ▶ Run.

### Cách 2 – GitHub tự build (không cần cài gì)
1. Tạo repo mới trên GitHub, upload toàn bộ thư mục này.
2. Vào tab **Actions** → workflow "Build APK" tự chạy (~3–5 phút).
3. Mở lần chạy → mục **Artifacts** → tải `LichViet-apk` (file zip chứa APK).

## Thêm widget
Giữ ngón tay trên màn hình chính → Tiện ích (Widgets) → **Lịch Việt** → kéo widget ra.
Mở app 1 lần và cho phép vị trí để widget có thời tiết.

## Cấu trúc
```
app/src/main/java/com/thanhle/lichamduong/
  Lunar.kt          – âm lịch, can chi, tiết khí, giờ hoàng đạo, ngày lễ
  Weather.kt        – thời tiết Open-Meteo, vị trí, tìm thành phố
  MainActivity.kt   – màn hình chính
  widget/           – 3 widget + cập nhật nửa đêm
```
Vị trí mặc định khi chưa cấp quyền: Lai Châu (sửa `WeatherRepo.DEFAULT`).
