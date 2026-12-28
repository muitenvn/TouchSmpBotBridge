# TouchSmpBedrockUI v1.0.1

Plugin phụ trợ thiết kế **menu ngang / lưới / xen kẽ đa cột** cho **Minecraft Bedrock/MCPE** bằng YAML thuần + tự xuất Resource Pack `.mcpack` chuẩn **`format_version: 2`** (**không dùng NegiLib**).

## Tương thích môi trường
- **Paper 1.21.4 (Java 21)** *(bytecode Java 17 — build nhẹ trên Termux `proot-distro` Ubuntu)*
- **Geyser-Spigot 2.13.0-SNAPSHOT** + **Floodgate 2.2.5-SNAPSHOT**
- **Minecraft Bedrock 1.21.x – 1.26.x**
- Hoạt động song song không xung đột với **zMenu**, **BedrockMenus**, **PacketEvents**, **TouchSmpBotBridge**

## Điểm sửa lỗi trong `v1.0.1` (Pack `v1.0.2`)
- **Sửa lỗi 9 ô nút trống (mất chữ & icon trên Bedrock 1.26.71):** đưa toàn bộ `content` (icon + label) vào bên trong cả 3 trạng thái `default` / `hover` / `pressed` của `button` với thứ tự `layer` rõ ràng (`fill: 1`, `border: 2`, `content: 6`, `wrap: 7`, `icon/label: 8`), bổ sung `collection_index` trực tiếp trên `holder`, `btn`, `icon`, `label`, và đặt `color: [1, 1, 1]` rõ ràng.
- **Xóa khai báo trùng permission `touchsmp.bot`** trong `plugin.yml` (dùng chung permission của `TouchSmpBotBridge`).
- **Tự động tăng version trong `manifest.json` (`v1.0.2`+)** mỗi khi nâng cấp `.jar` plugin để MCPE tự tải bản pack mới thay vì cache cũ.

## Cài đặt nhanh
1. Chép **`TouchSmpBedrockUI-1.0.1.jar`** vào `plugins/` (xóa bản `1.0.0` cũ).
2. Chép **`TouchSmpBedrockUI.mcpack`** (`v1.0.2`) vào `plugins/Geyser-Spigot/packs/` *(plugin cũng tự xuất & tự chép nếu thấy thư mục này)*.
3. Restart server (hoặc chạy `/geyser reload`). Người chơi Bedrock **thoát vào lại** để nhận pack `v1.0.2`.

## Lệnh quản trị nóng
- `/tsui reload` — tải lại `config.yml`, `lang/`, và toàn bộ `menus/*.yml` không cần restart.
- `/tsui pack` — tự build/xuất lại `.mcpack` (tự tăng patch version `[1, 0, N]` để PE làm mới cache) và tự chép vào `plugins/Geyser-Spigot/packs/`.
- `/tsui open <menu> [player]` — mở menu chỉ định (dễ gắn ngược từ `zMenu` hoặc `TouchSmpBotBridge`).
- `/tsui list` — xem danh sách menu đã nạp.

> **Lưu ý xung đột lệnh `/menu` với `zMenu`:** nếu `zMenu` đã đăng ký `/menu`, plugin sẽ cảnh báo nhẹ và không ghi đè; người chơi vẫn mở được bằng `/lenh`, `/menunhanh`, `/tsui open menu_nhanh` hoặc đổi `command:` trong `menus/menu_nhanh.yml`.
