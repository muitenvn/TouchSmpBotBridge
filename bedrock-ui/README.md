# TouchSmpBedrockUI v1.0.0

Plugin phụ trợ thiết kế **menu ngang / lưới / xen kẽ đa cột** cho **Minecraft Bedrock/MCPE** bằng YAML thuần + tự xuất Resource Pack `.mcpack` chuẩn **`format_version: 2`** (**không dùng NegiLib**).

## Tương thích môi trường
- **Paper 1.21.4 (Java 21)** *(bytecode Java 17 — build nhẹ trên Termux `proot-distro` Ubuntu)*
- **Geyser-Spigot 2.13.0-SNAPSHOT** + **Floodgate 2.2.5-SNAPSHOT**
- Hoạt động song song không xung đột với **zMenu**, **BedrockMenus**, **PacketEvents**, **TouchSmpBotBridge**

## Điểm nổi bật
- **Java Edition:** giữ nguyên **Chest GUI** truyền thống, không ép dùng Form Bedrock.
- **Bedrock (MCPE):** tự động gắn prefix cờ ẩn `§r§t§s§u§i§<flag>§<variant>§r` vào title của `SimpleForm` để `ui/server_form.json` biến đổi thành bố cục tùy ý:
  - Từng hàng (`rows`) tùy chỉnh: `height`, `gap`, `padding`, `offset_x`, `offset_y`, `align`
  - Từng ô (`cells`) tùy chỉnh: `width` (`px`/`%`), `weight`, `height`, `offset_x`, `offset_y`, `icon-size`, `style` (`horizontal` / `vertical`), `bg-color`, `hover-color`, `pressed-color`, `border-color`, `opacity`, hoặc **`spacer`** tạo khoảng trống lệch/xen kẽ
  - **Tự động sinh biến thể theo quyền (`permission`):** ví dụ trong `menus/menu_nhanh.yml`, người thường (8 nút, không có `touchsmp.bot`) thấy **2 - 4 - 2** cân đối; người có `touchsmp.bot` (9 nút) thấy **2 - 4 - 3** cân đối — **0 ô trống** cả khi có pack lẫn fallback vanilla!
  - **Fallback an toàn:** máy khách không tải được `.mcpack` vẫn thấy `SimpleForm` mặc định bình thường, không lỗi hay văng game; các plugin khác (`TouchSmpBotBridge`, `BedrockMenus`) hoàn toàn không bị ảnh hưởng.
- **Ngôn ngữ & icon sạch:** mặc định Tiếng Việt (`lang/vi.yml`, `lang/en.yml`), chỉ dùng texture gốc Bedrock (`textures/items/...`, `textures/blocks/...`), **không dùng emoji Unicode lỗi ô vuông**.
- **Texture 9-slice siêu nhẹ tự sinh:** `tsui_fill.png`, `tsui_border.png`, `tsui_close.png`, `pack_icon.png` (~6–8 KB toàn pack).

## Cài đặt nhanh
1. Chép **`TouchSmpBedrockUI-1.0.0.jar`** vào `plugins/`.
2. Chép **`TouchSmpBedrockUI.mcpack`** vào `plugins/Geyser-Spigot/packs/` *(plugin cũng tự xuất & tự chép nếu thấy thư mục này)*.
3. Restart server (hoặc chạy `/geyser reload`). Người chơi Bedrock **thoát vào lại** sẽ nhận giao diện lưới/ngang mới.

## Lệnh quản trị nóng
- `/tsui reload` — tải lại `config.yml`, `lang/`, và toàn bộ `menus/*.yml` không cần restart.
- `/tsui pack` — tự build/xuất lại `.mcpack` (tự tăng patch version `[1, 0, N]` để PE làm mới cache) và tự chép vào `plugins/Geyser-Spigot/packs/`.
- `/tsui open <menu> [player]` — mở menu chỉ định (dễ gắn ngược từ `zMenu` hoặc `TouchSmpBotBridge`).
- `/tsui list` — xem danh sách menu đã nạp.

> **Lưu ý xung đột lệnh `/menu` với `zMenu`:** nếu `zMenu` đã đăng ký `/menu`, plugin sẽ cảnh báo nhẹ và không ghi đè; người chơi vẫn mở được bằng `/lenh`, `/menunhanh`, `/tsui open menu_nhanh` hoặc đổi `command:` trong `menus/menu_nhanh.yml`.
