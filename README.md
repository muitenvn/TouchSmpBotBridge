# TouchSmpBotBridge — Hệ Sinh Thái 5 Sản Phẩm Độc Lập Trong 1 Repo

Repo tổng hợp **5 sản phẩm tách biệt hoàn toàn** về thư mục, tag Release, tên file JAR và workflow CI để **`TouchSmpAutoUpdater`** cập nhật chính xác 100% (bao gồm cả tự cập nhật chính nó an toàn qua `plugins/update/`).

| # | Sản phẩm | Thư mục | Chạy ở đâu | Tag Release | File bàn giao | Workflow CI |
|---|---|---|---|---|---|---|
| **1** | **Bot Controller (Server Plugin)** | `./` (gốc repo) | Paper/Spigot 1.21.4 (Bedrock Forms + Java Chest GUI) | `server-v*` *(hiện tại: `server-v4.9.2`)* | `TouchSmpBotBridge-Server-<ver>.jar` | [build-server.yml](.github/workflows/build-server.yml) |
| **2** | **Bedrock UI Builder (Server Plugin)** | [bedrock-ui/](bedrock-ui/) | Paper 1.21.4 + Geyser 2.13.0 + Floodgate 2.2.5 | `ui-v*` *(hiện tại: `ui-v1.0.6`)* | `TouchSmpBedrockUI-<ver>.jar` + `TouchSmpBedrockUI.mcpack` | [build-ui.yml](.github/workflows/build-ui.yml) |
| **3** | **Standalone Auto-Updater (Server Plugin)** | [updater/](updater/) | Paper 1.21.4 *(self-update an toàn qua `plugins/update/`)* | `updater-v*` *(hiện tại: `updater-v1.1.0`)* | `TouchSmpAutoUpdater-<ver>.jar` | [build-updater.yml](.github/workflows/build-updater.yml) |
| **4** | **Java Client Mod (Fabric)** | [client-fabric/](client-fabric/) | Minecraft Java `1.20.4` + `1.21.4` (PC / PojavLauncher) | `client-v*` *(hiện tại: `client-v1.0.11`)* | `TouchSmpBotBridge-Client-Fabric-{1.20.4,1.21.4}-<ver>.jar` | [build-client.yml](.github/workflows/build-client.yml) |
| **5** | **Performance Optimizer (Server Plugin)** | [optimizer/](optimizer/) | Paper 1.21.4 (Java 21) + Floodgate | `opt-v*` *(hiện tại: `opt-v1.1.0`)* | `TouchSmpOptimizer-<ver>.jar` | [build-optimizer.yml](.github/workflows/build-optimizer.yml) |

---

## 1. Bot Controller Server Plugin (`server-v4.9.2`)
- **Sửa cache `random_username: true` (`v4.9.2`):** trong `BotApiService.parseBody`, tự alias thêm khóa `fallbackBotName` khi backend trả về tên ngẫu nhiên khác tên cấu hình (tránh hiện `unknown` ở `/bot status` & HUD).
- **Sửa `/bot switch <nodeId>` (`v4.9.1`):** tự resolve ID node (`host-2` → `MinhKhoiVN`, `render-1` → `HuyHoangVN`) thay vì lưu chuỗi ID thô vào `Active=`; bổ sung `quick-wind64` vào `kits.yml` (tổng 12 Kit).
- **Đồng bộ 100% Kit & Form Bedrock (`v4.9.0`):** `kits.yml` (`config-version: 3`) đủ toàn bộ món (`crossbow`, `trident`, `shears`, `powder_snow_bucket`, `oak_log`, `torch`, `netherite_shovel`, `obsidian:64`, `respawn_anchor:64`, `glowstone:64`), hỗ trợ cấp thẳng (`direct`) / thả đồ (`drop`) + `!macdo`, toàn bộ Kit hiện trên Form 1 chạm kèm icon gốc Bedrock + Custom Give.
- **Đồng bộ lệnh động & song song `botName`/`bot_name` (`v4.9.0`):** thêm `/bot synccmds` gọi bất đồng bộ `GET /api/mod/commands` (fallback êm về `config.yml` khi 404/offline), gửi đồng thời `botName` + `bot_name` + `?bot=`.
- **Chỉ định đích `--bot <tên>` nghiêm ngặt (`v4.8.1`):** hỗ trợ `--bot <tên>`, `bot=<tên>` hoặc tên bot ở cuối cho `kit`, `give`, `tp`, `here`, `inv`, `cmd` (và `chat`). Không fallback âm thầm sang `HuyHoangVN` khi bot đích offline hoặc không khớp node; tự gửi `!macdo` tới đúng node của bot nhận Kit.
- **Tách luồng 2 backend chỉ với 1 `MOD_API_KEY`:** `nodes.<id>.instance` (`render` / `aistudio`), tự gắn header `X-Bot-Instance: <instance>` trên mọi request HTTP và tự nối hậu tố `@<instance>` vào key dùng chung khi `node-keys.<node>` để trống.
- **Giữ `random-username: true` không trùng tên:** hỗ trợ `random-username` & `custom-username` riêng từng node (`render-1: HuyHoangVN`, `host-2: MinhKhoiVN`), gửi kèm `exclude_usernames` (người chơi & bot online trên Paper).
- **Xử lý HTTP 409 rõ ràng:** dừng retry ngay, đánh dấu `INSTANCE_MISMATCH` và log tên node + `instance` + lý do backend.
- **Multi-Backend `nodes:`**, **90 lệnh `b-tver` & 18 endpoint `/api/mod/*`**, **12 Kit** (`kits.yml`), **Whitelist tuyệt đối** (chặn cả OP), **Zero-Loss Migration** (`backups/`).

## 2. Bedrock UI Builder (`ui-v1.0.6` / pack `v1.0.7`)
- Chi tiết: [bedrock-ui/README.md](bedrock-ui/README.md).
- **Mới (`v1.0.6` / pack `v1.0.7`):** thêm **`defaults.theme:`** (`obsidian` | `cyber` | `stone` | `oak`) đồng bộ màu với Java Client cho **cả menu lưới lẫn form động** (`/bot`, `/homes`, `/tpa`, `SimpleTP`, `BedrockMenus`); nút footer **`Đổi kiểu UI`** đọc `lang/` + **`defaults.mode-footer-scale: 0.78`** (hết kẹt `0.68`).
- Reskin toàn bộ SimpleForm sang **nền tối + lưới 2 cột cuộn dọc**, CustomForm khung tối an toàn.
- **Chế độ giao diện cá nhân (`/tsui mode [grid|chest|classic]`):** lưu theo UUID vào `data.yml`, mở Form 3 nút chọn trên Bedrock, có nút chuyển nhanh ở góc dưới menu.

## 3. Standalone Auto-Updater (`updater-v1.1.0`)
- Chi tiết: [updater/README.md](updater/README.md).
- Quản lý `TouchSmpBotBridge`, `TouchSmpBedrockUI` + `.mcpack`, **`TouchSmpOptimizer`** (`opt-v*`, hỗ trợ **cài mới lần đầu** qua `auto-install-missing: true`) và **tự cập nhật chính nó an toàn (`self-update: true`)** qua **`plugins/update/<tên-file-đang-chạy>`** *(đọc phiên bản từ `plugin.yml` / `getPluginMeta().getVersion()`, không bao giờ tự xóa JAR trong `onDisable()`)*.
- Tự merge không phá hủy `config.yml` khi có khóa hoặc target mặc định mới (`per_page=100` để không sót tag).
- Lệnh: `/tsupdate [check|download|status|apply|reload]`.

## 4. Java Client Mod (`client-v1.0.11` — Fabric `1.20.4` + `1.21.4`)
- Chi tiết: [client-fabric/README.md](client-fabric/README.md).
- Dual-target: `TouchSmpBotBridge-Client-Fabric-1.20.4-1.0.11.jar` (Java 17) & `TouchSmpBotBridge-Client-Fabric-1.21.4-1.0.11.jar` (Java 21).
- **Vá tụt FPS (60 → 10) trên điện thoại/PojavLauncher & sửa lỗi API Tạo Kèo (`v1.0.11`):** cache toàn diện **`PlayerMiniHudRenderer`** (1 vòng quét túi mỗi `500ms` thay vì 5 vòng/frame!), **`BotHudRenderer`** (`300ms` + bỏ quét `getPlayers()` mỗi frame), **`ModernButton`** (cache chữ + bỏ `fillGradient` còn 3 fill phẳng), **`ScreenButtonInjector`** (cache bố cục + bỏ `drawItem` 3D trong Inventory/Pause), **`InputWell`** (8 → 2 fill), **`DuelCameraController`** (quét crystal mỗi 4 tick); **sửa `BotApiClient.sendBatch()` gửi mảng chuỗi thuần** khớp `sanitizeCommandInput` của `b-tver/server.ts` (vá gốc **`Tạo Kèo` / `Dừng Kèo` / `Đa Bot`** bị lỗi `"Lệnh rỗng."`), bật `notify=true` & báo lỗi khi `ok: false`, bỏ gán giả `pvpMode=true`.
- **Đa Bot 1 chạm & Sửa Kèo PvP (`v1.0.10`):** bật **`Đa Bot: ON`** (nút 1 chạm trong tab `Nhanh`, `Kit`, `Chọn Bot`) tự áp dụng cho **tất cả Bot đã cấu hình** nếu chưa tích `+Đ` (cấp Kit cả 3 chế độ, `⚡ Kéo Bot (SV)`, lệnh bot, `Mới 16` Action, Quick Chat, `↻ Restart Bot`, Dừng Kèo); sửa **`Tạo Kèo`** gửi **`!tiep` + `!pvp <đối thủ>`** trực tiếp cho cả B1 & B2 (thay `!pvp on` + `!danh <đối thủ>`).
- **Nâng cấp UI PC & PojavLauncher + Tính năng ngoài Bot (`v1.0.9`):** gọn **4 tab chính** (`Bot` · `Server` · `TP & Mốc` · `Cài đặt`) có **icon `ItemStack`**, **tooltip rê chuột**, **nhấn lún `+1px`**, chế độ **`Gọn PC` / `Chạm lớn (PE)`**, **đồng bộ 5 theme** + độ mờ nền sang cả Bot HUD & **`PlayerMiniHudRenderer`** (`XYZ + Hướng`, `FPS/Ping`, `Totem/Gapple/Pearl/Firework`, cảnh báo độ bền `≤22%`); **Tab `Server`** (Custom Shortcuts + Macro `;` + Mẫu thêm + Lệnh gần đây); **Tab `TP & Mốc`** (Ghim bạn bè, `/msg`, Waypoints + **Tự lưu điểm chết** kèm `/back`, `<N>m` + hướng la bàn, `!goto`, chia sẻ chat); vá hết tràn `sw=320` (Footer, `TouchKeyboardScreen`, `Online`, `TP`, xếp dọc 2 thẻ HUD); vá SSE disconnect state, `POLL_LOCKS`, `fetchBotsList`, rename sync `botSquad`/`secondaryBot`, reset TPA disconnect, `KIT_MODE_BRIDGE` progress.
- **Vá 11 lỗi thực tế (`v1.0.8`):** giữ nguyên chữ nhập từ `TouchKeyboardScreen` trên cả 8 ô Editor/Cài đặt qua hệ thống draft; bỏ `!macdo` gửi trùng ở chế độ Kit Bridge & chặn `quick-wind64` khi tắt `1.21+`; sửa tràn ngang hàng Tạo/Dừng Kèo ở màn hình hẹp (`sw=320`); nối thật `serverPluginIntegration` cho nút `SV` & Kit Bridge; tách `connectionState` riêng từng bot; khóa polling chống chồng request khi Render ngủ (`POLL_LOCKS`); `sendRestart` chỉ gọi `start` sau khi `stop` thành công; cảnh báo khi Tạo Kèo ở kênh Chat & tách bucket `sendBatch` theo từng bot; sửa `BotRadialScreen` (`mouseReleased` + bỏ highlight khi trỏ nút tiện ích), lọc `IGNORED_CHAT_SENDERS` trong `autoDetectBot`, xoá `secondaryBot` khi xoá bot, đồng bộ `activeBotId` khi chọn `B1`, chống chồng nút trên `CreativeInventoryScreen`.
- **Hoàn thiện Kèo PvP, 1.21+ `/give`, trải nghiệm cảm ứng & khôi phục tính năng `2.7.3` (`v1.0.7`):** gán nhanh `B1`/`B2` (tab `Chọn Bot` & `Online`), nút `⚔ Tạo Kèo: B1 vs B2` (`startBotDuel`) & sửa `■ DỪNG KÈO` (`stopBotDuel`) luôn dừng cả 2 bot; sửa cú pháp component 1.21+ (`[minecraft:enchantments={levels:...}]`, `firework_rocket[minecraft:fireworks={flight_duration:1}]`) + thêm `quick-wind64` (12 Kit); nối sống `compactBotReplies` & `autoDetectBot` (`ALLOW_GAME`), trang Cài đặt 2/2 (`showSecondaryHud`, `autoAuthOnJoin`, `autoDetectBot`, `compactBotReplies`, `serverPluginIntegration`, `authModName`), `/api/mod/bot/restart` + nút `↻ Restart Bot`; nút `⌨` cảm ứng trên MỌI ô nhập text; `holdMode` cho `BotRadialScreen`; nút nhanh `★ Chỉ số`, `Tắt Cam`, `✔ Nhận TPA`; HUD hiện khoảng cách mét (`<N>m`); `DuelCameraController` đếm combo, bắt nổ Crystal (`NỔ / CRYSTAL`), hiện `Ưu thế: <tên>` và tự thu khung khi 2 bot xa (`farApartSinceMs`).
- **Đồng bộ Kit 100% + an toàn Mixin/PojavLauncher (`v1.0.6`):** `KitCatalog` khớp hoàn toàn với `kits.yml`, nút mở nhanh 4 hướng không đè ô đồ/công thức trên màn hình điện thoại (`ScreenButtonInjector`), `CameraMixin` & `touchsmpbridge.mixins.json` dùng `defaultRequire: 0` + kiểm tra null an toàn, `/botui synccmds` gọi `GET /api/mod/commands` (fallback êm), gửi song song `botName` + `bot_name`.
- **Chọn Bot đích không giới hạn** (`Bot → Chọn Bot`, footer `⇄ <Bot> @instance`, `/botui bot <tên>`, `/botui next`, `/botui bots`, nút `⇄ Đổi Bot` trên Vòng tròn), **luôn truyền `--bot <activeBot>`** khi gọi `/bot kit|here|tp|inv` sang Server Plugin, **tách luồng 1 `MOD_API_KEY`** (`@render` / `@aistudio` + `X-Bot-Instance` + `botName`/`bot_name`/`botId`), **phân nhóm batch theo backend**, `exclude_usernames`, chặn retry HTTP `409`.

## 5. Performance Optimizer (`opt-v1.1.0` — Paper 1.21.4 / Java 21)
- Chi tiết: [optimizer/README.md](optimizer/README.md).
- File bàn giao: `TouchSmpOptimizer-1.1.0.jar` (`config-version: 2`, tự backup & migrate từ `v1.0.0`, API chính thống Paper 1.21.4 — không ép save region, không chunk-preloading, không đụng Starlight).
- Chống lag toàn diện: giới hạn mob/item theo chunk (`auto-merge` trước, trim rác cũ sau), **Auto-Emergency Watchdog**, **Redstone Anti-Clock & Hopper Monitor** (chỉ can thiệp khi MSPT cao/Emergency), **Smart Chunk Unload**, Dynamic View/Sim/Send-View Distance + kẹp Bedrock, Elytra throttle, Distant Mob AI throttle.
- Chỉnh nóng mọi thông số qua Console: `/tsopt report|spikes|ping|topchunks|topentities|clean|emergency|preset|set|config|world|player|status|reload`.

## Build trên Termux + `proot-distro` Ubuntu

```bash
proot-distro login ubuntu
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/bedrock-ui clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/updater clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/optimizer clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/client-fabric -PmcVersion=1.20.4 clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/client-fabric -PmcVersion=1.21.4 clean build
```
