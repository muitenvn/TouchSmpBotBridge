# TouchSmpBotBridge — Java Client Mod (Fabric `1.20.4` + `1.21.4`)

Bản **thứ 4** trong hệ sinh thái `TouchSmpBotBridge` (nâng cấp toàn diện từ `touch-smp-helper-1.20.4-2.7.3`):
- **Tag Release:** `client-v*` *(hiện tại: `client-v1.0.11`)*
- **Workflow CI:** [build-client.yml](../.github/workflows/build-client.yml) — tự build song song cả **2 phiên bản**:
  - `TouchSmpBotBridge-Client-Fabric-1.20.4-1.0.11.jar` *(Java 17 — tương thích PojavLauncher / TouchController)*
  - `TouchSmpBotBridge-Client-Fabric-1.21.4-1.0.11.jar` *(Java 21 — khớp server Paper 1.21.4)*

## Tính năng mới & nâng cấp
- **Vá tụt FPS (60 → 10) trên điện thoại/PojavLauncher & sửa lỗi API Tạo Kèo (`v1.0.11`):**
  - **Tối ưu mạnh FPS trên thiết bị yếu:** **`PlayerMiniHudRenderer`** chuyển từ quét túi đồ 5 vòng/frame (`205` stack × 60 FPS) sang **1 vòng duy nhất cached mỗi `500ms`** + giảm `ctx.fill` còn 3 lệnh vẽ; **`BotHudRenderer`** cache toàn bộ chuỗi/khoảng cách/độ rộng chữ mỗi `300ms` (không lặp `getPlayers()` mỗi frame) + 3 lệnh vẽ/card; **`ModernButton`** cache `getWidth`/`trimToWidth` + thay `fillGradient` & 10 fill bằng **3 fill phẳng sắc nét**; **`ScreenButtonInjector`** cache bố cục tránh tính lại mỗi frame & bỏ `drawItem` 3D trong Inventory/Pause; **`TouchSmpScreen`** giảm `InputWell` từ 8 → 2 fill; **`DuelCameraController`** quét EndCrystal mỗi 4 tick thay vì mỗi tick.
  - **Sửa lỗi gốc `Tạo Kèo` / `Dừng Kèo` / `Đa Bot` qua API (`b-tver`):** sửa **`BotApiClient.sendBatch()`** gửi mảng **chuỗi lệnh thuần** (`["!tiep", "!pvp <đối thủ>"]`) khớp chính xác `sanitizeCommandInput` của `b-tver/server.ts` (trước đây gửi JSON object nên bị trả `"Lệnh rỗng."`!), bật `notify=true`, hiện lỗi thật khi `ok: false`, và bỏ gán giả `pvpMode=true` trước khi backend xác nhận.
- **Đa Bot 1 chạm & Sửa Kèo PvP (`v1.0.10`):**
  - **Chế độ `Đa Bot` áp dụng 2 / TẤT CẢ Bot cùng lúc:** bật `Đa Bot: ON` mà chưa tích `+Đ` riêng sẽ **tự áp dụng cho toàn bộ Bot đã cấu hình** (cấp Kit đủ 3 chế độ Bridge/OP/Drop, `⚡ Kéo Bot (SV)`, lệnh bot, `Mới 16` Action, Quick Chat, `↻ Restart Bot`, `■ DỪNG KÈO`). Thêm nút bật/tắt 1 chạm ngay trong tab **Nhanh** và tab **Kit**, hiển thị số lượng bot đang áp dụng ở Header, Footer, Vòng tròn Bot và tab `Chọn Bot`.
  - **Sửa lệnh `Tạo Kèo` (`startBotDuel`):** thay `!pvp on` + `!danh <đối thủ>` bằng **`!tiep` + `!pvp <đối thủ>`** trực tiếp cho cả B1 và B2 (đúng chuẩn `b-tver`).
- **Nâng cấp UI PC & PojavLauncher + Tính năng ngoài Bot (`v1.0.9`):**
  - **Giao diện 4 tab gọn:** `Bot` · `Server` · `TP & Mốc` · `Cài đặt` có **icon vật phẩm thật (`ItemStack`)**, **tooltip rê chuột**, **nhấn lún `+1px`**, công tắc **`Gọn PC` / `Chạm lớn (PE)`** (Cài đặt → Trang 3), và **đồng bộ 5 theme** + chỉnh độ mờ nền (`60/80/95%`) xuống cả Bot HUD lẫn Mini-HUD.
  - **Mini-HUD người chơi (`PlayerMiniHudRenderer`):** hiển thị gọn `XYZ + Hướng`, `FPS | Ping`, `Totem/Gapple/Pearl/Firework` trên người mình, và cảnh báo đỏ độ bền giáp/tay chính `≤22%`.
  - **Tab `Server` (không còn lệnh đoán mò):** `Custom Shortcuts` + **Macro `;`** (chạy liên tiếp nhiều lệnh, vd `feed; heal`), mục **`+ Mẫu thêm`** để ghim lệnh tùy chọn, và dải **Lệnh gần đây**.
  - **Tab `TP & Mốc`:** ghim bạn bè (`★`) lên đầu, thêm nút **`/msg`** mở bàn phím cảm ứng; **Waypoints cá nhân + Tự lưu điểm chết** (`<N>m` + hướng la bàn, `/back`, `Bot !goto`, chia sẻ ra chat, copy tọa độ).
  - **Tối ưu điện thoại `sw=320` & vá lỗi nhỏ:** sửa sạch tràn ngang Footer, `TouchKeyboardScreen`, `Online`, `TP`, **xếp dọc 2 thẻ HUD**; thêm nút **`/menu`** & **`↺ /back`** trong Túi đồ/Pause; sửa badge Bot 2, SSE disconnect state, `POLL_LOCKS`, `fetchBotsList`, rename sync `botSquad`/`secondaryBot`, reset TPA disconnect, `KIT_MODE_BRIDGE` progress.
0. **Sửa lỗi tổng thể (`v1.0.8`):**
   - **Draft `TouchKeyboardScreen` cho 8 ô nhập:** lưu tạm dữ liệu nhập ở Bot Editor (`Tên`, `Instance`, `Version`, `URL riêng`, `Key riêng`) và Cài đặt (`API URL`, `MOD_API_KEY`, `Auth Mod Name`) để không bao giờ mất chữ khi đóng bàn phím ảo hoặc đổi công tắc.
   - **Kit Bridge & màn hình hẹp:** bỏ gửi trùng `!macdo` trong `KIT_MODE_BRIDGE`, chặn `quick-wind64` khi `!kitUse121Syntax`, sửa tràn ngang hàng nút Tạo/Dừng Kèo ở `sw=320`, và tôn trọng `serverPluginIntegration` trên cả Kit Bridge lẫn nút `SV`.
   - **Đa-bot ổn định hơn:** tách `connectionState` riêng từng bot trong `BotSnapshot` (lỗi 1 bot không đổi màu chấm/HUD bot khác), khóa polling `POLL_LOCKS` chống dồn request khi Render ngủ, `sendRestart` chờ `stop` thành công rồi mới gọi `start`, tách bucket `sendBatch` theo `botName`, cảnh báo khi Tạo Kèo ở kênh Chat chung.
   - **Sửa lỗi phụ:** `BotRadialScreen` hỗ trợ `mouseReleased` + bỏ highlight khi trỏ nút tiện ích; lọc `IGNORED_CHAT_SENDERS` trong `autoDetectBot`; xoá `secondaryBot` khi xoá bot; đồng bộ `activeBotId` khi chọn `B1`; chống chồng nút trên `CreativeInventoryScreen`.
1. **Hoàn thiện Kèo PvP, cú pháp 1.21+, nối cấu hình & trải nghiệm cảm ứng (`v1.0.7`):**
   - **Kèo PvP B1 vs B2:** thêm nút chọn nhanh **`B1`** / **`B2`** trên từng dòng ở tab `Chọn Bot` và view `Online`; thêm nút **`⚔ Tạo Kèo: B1 vs B2`** (`startBotDuel`) trong tab `Chiến` (gửi `!tiep`, `!pvp on`, `!danh <đối thủ>` cho từng bot đúng backend); sửa **`■ DỪNG KÈO`** (`stopBotDuel`) luôn gửi `!pvp off` + `!dung` cho **cả 2 bot** (không phụ thuộc `broadcastToSquad`).
   - **Cú pháp OP `/give` 1.21+ & Kit thứ 12:** `KitItem.giveSuffix(true)` sinh chuẩn `[minecraft:enchantments={levels:{"minecraft:...":N}}]` và `firework_rocket[minecraft:fireworks={flight_duration:1}]`; bổ sung `quick-wind64` (`+64 Wind (1.21+)`) đủ **12 Kit** khớp `kits.yml`.
   - **Nối sống các biến cấu hình & `/api/mod/bot/restart`:** chuyển sự kiện chat sang `ALLOW_GAME` để thực thi thật **`compactBotReplies`** và **`autoDetectBot`**; tách tab `Cài đặt` thành **2 trang** đủ nút bật/tắt `showSecondaryHud`, `autoAuthOnJoin`, `autoDetectBot`, `compactBotReplies`, `serverPluginIntegration`, `showQuickOpenButtons` và ô chỉnh `authModName`; thêm `BotApiClient.sendRestart` (fallback `stop → start` nếu 404) + nút **`↻ Restart Bot`**.
   - **Cảm ứng & HUD chuẩn `2.7.3`:** gắn nút bàn phím **`⌨`** (`TouchKeyboardScreen`) cho **tất cả ô nhập text**; khôi phục **`holdMode`** cho `BotRadialScreen` (giữ phím `G`, rê hướng chọn ô, thả tay chạy ngay); bổ sung nút nhanh **`★ Chỉ số`**, **`Tắt Cam`** (khi bật cam), **`✔ Nhận TPA`** (khi có TPA chờ) trong `ScreenButtonInjector`; `BotHudRenderer` hiển thị khoảng cách mét **`<N>m`** cùng chiều không gian; `DuelCameraController` khôi phục đếm combo (`comboCountBy1/2`), bắt nổ Crystal (**`NỔ / CRYSTAL`**), hiển thị **`Ưu thế: <tên>`** và tự thu khung khi 2 bot đứng xa (`farApartSinceMs`).
2. **Đồng bộ Kit 100% + tối ưu PojavLauncher & an toàn Mixin (`v1.0.6`):**
   - `KitCatalog` khớp hoàn toàn với `kits.yml` (`pvp-full`, `mining`, `armor`, `weapons`, `combat`, `mlg`: đủ `crossbow`, `trident`, `netherite_pickaxe`, `netherite_shovel`, `shears`, `powder_snow_bucket`, `oak_log:64`, `torch:64`, `obsidian:64`, `respawn_anchor:64`, `glowstone:64`).
   - `ScreenButtonInjector` dùng thuật toán căn **4 hướng thông minh** (trên khung → bên phải → góc trên trái → góc màn hình) để không đè ô đồ hay sách công thức trên màn hình điện thoại (PojavLauncher), hỗ trợ tự căn lại khi đổi kích thước trên `GameMenuScreen`.
   - `CameraMixin` (`require = 0` + kiểm tra null) và `touchsmpbridge.mixins.json` (`defaultRequire: 0`) an toàn tuyệt đối khi xung đột mod giao diện khác trên cả `1.20.4` và `1.21.4`.
   - Thêm `/botui synccmds` đồng bộ danh sách lệnh động từ `GET /api/mod/commands` (fallback êm về `ClientConfig.commandsMap` khi 404/offline), và gửi song song `botName` + `bot_name`.
3. **Chọn Bot đích không giới hạn & tách luồng 2 backend chỉ với 1 `MOD_API_KEY` (`v1.0.4`–`v1.0.5`):**
   - Tab **`Bot → Chọn Bot`** (mở nhanh 1 chạm từ nút **`⇄ <Bot> @instance`** ở thanh dưới cùng hoặc nút **`⇄ Đổi Bot`** trong Vòng tròn): hỗ trợ **thêm/sửa/xoá không giới hạn Bot** (`BotProfile`), phân trang mượt, tự đồng bộ từ `GET /api/mod/bots` (`↻ Sync`), và chuyển thẳng qua danh sách **Online**.
   - **Định danh rõ Bot & luồng trên MỌI request HTTP:** gắn `botName`, `bot_name`, `botId`, query `?bot=<tên>`, header **`X-Bot-Instance: <instance>`**, và tự nối hậu tố **`@render` / `@aistudio`** vào `MOD_API_KEY` chung nếu `botKeys.<id>` để trống (không trùng nếu đã có `@`).
   - Hỗ trợ **URL / Key / `type` (`render` / `standard`) / `version` / `randomUsername` riêng từng Bot** ngay trong nút **`⚙`**, tự gửi `exclude_usernames` khi `/bot/start`, phân nhóm `batch` theo backend, và chặn retry/SSE spam khi gặp **HTTP `409`**.
   - Lệnh client-side **`/botui`**: `bot <tên>`, `next`, `bots`, `synccmds`, `radial`, `cam`, `buttons`.
4. **Giao diện `Obsidian Glass` nâng cấp (5 theme đổi nhanh):** nút bo góc chuyển sắc có chiều sâu (specular highlight + keycap lip + drop shadow), ô nhập liệu dark-slate liền mạch, không cắt chữ `◎ Vòng tròn`, kèm chỉ số trang `1/2`, tự co giãn chiều cao hàng trên màn hình PojavLauncher.
5. **Nút mở nhanh trong Túi đồ & Tạm dừng:**
   - Tự thêm nút `Bot` + `◎` + `★ Chỉ số` (+ `Tắt Cam`, `✔ Nhận TPA` theo ngữ cảnh) gọn gàng ở **`InventoryScreen`**, **`CreativeInventoryScreen`** và **`GameMenuScreen`**. Bật/tắt trong `Bot → Cài đặt` hoặc `config/touchsmp-bridge.json` (`showQuickOpenButtons`, mặc định `true`).
6. **Đồng bộ API v2 + 6 endpoint mới (18 endpoint `/api/mod/*` + Live SSE) ([BACKEND_CONTRACT.md](../BACKEND_CONTRACT.md)):**
   - Đủ 18 endpoint (`/ping`, `/handshake`, `/bots`, `/logs`, `/commands`, `/state`, `/command`, `/batch`, `/events`, `/bot/start`, `/bot/stop`, `/bot/restart`, **`/inventory`**, **`/players`**, **`/pos`**, **`/health`**, **`/chat`**, **`/action`**).
   - Tự tách file khóa bí mật `config/touchsmp-secrets.json` (`apiKey` + `botKeys`) khỏi cấu hình chia sẻ `config/touchsmp-bridge.json`.
   - Hỗ trợ **90 lệnh `b-tver`** tùy biến trong `commandsMap` (kèm tab **`Mới 16`** với 16 lệnh mới + 4 nút API trực tiếp + 2 nút `/api/mod/action`) và tự ánh xạ `cung ↔ bow`.
7. **12 Kit chuẩn đồng bộ `kits.yml`:** 3 chế độ cấp — **Server Bridge (`/bot kit <id> --bot <activeBot>`, không cần OP)**, **OP (`/give`)**, và **Survival Drop** (có nút lọc đồ `1.21+` cho Mace/Wind Charge).
8. **Liên kết Server Plugin:** nút 1 chạm `/bot here --bot ...`, `/bot tp --bot ...`, `/bot inv --bot ...`, `/menu`, `/tsui mode grid|chest|classic`.
9. **Giữ & nâng cấp toàn bộ tinh hoa bản cũ:**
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
