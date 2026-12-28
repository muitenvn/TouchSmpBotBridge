# TouchSmpBotBridge v4.2.0

Plugin điều khiển & tự động hóa Bot Minecraft Crossplay (**Paper/Spigot 1.21.4 + GeyserMC + Floodgate**), tối ưu thao tác riêng cho **Bedrock (cảm ứng 1 chạm)** & **Java (chuột + phím)**, đồng bộ **100% với mã nguồn thật `muitenvn/b-tver`**.

## Điểm mới nổi bật trong `v4.2.0`
- **Hệ thống Trao Kit & Cấp Đồ (`kits.yml`, quyền Server):**
  - Đủ 11 Kit / gói nhanh chuẩn bản Java cũ: `pvp-full`, `supply`, `mining`, `armor`, `weapons` (có Mace 1.21+), `combat` (có Wind Charge 1.21+), `mlg`, `food`, `quick-totem` (8), `quick-firework` (64), `quick-crystal` (64).
  - Hỗ trợ 2 chế độ giao đồ: **`direct`** (cấp thẳng `bot.getInventory()`) & **`drop`** (thả đồ sinh tồn trước mặt Bot).
  - Tùy chọn tự gửi **`!macdo`** sau khi cấp Kit/Giáp.
  - **Custom Give Form (Bedrock)** gần như 0 gõ chữ (Dropdown nhóm → Vật phẩm → `1/8/16/32/64` → Phù phép / Tự mặc / Xóa đồ cũ **có xác nhận 2 bước**).
  - Lệnh nhanh cho Java/Console: `/bot kit <id> [direct|drop]`, `/bot give <item> [số] [direct|drop]`.
- **Khớp 100% `muitenvn/b-tver`:**
  - Sửa `botName` (camelCase), key kỹ năng `cung ↔ bow`, batch `10` lệnh/lần, gọi **`GET /api/mod/ping`** đánh thức Render Free trước handshake.
  - Telemetry đầy đủ trên Header Menu: `HP`, `Food`, `Armor`, `Totem`, `Gapple`, `Pearl`, `Crystal`, `Obsidian`, `Water`, `HeldItem`, `Dimension`, `Guard/Hunt Target`, `Owners[]`, `Bots[]`.
  - Bổ sung lệnh native: `!tpa` / `!tpaccept` / `!tpdeny` / `!tpcancel`, `!di` (4 hướng + slider khoảng cách trên Bedrock), đào vô hạn (`∞`), `!ve [tên]`, `!vutdo [tên]`, **9 công tắc sống (`!caidat`)** trong 1 batch, `!themchu`/`!xoachu`, `!ngoi`, `!nhay`, `!thoat`, `!hud`.
- **Vẫn giữ nền build nhẹ cho Termux + GitHub Actions:** Java 17 bytecode (`spigot-api:1.20.4`, `floodgate:api:2.2.3`), `data.yml` riêng giữ nguyên comment `config.yml`, `secrets.yml` riêng cho `MOD_API_KEY`.

```bash
proot-distro login ubuntu
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge clean build
```
JAR: `build/libs/TouchSmpBotBridge-4.2.0.jar`
