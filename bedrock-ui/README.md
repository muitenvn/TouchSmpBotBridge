# TouchSmpBedrockUI v1.0.4

Plugin phụ trợ thiết kế **menu ngang / lưới / xen kẽ đa cột** cho **Minecraft Bedrock/MCPE** bằng YAML thuần + tự xuất Resource Pack `.mcpack` chuẩn **`format_version: 2`** (**không dùng NegiLib**).

## Tương thích môi trường
- **Paper 1.21.4 (Java 21)** *(bytecode Java 17 — build nhẹ trên Termux `proot-distro` Ubuntu)*
- **Geyser-Spigot 2.13.0-SNAPSHOT** + **Floodgate 2.2.5-SNAPSHOT**
- **Minecraft Bedrock 1.21.x – 1.26.x**
- Hoạt động song song không xung đột với **zMenu**, **BedrockMenus**, **SimpleTP**, **PacketEvents**, **TouchSmpBotBridge**

## Điểm mới trong `v1.0.4` (Pack `v1.0.5`)
- **Đồng bộ nền tối + lưới 2 cột cuộn dọc cho TOÀN BỘ SimpleForm & CustomForm trên server:**
  - Reskin **`tsui_vanilla_long_form`** (`/bot`, `/homes`, `/tpa`, SimpleTP, BedrockMenus...) sang cùng tông **nền tối `#181C24` + viền sáng `#435375` + nút bo góc tối có hover/pressed** giống hệt `MENU NHANH`.
  - Đổi `long_form_dynamic_buttons_panel` sang **lưới 2 cột cuộn dọc** (`grid` + `grid_rescaling_type: "horizontal"` + `#form_button_length` → `#maximum_grid_items`), tự xuống hàng cho bất kỳ số lượng nút động nào, giữ nguyên icon `#form_button_texture` và chữ `#form_button_text`.
  - Reskin **`custom_form`** sang cùng khung tối + viền sáng + nút đóng `X` đỏ, **giữ nguyên toàn bộ control nhập chữ, dropdown, toggle, slider** của Mojang để không làm vỡ bất kỳ form nhập liệu nào.
  - Cấu hình mới trong `config.yml` (tự có mặc định, không cần xóa `config.yml` cũ):
    - `pack.reskin-vanilla-forms: true`
    - `pack.vanilla-grid-columns: 2` *(chỉnh được `1`, `2`, hoặc `3`)*
    - `pack.vanilla-button-height: 34`
    - `debug-clicks: false` *(đã tắt mặc định cho gọn Console)*
- **Mẫu tùy chọn `examples/bot_hub.yml`:** layout 2/4/3 cho màn điều khiển nhanh `/bothub` (liên kết thẳng `/bot`, `/bot quick`, `/bot here`, `/bot tp`, `/bot inv`, `/bot kit`, `/bot status`, `/bot ping`, `/bot hud` — không ghi đè `/bot`).
- Tự động bump **`manifest.json` lên `v1.0.5`** (giữ nguyên UUID cố định) để MCPE tự thay cache cũ.

## Cài đặt nhanh
1. Chép **`TouchSmpBedrockUI-1.0.4.jar`** vào `plugins/` (xóa bản cũ `1.0.0`–`1.0.3`).
2. Chép **`TouchSmpBedrockUI.mcpack`** (`v1.0.5`) vào `plugins/Geyser-Spigot/packs/` *(plugin cũng tự xuất & tự chép nếu thấy thư mục này)*.
3. Restart server (hoặc `/geyser reload`). Người chơi Bedrock **thoát hẳn MCPE vào lại** để nhận pack `v1.0.5`.
4. *(Tùy chọn)* Muốn dùng thêm màn `/bothub` dạng 2/4/3: chép `examples/bot_hub.yml` vào `plugins/TouchSmpBedrockUI/menus/` rồi chạy `/tsui reload && /tsui pack`.

## Lệnh quản trị nóng
- `/tsui reload` — tải lại `config.yml`, `lang/`, và toàn bộ `menus/*.yml` không cần restart.
- `/tsui pack` — tự build/xuất lại `.mcpack` (tự tăng patch version `[1, 0, N]` để PE làm mới cache) và tự chép vào `plugins/Geyser-Spigot/packs/`.
- `/tsui open <menu> [player]` — mở menu chỉ định (dễ gắn ngược từ `zMenu` hoặc `TouchSmpBotBridge`).
- `/tsui list` — xem danh sách menu đã nạp.
