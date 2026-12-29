# TouchSmpBedrockUI v1.0.3

Plugin phụ trợ thiết kế **menu ngang / lưới / xen kẽ đa cột** cho **Minecraft Bedrock/MCPE** bằng YAML thuần + tự xuất Resource Pack `.mcpack` chuẩn **`format_version: 2`** (**không dùng NegiLib**).

## Tương thích môi trường
- **Paper 1.21.4 (Java 21)** *(bytecode Java 17 — build nhẹ trên Termux `proot-distro` Ubuntu)*
- **Geyser-Spigot 2.13.0-SNAPSHOT** + **Floodgate 2.2.5-SNAPSHOT**
- **Minecraft Bedrock 1.21.x – 1.26.x**
- Hoạt động song song không xung đột với **zMenu**, **BedrockMenus**, **PacketEvents**, **TouchSmpBotBridge**

## Điểm sửa lỗi trong `v1.0.3` (Pack `v1.0.4`)
- **Sửa lỗi bấm nút đóng form nhưng không chạy lệnh:**
  1. Đưa `collection_name: "form_buttons"` kèm `bindings: [{ "binding_name": "#form_button_contents", "binding_name_override": "#collection_length" }]` xuống thẳng **`row_stack`** (cha trực tiếp của `cell_r_c` có `collection_index: N`), bỏ `collection_name` lồng nhau ở `rows_content`.
  2. Chuyển nút bấm từ raw `type: "button"` sang kế thừa **`btn@common.button`** (giống nút gốc Mojang `server_form.json` & nút đóng `X`) với `$pressed_button_name: "button.form_button_click"`, `sound_name: "random.click"`, `button_mappings` (`pressed` + `focused`), và `collection_details` (`form_buttons`).
  3. **Thêm độ trễ `action-delay-ticks: 2` (`runTaskLater`)** trong `ActionExecutor` khi chạy lệnh từ Bedrock `SimpleForm` (tránh Bedrock đang đóng form cũ nuốt mất form mới như `/bot`, `/homes`), bỏ `player.closeInventory()` thừa cho Bedrock, tự cắt dấu `/` đầu lệnh nếu YAML viết `/rtp`.
  4. **Thêm `debug-clicks: true`** (có thể tắt về `false` sau khi xác nhận chạy ổn): in rõ `Sending SimpleForm`, `SimpleForm VALID (clickedButtonId, btn, text)`, `SimpleForm CLOSED/INVALID (componentIndex, error)`, và `PLAYER_COMMAND ... ok=true/false`.
  5. Tự động bump **`manifest.json` lên `v1.0.4`** (giữ nguyên UUID cố định) để MCPE tự thay cache cũ.

## Cài đặt nhanh
1. Chép **`TouchSmpBedrockUI-1.0.3.jar`** vào `plugins/` (xóa bản cũ `1.0.0`–`1.0.2`).
2. Chép **`TouchSmpBedrockUI.mcpack`** (`v1.0.4`) vào `plugins/Geyser-Spigot/packs/` *(plugin cũng tự xuất & tự chép nếu thấy thư mục này)*.
3. Restart server (hoặc `/geyser reload`). Người chơi Bedrock **thoát hẳn MCPE vào lại** để nhận pack `v1.0.4`.
4. Chạy `/tsui open menu_nhanh`, bấm thử `RTP` và `Điều Khiển Bot`, xem Console `[DEBUG]`.

## Lệnh quản trị nóng
- `/tsui reload` — tải lại `config.yml`, `lang/`, và toàn bộ `menus/*.yml` không cần restart.
- `/tsui pack` — tự build/xuất lại `.mcpack` (tự tăng patch version `[1, 0, N]` để PE làm mới cache) và tự chép vào `plugins/Geyser-Spigot/packs/`.
- `/tsui open <menu> [player]` — mở menu chỉ định (dễ gắn ngược từ `zMenu` hoặc `TouchSmpBotBridge`).
- `/tsui list` — xem danh sách menu đã nạp.

> **Lưu ý:** nếu muốn tắt log `[DEBUG]` sau khi test OK, thêm/đổi `debug-clicks: false` trong `plugins/TouchSmpBedrockUI/config.yml` rồi `/tsui reload`.
