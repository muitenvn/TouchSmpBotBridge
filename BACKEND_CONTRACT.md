# Hợp đồng API Đồng bộ: TouchSmpBotBridge v4.0.0 <-> Backend Bot (`b-tver`)

Tài liệu này tóm tắt **chính xác** cách Plugin `TouchSmpBotBridge v4.0.0` gọi Backend Bot (`https://b-tver.onrender.com`) và các mục cần người làm Backend Bot xác nhận / bổ sung để đồng bộ 100%.

---

## 1. Xác thực & Endpoint hiện tại (API v2 — giữ tương thích ngược 100%)

Mỗi HTTP request từ Plugin gửi cả 2 header:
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

Mã HTTP mà Plugin phân biệt rõ:
- `2xx`: Thành công (đọc `status`, `bot_username`, `message`, `state`).
- `401 / 403`: **Sai `MOD_API_KEY`** → Plugin dừng retry ngay (`AUTH_FAILED`) để không spam Render.
- `409`: **Bot chưa chạy / đang bận khởi động** → Hiển thị `error` cho người chơi.
- `502 / 503 / 504` hoặc lỗi mạng: Coi như Render đang thức dậy (`WAKING`) → Auto-Start retry có backoff.

---

## 2. Dữ liệu JSON Plugin gửi lên

### `POST /api/mod/command`
```json
{
  "command": "!danh .Ngocmuiten",
  "sender": "Ngocmuiten",
  "sender_raw": ".Ngocmuiten",
  "is_bedrock": true
}
```
> **Ghi chú:** Khi `api.multi-bot-param: true` trong `config.yml`, Plugin gửi thêm `"bot_name": "HuyHoangVN"` (và `?bot=HuyHoangVN` với `GET /api/mod/state`). Các field mới (`sender_raw`, `is_bedrock`) hoàn toàn an toàn với Backend cũ bỏ qua field thừa.

### `POST /api/mod/batch`
```json
{
  "sender": "Muitenvn",
  "sender_raw": "Muitenvn",
  "is_bedrock": false,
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
  "command_owners": "Muitenvn,.Ngocmuiten",
  "enable_spawn_chest": true
}
```

---

## 3. Dữ liệu `state` mong muốn trả về từ Backend

```json
{
  "status": "running",
  "bot_username": "HuyHoangVN",
  "message": "OK",
  "state": {
    "username": "HuyHoangVN",
    "hp": 20.0,
    "maxHp": 20.0,
    "food": 20,
    "totemCount": 3,
    "gappleCount": 12,
    "pearls": 16,
    "pingMs": 85,
    "pvpMode": false,
    "pvpStyle": "full",
    "pvpSkills": {
      "crystal": true,
      "pearl": true,
      "ninja": true,
      "cung": true,
      "mace": true,
      "cobweb": true
    },
    "activeTask": {
      "kind": "mine",
      "goal": "iron_ore 32"
    },
    "x": 120.5,
    "y": 64.0,
    "z": -45.2
  }
}
```

---

## 4. Checklist gửi người làm Backend Bot (`b-tver`)

1. **Tên người chơi Bedrock có dấu `.` đầu (`.Ngocmuiten`):**
   - Trong `command_owners` hiện Plugin gửi `"Muitenvn,.Ngocmuiten"` (có thể chỉnh trong `config.yml`). Backend nên chấp nhận khớp cả có dấu `.` và không có dấu `.` cho tài khoản Floodgate/Geyser.
   - Đảm bảo `!hove`, `!danh`, `!tpa` không cắt hoặc làm mất dấu `.` ở đầu tên người chơi khi gọi lệnh in-game hoặc tìm `bot.players[name]`.
   - Khi Backend nâng cấp, khuyến nghị đọc `sender_raw` và `is_bedrock`.
2. **Xác nhận cú pháp các lệnh dễ lệch:**
   - `!chat <msg>`: Giữ nguyên toàn bộ phần sau dấu cách đầu tiên (ví dụ `!chat /tpa .Ngocmuiten` hoặc `!chat xin chào mọi người`).
   - `!vutdo`: Có cần tham số `<item> <amount>` hoặc `all` không?
   - `!catdo`: Cất vào rương gần nhất hay cần tọa độ?
   - `!tui`: Có thể trả thêm mảng `inventory` (JSON) trong `/api/mod/state` nếu muốn xem túi đồ khi Bot đứng xa hoặc chưa online trực tiếp trên server.
3. **Đa Bot (Multi-Bot):**
   - Nếu hỗ trợ chạy nhiều Bot cùng lúc, xác nhận nhận `bot_name` (POST JSON) và `?bot=<name>` (GET `/state`) rồi bật `api.multi-bot-param: true` trong `config.yml`.
4. **Hành vi `POST /api/mod/batch`:**
   - Nên chạy tuần tự theo thứ tự mảng `commands` (như `["!pvp off", "!stop"]`). Nếu gặp lệnh `!stop` / `!dung`, hủy ngay phần còn lại nếu cần.
