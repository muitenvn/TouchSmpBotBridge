# TouchSmpBotBridge v4.0.0

Plugin điều khiển & tự động hóa Bot Minecraft Crossplay (**Paper/Spigot 1.21.4 + GeyserMC + Floodgate**), đồng bộ với Backend Bot (`b-tver.onrender.com`).

## Điểm mới so với v3.0.1
- **Đồng bộ 100% tính năng giữa Java & Bedrock:**
  - **Bedrock / MCPE:** Floodgate Cumulus (`SimpleForm` / `CustomForm`) gọn chuẩn Minecraft, icon gốc Bedrock bên trái (đã sửa đường dẫn `textures/blocks/barrier.png`), không còn chữ/lệnh hardcode trong code.
  - **Java Edition (phía Server):** Nâng cấp từ Chest GUI 27 ô (12 nút) lên **hệ thống Chest GUI 54 ô đầy đủ 10 nhóm menu** (Điều khiển nhanh, Dịch chuyển & TPA, Chọn người chơi phân trang, PvP & 5 kiểu & 6 kỹ năng, Đào khối & Farm nhanh, Túi đồ & Trang bị, Lệnh tùy ý/Chat/Preset, Bật/Tắt/Đổi Bot/Cấu hình phiên, Bảo mật & Reload) + **Chat Prompt** thay cho form nhập liệu.
  - **HUD dùng chung (không cần cài Mod):** BossBar + ActionBar hiển thị Máu, Thức ăn, PvP, Trạng thái Render (`WAKING`, `ONLINE`, `AUTH_FAILED`...) bật/tắt bằng `/bot hud`.
- **Bảo mật tuyệt đối & chống giả mạo:**
  - Whitelist tuyệt đối (`whitelist-only: true`) chặn cả OP khác & ẩn TabComplete.
  - Tự động **khóa UUID / Floodgate UUID** lần đăng nhập đầu (`security.bind-uuid-on-first-join: true`).
  - Tách **`secrets.yml`** (hoặc biến môi trường `TSMP_MOD_API_KEY`) khỏi `config.yml` để không lộ key khi chia sẻ cấu hình.
  - Vật phẩm Remote dùng **PersistentDataContainer (PDC)** — không bị hỏng khi đổi ngôn ngữ `vi`/`en` và không thể giả mạo bằng đe (Anvil).
- **Ổn định với Render Free Cold-Start (~40s):**
  - Timeout riêng cho wake-up (`55s`), state poll (`10s`), command (`15s`), shutdown (`5s`).
  - `ApiState` rõ ràng: dừng retry ngay khi gặp `401/403` (sai key) thay vì spam Render.
  - Poll trạng thái thông minh (chỉ poll khi có người trong whitelist đang online & bật HUD).
- **An toàn Chest GUI:** Dùng `BridgeMenuHolder` (`InventoryHolder`) thay vì so khớp chuỗi tiêu đề.
- **Sẵn sàng Đa Bot & đồng bộ tên Bedrock `.`:** xem chi tiết tại [`BACKEND_CONTRACT.md`](BACKEND_CONTRACT.md).

## Hướng dẫn Build trên Android (Termux + `proot-distro` Ubuntu)
> **Lưu ý:** Không chạy Gradle trực tiếp trên Termux gốc (lỗi `UniPerf`). Hãy vào Ubuntu `proot-distro` trước.

```bash
proot-distro login ubuntu
cd /path/to/TouchSmpBotBridge
/opt/gradle-8.11.1/bin/gradle clean build
```
File JAR xuất ra tại: `build/libs/TouchSmpBotBridge-4.0.0.jar`

## Nâng cấp từ v3.0.1
1. Sao lưu thư mục `plugins/TouchSmpBotBridge/`.
2. Thay JAR cũ bằng `TouchSmpBotBridge-4.0.0.jar`.
3. Mở `plugins/TouchSmpBotBridge/secrets.yml` và dán `MOD_API_KEY` của bạn (hoặc đặt biến môi trường `TSMP_MOD_API_KEY`).
   > Khuyến nghị: nếu file zip v3.0.1 cũ đã từng chia sẻ ra ngoài, hãy đổi (rotate) `MOD_API_KEY` mới trên Render.
4. Kiểm tra lại `config.yml` (đặc biệt `session.command-owners`, `security.allowed-players`, `commands-map`).
5. Khởi động server (hoặc dùng `/bot reload`), cấp Remote mới bằng `/bot item`.

## Lệnh hỗ trợ (chỉ whitelist & Console)
- `/bot` (viết tắt: `/b`, `/tsmp`, `/botmenu`) — Mở Menu chính
- `/bot quick` — Mở nhanh Điều khiển nhanh
- `/bot item` — Nhận vật phẩm điều khiển (PDC)
- `/bot hud` — Bật / tắt BossBar & ActionBar HUD
- `/bot ping` — Đánh thức Render & đo độ trễ
- `/bot status` — Xem tóm tắt trạng thái Bot & API
- `/bot tp` / `/bot here` / `/bot inv` — Thao tác trực tiếp quyền Server
- `/bot switch <tên_bot>` — Đổi Bot mục tiêu
- `/bot cmd <lệnh>` / `/bot chat <nội_dung>` — Gửi lệnh Bot hoặc chat
- `/bot allow <tên>` / `/bot block <tên>` / `/bot unblock <tên>` / `/bot list` — Quản lý bảo mật
- `/bot reload` — Tải lại `config.yml`, `secrets.yml`, và `lang/*.yml`

## Lưu ý Java Client Mod (Fabric 1.21.4)
Giai đoạn 2 (sau khi Plugin server ổn định). Plugin đã tách sạch lớp `BotActionService` để sau này gắn thêm Plugin Messaging Channel (`touchsmp:bridge_v1`) gọn nhẹ mà không phải sửa lõi.
