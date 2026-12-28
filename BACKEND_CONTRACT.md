# Hợp đồng API Đồng bộ: TouchSmpBotBridge Server Plugin `v4.4.0` ↔ `muitenvn/b-tver`

Đối chiếu trực tiếp với mã nguồn thật **`muitenvn/b-tver`** (`server.ts`, `bot/commandEngine.js`, `bot/bot.js`).

> Lưu ý tách sản phẩm: tài liệu này áp dụng cho **Server Plugin** (`server-v*`, `TouchSmpBotBridge-Server-*.jar`). Bản **Java Client Mod** (Fabric 1.21.4, `client-v*`, `TouchSmpBotBridge-Client-Fabric-*.jar`) nếu xây dựng sau sẽ dùng chung cùng bộ endpoint API v2 và bảng ánh xạ `commands-map` này.

## 1. Endpoint & Giao thức HTTP
- **`GET /api/mod/ping`** — đánh thức Render Free (không yêu cầu key).
- **`POST /api/mod/handshake`** — bắt tay đồng bộ trạng thái kết nối & phiên bản plugin (`modVersion`).
- **`GET /api/mod/state?bot=<name>`** — đọc telemetry thật: `alive`, `hp`, `maxHp`, `food`, `oxygen`, `totemCount`, `gappleCount`, `waterBuckets`, `pearls`, `crystals`, `obsidian`, `blocks`, `emptySlots`, `armorCount`, `heldItem`, `dimension`, `x/y/z`, `pingMs`, `pvpMode`, `pvpStyle`, `pvpSkills`, `huntTarget`, `bodyguardTarget`, `owners[]`, `bots[]`, `activeTask.summary`.
- **`POST /api/mod/command`** — gửi 1 lệnh Bot (`botName` camelCase).
- **`POST /api/mod/batch`** — gửi danh sách lệnh theo chunk tối đa **10 lệnh/lần** đúng giới hạn `b-tver`.
- **`POST /api/mod/bot/start`** / **`POST /api/mod/bot/stop`** — vòng đời phiên Bot (auto-start có retry cho Render ngủ ~40s, auto-stop khi tắt server).

## 2. Xác thực & Tên người chơi Crossplay
- Gửi khóa qua 2 header: `Authorization: Bearer <MOD_API_KEY>` và `X-Mod-Key: <MOD_API_KEY>` (đọc từ `secrets.yml` hoặc biến môi trường `TSMP_MOD_API_KEY`).
- Kiểm tra quyền trên Server giữ nguyên dấu `.` cho tài khoản Bedrock (vd: `.Ngocmuiten`).
- Khi gửi `sender` / `playerName` sang API Bot: chuẩn hóa bỏ dấu `.` đầu và khớp `^[A-Za-z0-9_]{3,16}$` để phía `mineflayer` không lỗi định dạng.
- Tự động ánh xạ key kỹ năng Cung: **`cung ↔ bow`** (`pvpSkills.bow`).

## 3. Đủ 74 lệnh đồng bộ trong `config.yml` → `commands-map`

| Nhóm | Số lệnh | Danh sách lệnh |
|---|---:|---|
| **Di chuyển & Dịch chuyển** | 21 | `!di`, `!goto`, `!den`, `!follow`, `!sethome`, `!home`, `!patrol`, `!unstuck`, `!tpa`, `!tpaccept`, `!tpdeny`, `!tpcancel`, `!ngoi`, `!nhay`, `!pos`, `!look`, `!circle`, `!back`, `!sprint`, `!spawn`, `!warp` |
| **Thu thập, Farm & Sinh tồn** | 18 | `!dao`, `!chop`, `!farm`, `!hunt`, `!fish`, `!pickup`, `!smelt`, `!craft`, `!sleep`, `!respawn`, `!afk`, `!tunnel`, `!pillar`, `!scan`, `!plant`, `!use`, `!attack_mob`, `!wander` |
| **Túi đồ & Giao nhận** | 13 | `!tui`, `!ve`, `!vutdo`, `!catdo`, `!an`, `!macdo`, `!totem`, `!cam`, `!hotbar`, `!give`, `!take`, `!sort`, `!swap` |
| **Chiến đấu & Hỗ trợ** | 7 | `!pvp`, `!danh`, `!kieupvp`, `!hove`, `!assist`, `!retreat`, `!shield` |
| **Điều khiển, Giao tiếp & Hệ thống** | 15 | `!dung`, `!tiep`, `!chat`, `!trangthai`, `!ping`, `!hud`, `!caidat`, `!themchu`, `!xoachu`, `!thoat`, `!auth`, `!players`, `!msg`, `!server`, `!help` |

- Tổng cộng: **74 lệnh**, toàn bộ đều cấu hình được tên lệnh trong `config.yml` (`commands-map`) mà không cần sửa code Java.
- Lệnh `!auth` gửi mặc định: **`!auth TouchSMP 4.4.0`**.
- **9 công tắc sống (`!caidat`)**: `langthang`, `danhquai`, `ruongspawn`, cùng 6 kỹ năng PvP (`crystal`, `pearl`, `ninja`, `bow`/`cung`, `mace`, `cobweb`).

## 4. Auto-Updater & Zero-Loss Migration (Repo Public)
- Tag Release của Server Plugin: **`server-v<version>`** (vd: `server-v4.4.0`).
- Asset JAR của Server Plugin: **`TouchSmpBotBridge-Server-<version>.jar`**.
- Auto-Updater lọc duy nhất tag `server-v*` qua `https://api.github.com/repos/muitenvn/TouchSmpBotBridge/releases?per_page=30`, xác thực **SHA-256 `digest`** + `plugin.yml`, tải vào `plugins/update/` và chờ lần khởi động lại tiếp theo.
- Khi khởi động bản mới, `YamlMigrationHelper` tự sao lưu file cũ vào `backups/` và chèn thêm key mới còn thiếu — không mất cấu hình hay dữ liệu.
