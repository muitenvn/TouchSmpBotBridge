# Hợp đồng API Đồng bộ: TouchSmpBotBridge v4.1.0 <-> Backend Bot (`b-tver`)

Tài liệu này tóm tắt **chính xác** cách Plugin `TouchSmpBotBridge v4.1.0` gọi Backend Bot (`https://b-tver.onrender.com`) và các mục cần người làm Backend Bot xác nhận / bổ sung để đồng bộ 100%.

---

## 1. Xác thực & Endpoint (API v2 — tương thích ngược 100%)

Mỗi HTTP request gửi 2 header:
- `Authorization: Bearer <MOD_API_KEY>`
- `X-Mod-Key: <MOD_API_KEY>`
- `Accept: application/json`

| Method | Endpoint | Timeout Plugin | Ghi chú |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/mod/handshake` | 55s (wake-up) / 15s (ping) | Đánh thức Render Free & lấy trạng thái nhanh |
| `GET` | `/api/mod/state` | 10s | Poll trạng thái cho Menu & BossBar/ActionBar HUD |
| `POST` | `/api/mod/command` | 15s | Gửi 1 lệnh duy nhất |
| `POST` | `/api/mod/batch` | 15s | Gửi mảng lệnh (chunk mặc định 5 lệnh/request) |
| `POST` | `/api/mod/bot/start` | 55s (wake-up) / 15s (thủ công) | Gửi cấu hình phiên (`session`) để bật Bot |
| `POST` | `/api/mod/bot/stop` | 5s (shutdown) / 15s (thủ công) | Dừng sạch tiến trình Bot |

Mã HTTP mà Plugin phân biệt:
- `2xx`: Thành công (đọc `status`, `bot_username`, `message`, `state`).
- `401 / 403`: **Sai `MOD_API_KEY`** → dừng retry ngay (`AUTH_FAILED`).
- `409`: **Bot chưa chạy / đang bận khởi động** → hiển thị `error` cho người chơi.
- `502 / 503 / 504` hoặc lỗi mạng: coi như Render đang thức dậy (`WAKING`).

---

## 2. Dữ liệu JSON Plugin gửi lên

> **Chuẩn `mineflayer`:** `sender` và `playerName` **luôn bỏ dấu `.` ở đầu** (VD `.Ngocmuiten` → `Ngocmuiten`) và khớp chặt regex `^[A-Za-z0-9_]{3,16}$`.
> Các field mở rộng (`sender_raw`, `is_bedrock`) **mặc định TẮT** (`api.send-extended-metadata: false`) để tránh lỗi `400` với backend kiểm tra schema chặt.

### `POST /api/mod/command`
```json
{
  "command": "!danh .Ngocmuiten",
  "sender": "Ngocmuiten"
}
```

### `POST /api/mod/batch`
```json
{
  "sender": "Muitenvn",
  "commands": ["!pvp off", "!stop"]
}
```

### `POST /api/mod/bot/start`
```json
{
  "host": "crossplayvn.seedloaf.gg",
  "port": "25565",
  "version": "1.21.4",
  "play_minutes": "720",
  "random_username": false,
  "custom_username": "HuyHoangVN",
  "enable_attack": true,
  "min_attack_sec": "0.2",
  "max_attack_sec": "60",
  "enable_wander": true,
  "enable_respawn": true,
  "enable_mob_combat": true,
  "enable_chat_commands": true,
  "command_owners": "Muitenvn,Ngocmuiten",
  "enable_spawn_chest": true
}
```

---

## 3. Checklist gửi người làm Backend Bot (`b-tver`)

1. **Chuẩn hóa tên Bedrock (`.Ngocmuiten`):**
   - `sender` / `playerName` / `command_owners` đều gửi dạng bỏ dấu `.` (`Ngocmuiten`, `^[A-Za-z0-9_]{3,16}$`).
   - Khi Bot chạy lệnh in-game (`/tpa`, `/tpaccept`) hoặc tìm `bot.players[...]`, Backend nên kiểm tra khớp cả `name` và `.` + `name`.
2. **Xác nhận cú pháp lệnh dễ lệch:**
   - `!tpa` (nếu Backend hỗ trợ riêng, đổi ngay `commands-map.tpa` trong `config.yml`).
   - `!chat`: giữ nguyên phần sau dấu cách đầu tiên (`!chat /tpa .Ngocmuiten`).
   - `!vutdo`: vứt hết đồ thừa hay cần `<item> <số lượng>`?
   - `!catdo`: tự tìm rương gần nhất hay cần tọa độ?
   - `!tui`: có thể trả thêm mảng `inventory` trong `GET /api/mod/state` để hiển thị trực quan khi Bot đứng xa?
   - Xác nhận tên **5 kiểu PvP** (`full`, `kiem`, `crystal`, `cung`, `thu`) và **6 kỹ năng** (`crystal`, `pearl`, `ninja`, `cung`, `mace`, `cobweb`).
3. **Đa Bot (Multi-Bot):**
   - Nếu hỗ trợ chạy nhiều Bot cùng lúc, xác nhận nhận `bot_name` (POST JSON) và `?bot=<name>` (GET `/state`) rồi bật `api.multi-bot-param: true`.
4. **Thứ tự `POST /api/mod/batch` & Endpoint đánh thức:**
   - Chạy tuần tự đúng thứ tự mảng `commands` (`["!pvp off", "!stop"]`).
   - *(Khuyến nghị — không bắt buộc)*: thêm `GET /health` nhẹ để đánh thức Render nhanh hơn.
