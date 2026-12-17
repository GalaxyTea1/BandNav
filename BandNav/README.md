# BandNav: chỉ đường Google Maps lên Honor Band 9 (bản thử nghiệm)

App đọc thông báo dẫn đường của Google Maps, rút gọn thành một dòng như `↱ 200 m · Trần Duy Hưng`,
rồi đăng lại thành thông báo để Honor Health chuyển sang band.

## Build
1. Mở thư mục `BandNav` bằng Android Studio (bản Ladybug trở lên), chờ Gradle sync xong.
2. Cắm điện thoại (đã bật USB debugging) và bấm Run.

Project không dùng thư viện ngoài, chỉ có Android SDK (minSdk 26 / Android 8).

## Cài đặt trên điện thoại
1. Mở BandNav, bấm **1. Cấp quyền đọc thông báo** rồi bật BandNav.
2. Bấm **2. Cho phép app đăng thông báo** (chỉ cần trên Android 13 trở lên).
3. Mở **Honor Health → Thiết bị → Honor Band 9 → Thông báo**: bật cho **BandNav**, và nên tắt Google Maps để không bị trùng.
4. Tắt tối ưu pin (chọn "Không hạn chế") cho **BandNav** và **Honor Health**.
5. Bấm **3. Gửi thử**: band phải rung và hiện `↱ 200 m · Trần Duy Hưng`.
6. Bấm **4. Giả lập**: chạy một chuyến đi giả để xem cách lọc theo mốc 1000/500/200/50 m.
7. Đi thật: mở Google Maps, bắt đầu dẫn đường. Log trong app sẽ hiện thông báo gốc và những gì đã gửi.

## Cấu trúc
| File | Vai trò |
|---|---|
| `NavListenerService.kt` | Nghe thông báo của Google Maps |
| `NavParser.kt` | Đoán hướng rẽ theo từ khóa (có bỏ dấu), đọc khoảng cách và tên đường |
| `BandNotifier.kt` | Chống spam (chỉ gửi khi đổi hướng hoặc qua mốc mới) và đăng thông báo |
| `MainActivity.kt` | Màn hình cấp quyền, test, giả lập, xem log |

## Khi có gì không khớp
- **Band không hiện ký tự mũi tên** (hiện ô vuông): đổi `arrow` trong enum `Turn` sang chữ, ví dụ `"PHẢI"`, `"TRÁI"`, `"THẲNG"`.
- **Hướng rẽ ra `•` (UNKNOWN)**: xem mục "Thông báo gốc" trong app, rồi thêm từ khóa vào `rules` trong `NavParser` (viết không dấu, chữ thường).
- **Band rung quá nhiều hoặc quá ít**: chỉnh `BUCKETS` và `MIN_INTERVAL_MS` trong `BandNotifier`.
- **Không thấy thông báo gốc nào**: Google Maps phải đang dẫn đường (không phải chỉ xem tuyến), và quyền đọc thông báo phải đang ✅.
