# TouchSmpOptimizer v1.0.0

Plugin **tối ưu hiệu năng, giảm độ trễ và chẩn đoán thời gian thực siêu nhẹ (< 0.5ms/tick)** cho **Paper 1.21.4 (Java 21)**, tối ưu riêng cho server Crossplay Java + Bedrock (`Geyser` / `Floodgate` / `LetMeDespawn`).

- **Tag Release:** `opt-v*` *(hiện tại: `opt-v1.0.0`)*
- **File build:** `TouchSmpOptimizer-1.0.0.jar` *(dùng API chính thống Paper 1.21.4 — không NMS hack)*
- **Quyền:** `touchsmp.optimizer` *(mặc định OP / Console)*

## Lệnh quản trị (`/tsopt`, tắt `/opt`, `/tsperf`)
- `/tsopt report` — TPS (1m/5m/15m), MSPT (avg/p95/max), RAM + GC pause gần nhất, chunks theo world, top 5 Entity, top 5 chunk nặng nhất, danh sách người chơi kèm ping + `[Java]` / `[Bedrock]`.
- `/tsopt spikes` — 20 cú giật spike gần nhất (`>= spike-threshold-ms`) kèm nguyên nhân nghi ngờ (GC / world save / chunk load / entity).
- `/tsopt ping` — ping, jitter (độ dao động), chất lượng mạng và `view-distance` hiệu dụng từng người chơi.
- `/tsopt clean [items|xp|projectiles|all]` — dọn rác an toàn *(bảo vệ đồ đặt tên, giáp/vũ khí Netherite/Diamond, Totem, Elytra, Shulker Box, Trident, thú cưng đã thuần hóa, dân làng có nghề)*.
- `/tsopt preset <balanced|pvp|low-lag|high-view>` — áp dụng cấu hình nhanh tức thì không cần restart.
- `/tsopt set <key> <value>` — chỉnh nóng (`view-min`, `view-max`, `sim-min`, `sim-max`, `bedrock-view`, `bedrock-sim`, `spike-threshold`, `dynamic-distance`, `elytra-throttle`, `elytra-view`, `item-merge`, `xp-merge`, `mob-ai-throttle`, `mob-ai-radius`, `mspt-down`, `mspt-up`).
- `/tsopt status` · `/tsopt reload` — xem trạng thái / tải lại `config.yml`.

## Tích hợp vào `TouchSmpAutoUpdater`
`TouchSmpAutoUpdater v1.1.0+` đã tích hợp sẵn target này và tự merge vào `config.yml` cũ. Nếu dùng bản cũ hơn, thêm vào `plugins/TouchSmpAutoUpdater/config.yml` mục `targets:`:

```yaml
  - name: "TouchSmpOptimizer"
    enabled: true
    repo: "muitenvn/TouchSmpBotBridge"
    tag-prefix: "opt-v"
    asset-prefix: "TouchSmpOptimizer-"
    asset-suffix: ".jar"
    extra-assets: []
```
