# TouchSmpBedrockUI v1.0.6

Plugin phụ trợ thiết kế **menu ngang / lưới / xen kẽ đa cột** cho **Minecraft Bedrock/MCPE** bằng YAML thuần + tự xuất Resource Pack `.mcpack` chuẩn **`format_version: 2`** (**không dùng NegiLib**).

## Điểm mới trong `v1.0.6` (Pack `v1.0.7`)
- **Đồng bộ `defaults.theme:` với Java Client:** hỗ trợ 4 preset màu **`obsidian` | `cyber` | `stone` | `oak`** (hoặc `custom` dùng mã hex riêng) — đổi 1 dòng là đổi màu **cả menu lưới lẫn toàn bộ form động** (`/bot`, `/homes`, `/tpa`, `SimpleTP`, `BedrockMenus`).
- **Hết hardcoded màu & chữ ở form reskin:** `buildDarkDialogFrame`, `tsui_vanilla_long_form`, nút lưới động và hộp phụ đề đều đọc trực tiếp từ `config.yml`.
- **Nút footer `Đổi kiểu UI` đẹp & đúng ngôn ngữ:** đọc nhãn từ `lang/` (`pack.mode-footer-label`) và chỉnh cỡ chữ bằng **`defaults.mode-footer-scale`** (mặc định **`0.78`**, hết kẹt `0.68`).
- **An toàn tuyệt đối cho Bedrock `1.26.71`:** giữ nguyên cấu trúc binding/factory đang chạy ổn định, không ghi đè `menus/menu_nhanh.yml` trên server, tự nâng `manifest.json` tối thiểu lên **`v1.0.7`** để máy MCPE tải bản mới.

## Điểm nổi bật từ `v1.0.5`
- **Chữ to & cân đối hơn trên điện thoại:** `defaults.font-scale-label: 0.94`, `defaults.font-scale-subtext: 0.80`, `defaults.vanilla-font-scale: 0.90`.
- **Mỗi người chơi tự chọn kiểu giao diện (`/tsui mode [grid|chest|classic]`):** lưu theo UUID vào `data.yml`, mở Form 3 nút chọn có icon gốc Bedrock.

## Cài đặt nhanh
1. Chép **`TouchSmpBedrockUI-1.0.6.jar`** vào `plugins/` (hoặc để **`TouchSmpAutoUpdater`** tự cập nhật!).
2. Chép **`TouchSmpBedrockUI.mcpack`** (`v1.0.7`) vào `plugins/Geyser-Spigot/packs/`.
3. Restart server (hoặc `/geyser reload`). Người chơi Bedrock **thoát hẳn MCPE vào lại** để nhận pack `v1.0.7`.

## Lệnh
- `/tsui mode [grid|chest|classic]` — tự chọn kiểu giao diện cá nhân (mở form chọn 3 nút trên Bedrock).
- `/tsui open <menu> [player]` — mở menu chỉ định.
- `/tsui reload` — tải lại `config.yml`, `lang/`, `data.yml`, và toàn bộ `menus/*.yml`.
- `/tsui pack` — build/xuất lại `.mcpack` và chép sang `plugins/Geyser-Spigot/packs/`.
- `/tsui list` — xem danh sách menu đã nạp.
