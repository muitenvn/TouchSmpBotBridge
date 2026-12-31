# TouchSmpOptimizer v1.1.0

Plugin **tối ưu hiệu năng, chống lag/nổ farm, cứu hộ khẩn cấp và chỉnh nóng toàn diện** cho **Paper 1.21.4 (Java 21)** Crossplay (`Geyser` / `Floodgate` / `LetMeDespawn`).

- **Tag Release:** `opt-v*` *(hiện tại: `opt-v1.1.0`)*
- **File build:** `TouchSmpOptimizer-1.1.0.jar` *(API chính thống Paper 1.21.4 — KHÔNG ép save region trên main thread, KHÔNG chunk-preloading, KHÔNG đụng lighting Starlight)*
- **Quyền:** `touchsmp.optimizer` *(mặc định OP / Console)*
- **Config:** `config-version: 2` (đủ 11 nhánh chú thích tiếng Việt; tự backup `backups/config-v1-*.yml` & migrate sạch từ `v1.0.0`).

## Lệnh quản trị nóng (`/tsopt`, tắt `/opt`, `/tsperf`)
- **Chẩn đoán & cứu hộ:** `/tsopt report`, `/tsopt spikes`, `/tsopt ping`, `/tsopt topchunks [n]`, `/tsopt topentities`, `/tsopt status`, `/tsopt emergency <auto|on|off>`.
- **Dọn rác an toàn:** `/tsopt clean [items|xp|projectiles|all]` *(bảo vệ đồ đặt tên, enchant, Netherite/Diamond, Totem, Elytra, Shulker Box, Trident, Mace, thú cưng đã thuần hóa, dân làng, `exempt-types`)*.
- **Presets & chỉnh mọi khóa config:** `/tsopt preset <balanced|pvp|low-lag|high-view>`, `/tsopt set <key> <value>`, `/tsopt config <list [nhánh]|get <key>|set <key> <val>|reset [key]>`, `/tsopt reload`.
- **Chỉnh từng World (tự lưu `config.yml`):** `/tsopt world <world|all> <status|view|sim|send-view|spawn-limit|spawn-ticks|gamerule> ...`.
- **Chỉnh riêng người chơi:** `/tsopt player <tên> <view|sim> <số>` | `/tsopt player <tên> reset`.

## Tính năng mới ở `v1.1.0`
1. **Giới hạn Entity & Item theo chunk:** `entities.max-per-chunk: 45` (bỏ qua `CUSTOM`/`SPAWNER_EGG`/`BREEDING`), `entities.max-items-per-chunk: 80` (tự merge item/XP trước, vượt nữa mới trim rác cũ không quý).
2. **Auto-Emergency Watchdog:** tự kích hoạt khi `TPS < 18.0` hoặc `MSPT avg > 45ms` liên tục `10s`; dọn rác, hạ min view/sim, siết mob AI xuống `32` block, bật redstone throttle; tự khôi phục khi MSPT `< 25ms` ổn định `30s`.
3. **Redstone Anti-Clock & Hopper Monitor:** chỉ can thiệp khi MSPT cao hoặc Emergency; cảnh báo chunk vượt `16` hopper và giãn nhịp nhẹ khi lag.
4. **Smart Chunk Unload:** mỗi `300s` unload chunk rỗng ngoài bán kính `8` chunk quanh người chơi, bỏ qua force-load & plugin ticket.
