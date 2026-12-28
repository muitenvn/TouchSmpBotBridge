# TouchSmpBedrockUI v1.0.2

Plugin phụ trợ thiết kế **menu ngang / lưới / xen kẽ đa cột** cho **Minecraft Bedrock/MCPE** bằng YAML thuần + tự xuất Resource Pack `.mcpack` chuẩn **`format_version: 2`** (**không dùng NegiLib**).

## Tương thích môi trường
- **Paper 1.21.4 (Java 21)** *(bytecode Java 17 — build nhẹ trên Termux `proot-distro` Ubuntu)*
- **Geyser-Spigot 2.13.0-SNAPSHOT** + **Floodgate 2.2.5-SNAPSHOT**
- **Minecraft Bedrock 1.21.x – 1.26.x**
- Hoạt động song song không xung đột với **zMenu**, **BedrockMenus**, **PacketEvents**, **TouchSmpBotBridge**

## Điểm sửa lỗi trong `v1.0.2` (Pack `v1.0.3`)
- **Khắc phục lỗi 9 ô nút trống chữ & icon trên Bedrock 1.26.71:**
  1. Đổi `content` bên trong `default`/`hover`/`pressed` từ `stack_panel` + `"fill"` + `"100% - Xpx"` sang **`type: "panel"` phẳng với kích thước & `offset` pixel số nguyên tuyệt đối** (`fill: 1` < `border: 2` < `content: 6` < `icon`/`label: 10`), loại bỏ lỗi sụp kích thước `fill`.
  2. Thêm chế độ **`pack.bind-mode: "static"` (mặc định, tự áp dụng ngay cả khi giữ nguyên `config.yml` cũ):** ghi thẳng chữ tiếng Việt (đã chuyển `&` → `§`) và đường dẫn texture gốc Bedrock (đã bỏ đuôi `.png`) vào `ui/server_form.json` để đảm bảo hiển thị ngay từ frame 0 mà không phụ thuộc collection binding ngoài `factory`. Vẫn giữ `collection_index` + `collection_details` (`form_buttons`) trên `button` để bấm gửi đúng vị trí nút cho Floodgate/Geyser.
  3. Chế độ tùy chọn `pack.bind-mode: "dynamic"` bổ sung `#form_button_contents` → `#collection_length` trên `rows_content` và tách gọn binding icon (bỏ `#visible` `view` trộn lẫn).
  4. Tự động bump **`manifest.json` lên `v1.0.3`** (giữ nguyên UUID cố định) để MCPE tự thay cache cũ.
  5. Client không tải được `.mcpack` vẫn nhận `SimpleForm` chuẩn có đủ chữ & icon dự phòng.

> **Lưu ý khi dùng chế độ `static`:** sau khi sửa `label`, `subtext` hoặc `icon` trong `menus/*.yml`, chạy `/tsui pack` để cập nhật chữ/icon mới vào `.mcpack` (và `/geyser reload` hoặc restart để đẩy pack mới).

## Cài đặt nhanh
1. Chép **`TouchSmpBedrockUI-1.0.2.jar`** vào `plugins/` (xóa bản `1.0.0`/`1.0.1` cũ).
2. Chép **`TouchSmpBedrockUI.mcpack`** (`v1.0.3`) vào `plugins/Geyser-Spigot/packs/` *(plugin cũng tự xuất & tự chép nếu thấy thư mục này)*.
3. Restart server (hoặc chạy `/geyser reload`). Người chơi Bedrock **thoát hẳn MCPE vào lại** để nhận pack `v1.0.3`.

## Lệnh quản trị nóng
- `/tsui reload` — tải lại `config.yml`, `lang/`, và toàn bộ `menus/*.yml` không cần restart.
- `/tsui pack` — tự build/xuất lại `.mcpack` (tự tăng patch version `[1, 0, N]` để PE làm mới cache) và tự chép vào `plugins/Geyser-Spigot/packs/`.
- `/tsui open <menu> [player]` — mở menu chỉ định (dễ gắn ngược từ `zMenu` hoặc `TouchSmpBotBridge`).
- `/tsui list` — xem danh sách menu đã nạp.

> **Lưu ý xung đột lệnh `/menu` với `zMenu`:** nếu `zMenu` đã đăng ký `/menu`, plugin sẽ cảnh báo nhẹ và không ghi đè; người chơi vẫn mở được bằng `/lenh`, `/menunhanh`, `/tsui open menu_nhanh` hoặc đổi `command:` trong `menus/menu_nhanh.yml`.
