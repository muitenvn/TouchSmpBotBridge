# TouchSmpBotBridge — Java Client Mod (Fabric `1.20.4` + `1.21.4`)

Bản **thứ 4** trong hệ sinh thái `TouchSmpBotBridge` (nâng cấp toàn diện từ `touch-smp-helper-1.20.4-2.7.3`):
- **Tag Release:** `client-v*` *(hiện tại: `client-v1.0.6`)*
- **Workflow CI:** [build-client.yml](../.github/workflows/build-client.yml) — tự build song song cả **2 phiên bản**:
  - `TouchSmpBotBridge-Client-Fabric-1.20.4-1.0.6.jar` *(Java 17 — tương thích PojavLauncher / TouchController)*
  - `TouchSmpBotBridge-Client-Fabric-1.21.4-1.0.6.jar` *(Java 21 — khớp server Paper 1.21.4)*

## Tính năng mới & nâng cấp
1. **Đồng bộ Kit 100% + tối ưu PojavLauncher & an toàn Mixin (`v1.0.6`):**
   - `KitCatalog` khớp hoàn toàn với `kits.yml` (`pvp-full`, `mining`, `armor`, `weapons`, `combat`, `mlg`: đủ `crossbow`, `trident`, `netherite_pickaxe`, `netherite_shovel`, `shears`, `powder_snow_bucket`, `oak_log:64`, `torch:64`, `obsidian:64`, `respawn_anchor:64`, `glowstone:64`).
   - `ScreenButtonInjector` dùng thuật toán căn **4 hướng thông minh** (trên khung → bên phải → góc trên trái → góc màn hình) để không đè ô đồ hay sách công thức trên màn hình điện thoại (PojavLauncher), hỗ trợ tự căn lại khi đổi kích thước trên `GameMenuScreen`.
   - `CameraMixin` (`require = 0` + kiểm tra null) và `touchsmpbridge.mixins.json` (`defaultRequire: 0`) an toàn tuyệt đối khi xung đột mod giao diện khác trên cả `1.20.4` và `1.21.4`.
   - Thêm `/botui synccmds` đồng bộ danh sách lệnh động từ `GET /api/mod/commands` (fallback êm về `ClientConfig.commandsMap` khi 404/offline), và gửi song song `botName` + `bot_name`.
2. **Chọn Bot đích không giới hạn & tách luồng 2 backend chỉ với 1 `MOD_API_KEY` (`v1.0.4`–`v1.0.5`):**
   - Tab **`Bot → Chọn Bot`** (mở nhanh 1 chạm từ nút **`⇄ <Bot> @instance`** ở thanh dưới cùng hoặc nút **`⇄ Đổi Bot`** trong Vòng tròn): hỗ trợ **thêm/sửa/xoá không giới hạn Bot** (`BotProfile`), phân trang mượt, tự đồng bộ từ `GET /api/mod/bots` (`↻ Sync`), và chuyển thẳng qua danh sách **Online**.
   - **Định danh rõ Bot & luồng trên MỌI request HTTP:** gắn `botName`, `bot_name`, `botId`, query `?bot=<tên>`, header **`X-Bot-Instance: <instance>`**, và tự nối hậu tố **`@render` / `@aistudio`** vào `MOD_API_KEY` chung nếu `botKeys.<id>` để trống (không trùng nếu đã có `@`).
   - Hỗ trợ **URL / Key / `type` (`render` / `standard`) / `version` / `randomUsername` riêng từng Bot** ngay trong nút **`⚙`**, tự gửi `exclude_usernames` khi `/bot/start`, phân nhóm `batch` theo backend, và chặn retry/SSE spam khi gặp **HTTP `409`**.
   - Lệnh client-side **`/botui`**: `bot <tên>`, `next`, `bots`, `synccmds`, `radial`, `cam`, `buttons`.
3. **Giao diện `Obsidian Glass` nâng cấp (5 theme đổi nhanh):** nút bo góc chuyển sắc có chiều sâu (specular highlight + keycap lip + drop shadow), ô nhập liệu dark-slate liền mạch, không cắt chữ `◎ Vòng tròn`, kèm chỉ số trang `1/2`, tự co giãn chiều cao hàng trên màn hình PojavLauncher.
4. **Nút mở nhanh trong Túi đồ & Tạm dừng:**
   - Tự thêm nút `Bot` + `◎` gọn gàng ở **`InventoryScreen`**, **`CreativeInventoryScreen`** và **`GameMenuScreen`**. Bật/tắt trong `Bot → Cài đặt` hoặc `config/touchsmp-bridge.json` (`showQuickOpenButtons`, mặc định `true`).
5. **Đồng bộ API v2 + 6 endpoint mới (18 endpoint `/api/mod/*` + Live SSE) ([BACKEND_CONTRACT.md](../BACKEND_CONTRACT.md)):**
   - Đủ 18 endpoint (`/ping`, `/handshake`, `/bots`, `/logs`, `/commands`, `/state`, `/command`, `/batch`, `/events`, `/bot/start`, `/bot/stop`, `/bot/restart`, **`/inventory`**, **`/players`**, **`/pos`**, **`/health`**, **`/chat`**, **`/action`**).
   - Tự tách file khóa bí mật `config/touchsmp-secrets.json` (`apiKey` + `botKeys`) khỏi cấu hình chia sẻ `config/touchsmp-bridge.json`.
   - Hỗ trợ **90 lệnh `b-tver`** tùy biến trong `commandsMap` (kèm tab **`Mới 16`** với 16 lệnh mới + 4 nút API trực tiếp + 2 nút `/api/mod/action`) và tự ánh xạ `cung ↔ bow`.
6. **11 Kit chuẩn đồng bộ `kits.yml`:** 3 chế độ cấp — **Server Bridge (`/bot kit <id> --bot <activeBot>`, không cần OP)**, **OP (`/give`)**, và **Survival Drop** (có nút lọc đồ `1.21+` cho Mace/Wind Charge).
7. **Liên kết Server Plugin:** nút 1 chạm `/bot here --bot ...`, `/bot tp --bot ...`, `/bot inv --bot ...`, `/menu`, `/tsui mode grid|chest|classic`.
8. **Giữ & nâng cấp toàn bộ tinh hoa bản cũ:**
   - **Dual Bot HUD** (`Full` / `Compact` / `Hidden`, 3 góc màn hình, cảnh báo nguy hiểm & nháy trúng đòn)
   - **Vòng tròn Bot (`BotRadialScreen`)** 8 nút + hub trạng thái sống
   - **Bàn phím cảm ứng (`TouchKeyboardScreen`)** tối ưu PojavLauncher
   - **Camera Kèo điện ảnh (`DuelCameraController` + `CameraMixin`)** góc rộng 3/4 + tự đảo POV khi combo + thanh Momentum
   - **6 phím tắt:** `H` (Menu), `G` (Vòng tròn), `J` (Tâm: Đánh/Tới), `K` (Tâm: Đào khối), `V` (Cam Kèo), `X` (Dừng khẩn `!dung`)

## Build cục bộ (Termux/Ubuntu + Gradle 8.11.1)

```bash
/opt/gradle-8.11.1/bin/gradle -p client-fabric -PmcVersion=1.20.4 clean build
/opt/gradle-8.11.1/bin/gradle -p client-fabric -PmcVersion=1.21.4 clean build
```
