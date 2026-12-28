# Hợp đồng API Đồng bộ: TouchSmpBotBridge v4.2.0 <-> `muitenvn/b-tver`

Đã đối chiếu trực tiếp với mã nguồn thật **`muitenvn/b-tver`** (`server.ts`, `bot/commandEngine.js`, `bot/bot.js`).

## Các điểm đã khớp 100% trong `v4.2.0`
- Đủ **7 endpoint**: `GET /api/mod/ping` (đánh thức Render không cần key), `POST /api/mod/handshake`, `GET /api/mod/state`, `POST /api/mod/command`, `POST /api/mod/batch` (chunk **10 lệnh** đúng giới hạn `b-tver`), `POST /api/mod/bot/start`, `POST /api/mod/bot/stop`.
- Tham số đa Bot chuẩn **`botName`** (camelCase trong `POST` body) và **`?bot=<name>`** (trong `GET /api/mod/state`).
- Tự động ánh xạ key kỹ năng Cung: **`cung ↔ bow`** (khớp `pvpSkills.bow` của `b-tver`).
- Đọc đầy đủ telemetry thật từ `b-tver`: `alive`, `hp`, `maxHp`, `food`, `oxygen`, `totemCount`, `gappleCount`, `waterBuckets`, `pearls`, `crystals`, `obsidian`, `blocks`, `emptySlots`, `armorCount`, `heldItem`, `dimension`, `x/y/z`, `pingMs`, `pvpMode`, `pvpStyle`, `pvpSkills`, `huntTarget`, `bodyguardTarget`, `owners[]`, `bots[]`, `activeTask.summary`.
- Lệnh native khớp trực tiếp `commandEngine.js`: `!tpa`, `!tpaccept`, `!tpdeny`, `!tpcancel`, `!di`, `!dao` (hỗ trợ ∞ vô hạn), `!ve [tên]`, `!vutdo [tên]`, `!hove on|off [tên]`, `!caidat` (9 công tắc sống), `!themchu`, `!xoachu`, `!ngoi`, `!nhay`, `!thoat`, `!hud`.
