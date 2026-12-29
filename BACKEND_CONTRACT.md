# Hợp đồng API Đồng bộ: TouchSmpBotBridge `v4.7.0` / Client `v1.0.2` ↔ `muitenvn/b-tver`

Đối chiếu với `muitenvn/b-tver` (commit `0c96c35` + bản mở rộng 90 lệnh / 18 endpoint `/api/mod/*`).

## 1. Đủ 18 Endpoint `/api/mod/*` (chỉ `/ping` không cần key)
- **Quản lý & telemetry cơ bản (12):**
  1. `GET /api/mod/ping` — đánh thức Render Free (không cần key).
  2. `POST /api/mod/handshake` — bắt tay đồng bộ phiên bản (`modVersion`).
  3. `GET /api/mod/bots` — danh sách Bot đang chạy trên node.
  4. `GET /api/mod/logs` — xem log gần nhất.
  5. `GET /api/mod/commands` — danh sách registry lệnh backend.
  6. `GET /api/mod/state?bot=<name>` — telemetry tổng hợp (`hp`, `food`, `oxygen`, `totemCount`, `pvpMode`, `pvpSkills`, `activeTask`...).
  7. `POST /api/mod/command` — gửi 1 lệnh Bot (`botName` camelCase).
  8. `POST /api/mod/batch` — gửi tối đa **10 lệnh/lần**.
  9. `GET /api/mod/events` — luồng SSE thời gian thực.
  10. `POST /api/mod/bot/start` — bật Bot.
  11. `POST /api/mod/bot/stop` — tắt Bot.
  12. `POST /api/mod/bot/restart` — khởi động lại Bot.
- **Mở rộng mới (6):**
  13. `GET /api/mod/inventory` — xem túi đồ và giáp đang mặc.
  14. `GET /api/mod/players` — danh sách người chơi online theo góc nhìn Bot.
  15. `GET /api/mod/pos` — tọa độ & hướng nhìn (`yaw`/`pitch`).
  16. `GET /api/mod/health` — chỉ số sức khỏe kết hợp server.
  17. `POST /api/mod/chat` — gửi chat nhanh (`{ message, botName, sender }`).
  18. `POST /api/mod/action` — gửi hành động JSON chuẩn (`{ action, params, botName, sender }` — `stop`, `resume`, `home`, `goto`, `mine`, `follow`, `give`, `scan`...).

## 2. Xác thực, Multi-Backend & Crossplay
- Header xác thực: `Authorization: Bearer <KEY>` và `X-Mod-Key: <KEY>`.
- **Multi-Backend `nodes:`** (`server-v4.6.0+`): phân biệt rõ `type: "render"` (ngủ đông ~40s, timeout dài) và `type: "standard"` (VPS/Railway/Koyeb/Termux, timeout ngắn). Tách khóa riêng trong `secrets.yml → node-keys`.
- Kiểm tra quyền trên Server giữ nguyên dấu `.` cho Bedrock (`.Ngocmuiten`); khi gửi `sender` sang API Bot tự bỏ dấu `.` đầu khớp `^[A-Za-z0-9_]{3,16}$`.
- Ánh xạ kỹ năng Cung: **`cung ↔ bow`**.

## 3. Đủ 90 lệnh đồng bộ (`commands-map` / `commandsMap`)

| Nhóm | Số lệnh | Danh sách lệnh |
|---|---:|---|
| **Di chuyển & Dịch chuyển** | 25 | `!di`, `!goto`, `!den`, `!follow`, `!sethome`, `!home`, `!patrol`, `!unstuck`, `!tpa`, `!tpaccept`, `!tpdeny`, `!tpcancel`, `!ngoi`, `!nhay`, `!pos`, `!look`, `!circle`, `!back`, `!sprint`, `!spawn`, `!warp`, **`!waypoint`**, **`!yaw`**, **`!swim`**, **`!dodge`** |
| **Thu thập, Farm & Sinh tồn** | 22 | `!dao`, `!chop`, `!farm`, `!hunt`, `!fish`, `!pickup`, `!smelt`, `!craft`, `!sleep`, `!respawn`, `!afk`, `!tunnel`, `!pillar`, `!scan`, `!plant`, `!use`, `!attack_mob`, `!wander`, **`!bridge`**, **`!digdown`**, **`!torch`**, **`!weather`** |
| **Túi đồ & Giao nhận** | 17 | `!tui`, `!ve`, `!vutdo`, `!catdo`, `!an`, `!macdo`, `!totem`, `!cam`, `!hotbar`, `!give`, `!take`, `!sort`, `!swap`, **`!armor`**, **`!count`**, **`!open`**, **`!trash`** |
| **Chiến đấu & Hỗ trợ** | 9 | `!pvp`, `!danh`, `!kieupvp`, `!hove`, `!assist`, `!retreat`, `!shield`, **`!target`**, **`!bow`** |
| **Điều khiển, Thông tin & Hệ thống** | 17 | `!dung`, `!tiep`, `!chat`, `!trangthai`, `!ping`, `!hud`, `!caidat`, `!themchu`, `!xoachu`, `!thoat`, `!auth`, `!players`, `!msg`, `!server`, `!help`, **`!health`**, **`!near`** |

- Tổng cộng: **90 lệnh** (toàn bộ cấu hình được trong `config.yml` / `touchsmp-bridge.json`).
- Lệnh `!auth` mặc định: **`!auth TouchSMP 4.7.0`**.
