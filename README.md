# TouchSmpBotBridge — Server Plugin `v4.3.0`

Plugin chạy **trên Server** (**Paper/Spigot 1.21.4 + GeyserMC + Floodgate**), cung cấp giao diện điều khiển Bot đồng bộ cho cả **Bedrock/MCPE (Cumulus Forms cảm ứng 1 chạm)** và **Java Edition (Chest GUI 54 ô trên Server)**, kết nối chuẩn **API v2** với **`muitenvn/b-tver`**.

## Phân biệt rõ 2 sản phẩm trong cùng repo (Chuẩn Auto-Updater)

| Sản phẩm | Chạy ở đâu | Tag Release | Tên file JAR | Workflow CI |
|---|---|---|---|---|
| **Server Plugin** *(bản hiện tại)* | Paper/Spigot 1.21.4 (phục vụ cả Bedrock Forms & Java Chest GUI) | `server-v*` (vd: `server-v4.3.0`) | `TouchSmpBotBridge-Server-<ver>.jar` | `.github/workflows/build-server.yml` |
| **Java Client Mod** *(dự kiến sau)* | Minecraft Java thật (Fabric 1.21.4) | `client-v*` (vd: `client-v1.0.0`) | `TouchSmpBotBridge-Client-Fabric-<ver>.jar` | Workflow riêng (tách biệt) |

> **Định hướng Auto-Updater phía Server:** Chỉ lọc Release có tag **`server-v*`** và tải asset **`TouchSmpBotBridge-Server-*.jar`** vào **`plugins/update/`**. Không ép restart server giữa chừng — lần tắt/bật tiếp theo Paper/Spigot tự nạp bản mới nhất mà hoàn toàn không ảnh hưởng bản Java Client Mod.

*(Lưu ý: repo `muitenvn/TouchSmpBotBridge` hiện ở chế độ Private; khi tích hợp Auto-Updater cần cấu hình read-only GitHub token trong `secrets.yml` hoặc chuyển repo sang Public.)*

---

## Điểm mới trong `server-v4.3.0`

### 1. Phủ kín 74 lệnh `b-tver` theo 5 nhóm (tách hoàn toàn ra `config.yml` → `commands-map`)
- **Di chuyển & Dịch chuyển (21 lệnh):** `!di`, `!goto`, `!den`, `!follow`, `!sethome`, `!home`, `!patrol`, `!unstuck`, `!tpa`, `!tpaccept`, `!tpdeny`, `!tpcancel`, `!ngoi`, `!nhay`, `!pos`, `!look`, `!circle`, `!back`, `!sprint`, `!spawn`, `!warp`
- **Thu thập, Farm & Sinh tồn (18 lệnh):** `!dao`, `!chop`, `!farm`, `!hunt`, `!fish`, `!pickup`, `!smelt`, `!craft`, `!sleep`, `!respawn`, `!afk`, `!tunnel`, `!pillar`, `!scan`, `!plant`, `!use`, `!attack_mob`, `!wander`
- **Túi đồ & Giao nhận (13 lệnh):** `!tui`, `!ve`, `!vutdo`, `!catdo`, `!an`, `!macdo`, `!totem`, `!cam`, `!hotbar`, `!give`, `!take`, `!sort`, `!swap`
- **Chiến đấu & Hỗ trợ (7 lệnh):** `!pvp`, `!danh`, `!kieupvp`, `!hove`, `!assist`, `!retreat`, `!shield`
- **Điều khiển, Giao tiếp & Hệ thống (15 lệnh):** `!dung`, `!tiep`, `!chat`, `!trangthai`, `!ping`, `!hud`, `!caidat`, `!themchu`, `!xoachu`, `!thoat`, `!auth`, `!players`, `!msg`, `!server`, `!help`

### 2. Hệ thống Trao Kit & Cấp Đồ (`kits.yml`, quyền Server)
- Đủ **11 Kit / gói nhanh**: `pvp-full`, `supply`, `mining`, `armor`, `weapons` (hỗ trợ `MACE` 1.21+), `combat` (hỗ trợ `WIND_CHARGE` 1.21+), `mlg`, `food`, `quick-totem`, `quick-firework`, `quick-crystal`.
- Hỗ trợ 2 chế độ giao đồ: **`direct`** (cấp thẳng `bot.getInventory()`) và **`drop`** (thả sinh tồn trước mặt Bot), tùy chọn tự gửi **`!macdo`**.
- **Custom Give Form (Bedrock)** tối ưu cảm ứng (Dropdown nhóm → Vật phẩm → Số lượng → Phù phép / Tự mặc / Xóa đồ cũ **có xác nhận 2 bước**).
- Lệnh nhanh cho Java/Console: `/bot kit <id> [direct|drop]`, `/bot give <item> [số] [direct|drop]`.

### 3. Bảo mật & Kiến trúc
- **Whitelist tuyệt đối (`whitelist-only: true`)**, chặn cả **OP** nếu không có trong danh sách. Chủ mặc định: `Muitenvn` (Java), `.Ngocmuiten` (Bedrock).
- Tách riêng **`secrets.yml`** (`MOD_API_KEY`), **`data.yml`** (dữ liệu động allow/block/UUID/overrides — giữ nguyên comment `config.yml`), **`kits.yml`**, và **`lang/vi.yml` + `lang/en.yml`** (reload nóng bằng `/bot reload`).
- Giao diện **Bedrock Cumulus** dùng icon texture gốc (`textures/items/...`, `textures/blocks/...`), **Java Chest GUI 54 ô** dùng `BridgeMenuHolder` (`InventoryHolder` an toàn) + dải chọn nhanh `!hotbar 1–9` + ưu tiên Shift+Click vào túi Bot.

## Build (Termux + `proot-distro` Ubuntu & GitHub Actions)

```bash
proot-distro login ubuntu
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge clean build
```

- Bytecode: **Java 17** (`spigot-api:1.20.4-R0.1-SNAPSHOT`, `floodgate:api:2.2.3-SNAPSHOT`), chạy tốt trên Paper/Spigot **1.21.4 (Java 21)**.
- File xuất ra: **`build/libs/TouchSmpBotBridge-Server-4.3.0.jar`**.
