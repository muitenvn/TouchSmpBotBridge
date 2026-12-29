# TouchSmpBedrockUI v1.0.5

Plugin phụ trợ thiết kế **menu ngang / lưới / xen kẽ đa cột** cho **Minecraft Bedrock/MCPE** bằng YAML thuần + tự xuất Resource Pack `.mcpack` chuẩn **`format_version: 2`** (**không dùng NegiLib**).

## Điểm mới trong `v1.0.5` (Pack `v1.0.6`)
- **Chữ to & cân đối hơn trên điện thoại (chỉnh được trong `config.yml` và từng `menus/*.yml`):**
  - Tách riêng **`label`** (chữ chính, mặc định **`defaults.font-scale-label: 0.94`**) và **`subtext`** (`/lệnh`, mặc định **`defaults.font-scale-subtext: 0.80`**), tự co nhẹ khi ô nút hẹp.
  - Tăng cỡ chữ nút lưới động `/bot`, `/homes`, `/tpa` lên mặc định **`defaults.vanilla-font-scale: 0.90`**.
  - Hỗ trợ ghi đè riêng từng menu bằng `panel.font-scale-label` & `panel.font-scale-subtext` trong `menus/*.yml`.
- **Mỗi người chơi tự chọn kiểu giao diện ưa thích (lưu theo UUID vào `data.yml`):**
  - Lệnh **`/tsui mode [grid|chest|classic]`** *(ai cũng dùng được, không cần quyền admin — permission `touchsmp.ui.mode`, `default: true`)*:
    - **`grid`**: giao diện lưới ngang nền tối đẹp (mặc định cho Bedrock).
    - **`chest`**: giao diện rương kiểu Java (Chest GUI — Bedrock mở qua Geyser vẫn mượt).
    - **`classic`**: giao diện danh sách dọc 1 cột cổ điển (`SimpleForm` gắn cờ riêng `CLASSIC_FLAG`).
  - Gõ **`/tsui mode`** (không kèm tham số) trên Bedrock sẽ mở **Form 3 nút chọn trực quan** có icon Bedrock.
  - Thêm nút nhỏ **`Đổi kiểu UI`** ở góc dưới phải menu (`defaults.show-mode-button: true`).
- Tự động bump **`manifest.json` lên `v1.0.6`** (giữ nguyên UUID cố định) để MCPE tự tải bản chữ to mới.

## Cài đặt nhanh
1. Chép **`TouchSmpBedrockUI-1.0.5.jar`** vào `plugins/` (hoặc để **`TouchSmpAutoUpdater`** tự cập nhật!).
2. Chép **`TouchSmpBedrockUI.mcpack`** (`v1.0.6`) vào `plugins/Geyser-Spigot/packs/`.
3. Restart server (hoặc `/geyser reload`). Người chơi Bedrock **thoát hẳn MCPE vào lại** để nhận pack `v1.0.6`.

## Lệnh
- `/tsui mode [grid|chest|classic]` — tự chọn kiểu giao diện cá nhân (mở form chọn 3 nút trên Bedrock).
- `/tsui open <menu> [player]` — mở menu chỉ định.
- `/tsui reload` — tải lại `config.yml`, `lang/`, `data.yml`, và toàn bộ `menus/*.yml`.
- `/tsui pack` — build/xuất lại `.mcpack` và chép sang `plugins/Geyser-Spigot/packs/`.
- `/tsui list` — xem danh sách menu đã nạp.
