# TouchSmpBotBridge v4.1.0

Plugin điều khiển & tự động hóa Bot Minecraft Crossplay (**Paper/Spigot 1.21.4 + GeyserMC + Floodgate**), đồng bộ với Backend Bot (`b-tver.onrender.com`).

## Những cải tiến chính trong `v4.1.0`
- **Tách riêng `data.yml` khỏi `config.yml`:** Mọi thay đổi trong game (UUID đã khóa, allow/block, đổi Bot, toggle cấu hình) đều ghi vào `data.yml` → **không bao giờ làm mất comment hướng dẫn trong `config.yml`**.
- **Chuẩn `mineflayer` cho Backend Bot:** `sender` và `playerName` luôn bỏ dấu `.` ở đầu và khớp chặt regex `^[A-Za-z0-9_]{3,16}$`. Metadata mở rộng (`sender_raw`, `is_bedrock`) tắt mặc định (`api.send-extended-metadata: false`) để tránh lỗi schema chặt. `session.command-owners` mặc định `"Muitenvn,Ngocmuiten"`.
- **100% lệnh ra ngoài `config.yml`:** Bổ sung `commands-map.tpa`, `tpaccept`, `spawn` và hỗ trợ placeholder `{cmd.<key>}` trong `quick-farms` và `presets` (không hardcode, không còn trùng lặp giữa 2 menu).
- **Giao diện gọn hơn cho cả Bedrock & Java:**
  - Bedrock (MCPE): Floodgate Cumulus Forms icon gốc bên trái, gọn chuẩn Minecraft.
  - Java: Đủ menu 54 ô phân trang ngang Bedrock; tinh gọn phần sửa 7 trường `session.*` qua chat thành thẻ thông tin `config.yml` + chỉnh nhanh Random/Tên Bot.
  - HUD BossBar/ActionBar: mặc định tắt, poll `20s`, tự dừng poll lặp khi Bot đã `stopped` để tiết kiệm Render Free.
- **Build sạch 0 warning** trên JDK 17 (`--release 17`) + Gradle 8.11.1 (Termux `proot-distro` Ubuntu & GitHub Actions).

## Hướng dẫn Build trên Android (Termux + `proot-distro` Ubuntu)
```bash
proot-distro login ubuntu
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge clean build
```
JAR xuất ra tại: `build/libs/TouchSmpBotBridge-4.1.0.jar`

## Nâng cấp nhanh
1. Thay JAR cũ bằng `TouchSmpBotBridge-4.1.0.jar` trong `plugins/`.
2. Đặt `MOD_API_KEY` trong `plugins/TouchSmpBotBridge/secrets.yml` (hoặc biến môi trường `TSMP_MOD_API_KEY`).
3. Kiểm tra `config.yml` (đặc biệt `commands-map`, `session.command-owners`, `security.allowed-players`) rồi gõ `/bot reload`.
4. Cấp lại Remote mới bằng `/bot item`.

Xem chi tiết hợp đồng API tại [`BACKEND_CONTRACT.md`](BACKEND_CONTRACT.md).
