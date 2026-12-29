# TouchSmpBotBridge — Java Client Mod (Fabric `1.20.4` + `1.21.4`)

Bản **thứ 4** trong hệ sinh thái `TouchSmpBotBridge` (nâng cấp toàn diện từ `touch-smp-helper-1.20.4-2.7.3`):
- **Tag Release:** `client-v*` *(hiện tại: `client-v1.0.0`)*
- **Workflow CI:** [build-client.yml](../.github/workflows/build-client.yml) — tự build song song cả **2 phiên bản**:
  - `TouchSmpBotBridge-Client-Fabric-1.20.4-1.0.0.jar` *(Java 17 — tương thích PojavLauncher / TouchController)*
  - `TouchSmpBotBridge-Client-Fabric-1.21.4-1.0.0.jar` *(Java 21 — khớp server Paper 1.21.4)*

## Tính năng mới & nâng cấp
1. **Giao diện `Obsidian Glass` hoàn toàn mới (5 theme đổi nhanh):** đồng bộ tông nền tối với `TouchSmpBedrockUI`, bo góc sắc nét, responsive cho cả PC lẫn màn hình điện thoại nhỏ.
2. **Đồng bộ API v2 + Live SSE đầy đủ ([BACKEND_CONTRACT.md](../BACKEND_CONTRACT.md)):**
   - Đủ 8 endpoint (`/ping`, `/handshake`, `/state`, `/command`, `/batch` chunk tối đa 10, `/bot/start`, `/bot/stop`, `/events` SSE tự reconnect).
   - Tự tách file khóa bí mật `config/touchsmp-secrets.json` khỏi cấu hình chia sẻ `config/touchsmp-bridge.json`.
   - Hỗ trợ **74 lệnh `b-tver`** tùy biến trong `commandsMap` và tự ánh xạ `cung ↔ bow`.
3. **11 Kit chuẩn đồng bộ `kits.yml`:** 3 chế độ cấp — **Server Bridge (`/bot kit <id>`, không cần OP)**, **OP (`/give`)**, và **Survival Drop** (có nút lọc đồ `1.21+` cho Mace/Wind Charge).
4. **Liên kết Server Plugin:** nút 1 chạm `/bot here`, `/bot tp`, `/bot inv`, `/menu`, `/tsui mode grid|chest|classic`.
5. **Giữ & nâng cấp toàn bộ tinh hoa bản cũ:**
   - **Dual Bot HUD** (`Full` / `Compact` / `Hidden`, 3 góc màn hình, cảnh báo nguy hiểm & nháy trúng đòn)
   - **Vòng tròn Bot (`BotRadialScreen`)** 8 nút + hub trạng thái sống
   - **Bàn phím cảm ứng (`TouchKeyboardScreen`)** tối ưu PojavLauncher
   - **Camera Kèo điện ảnh (`DuelCameraController` + `CameraMixin`)** góc rộng 3/4 + tự đảo POV khi combo + thanh Momentum
   - **6 phím tắt:** `H` (Menu), `G` (Vòng tròn), `J` (Tâm: Đánh/Tới), `K` (Tâm: Đào khối), `V` (Cam Kèo), `X` (Dừng khẩn `!dung`)

## Build cục bộ (Termux/Ubuntu + Gradle 8.11.1)

```bash
/opt/gradle-8.11.1/bin/gradle -p client-fabric -PmcVersion=1.20.4 clean build
/opt/gradle-8.11.1/bin/gradle -p client-fabric -PmcVersion=1.21.4 clean build
```
