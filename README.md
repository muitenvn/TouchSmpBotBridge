# TouchSmpBotBridge — Hệ Sinh Thái 4 Sản Phẩm Độc Lập Trong 1 Repo

Repo tổng hợp **4 sản phẩm tách biệt hoàn toàn** về thư mục, tag Release, tên file JAR và workflow CI để **`TouchSmpAutoUpdater`** cập nhật chính xác 100%, không bao giờ nhầm bản hay tự xóa chính mình.

| # | Sản phẩm | Thư mục | Chạy ở đâu | Tag Release | File bàn giao | Workflow CI |
|---|---|---|---|---|---|---|
| **1** | **Bot Controller (Server Plugin)** | `./` (gốc repo) | Paper/Spigot 1.21.4 (Bedrock Forms + Java Chest GUI) | `server-v*` *(hiện tại: `server-v4.6.0`)* | `TouchSmpBotBridge-Server-<ver>.jar` | [build-server.yml](.github/workflows/build-server.yml) |
| **2** | **Bedrock UI Builder (Server Plugin)** | [bedrock-ui/](bedrock-ui/) | Paper 1.21.4 + Geyser 2.13.0 + Floodgate 2.2.5 | `ui-v*` *(hiện tại: `ui-v1.0.5`)* | `TouchSmpBedrockUI-<ver>.jar` + `TouchSmpBedrockUI.mcpack` | [build-ui.yml](.github/workflows/build-ui.yml) |
| **3** | **Standalone Auto-Updater (Server Plugin)** | [updater/](updater/) | Paper/Spigot 1.21.4 *(cài 1 lần dùng mãi mãi)* | `updater-v*` *(hiện tại: `updater-v1.0.0`)* | `TouchSmpAutoUpdater-<ver>.jar` | [build-updater.yml](.github/workflows/build-updater.yml) |
| **4** | **Java Client Mod (Fabric)** | [client-fabric/](client-fabric/) | Minecraft Java `1.20.4` + `1.21.4` (PC / PojavLauncher) | `client-v*` *(hiện tại: `client-v1.0.1`)* | `TouchSmpBotBridge-Client-Fabric-{1.20.4,1.21.4}-<ver>.jar` | [build-client.yml](.github/workflows/build-client.yml) |

---

## 1. Bot Controller Server Plugin (`server-v4.6.0`)
- **Multi-Backend `nodes:`** — chạy song song nhiều Bot trên nhiều host/RAM độc lập, tự phân biệt **`render`** (tự `/ping`, timeout 55s, retry dài) và **`standard`** (VPS/Railway/Koyeb/Termux, timeout ngắn 12s). Lệnh `/bot nodes`.
- Tách khóa API từng node trong `secrets.yml → node-keys` (node đầu tiên tự fallback sang `mod-api-key` cũ để nâng cấp **không cần cấu hình lại**).
- Đủ **74 lệnh** `b-tver`, **11 Kit** trong `kits.yml` (đồng bộ `RESPAWN_ANCHOR:64` + full công cụ/vũ khí), **Whitelist tuyệt đối** (chặn cả OP), **Zero-Loss Config Auto-Migration** (`backups/`).
- **Đã gỡ bỏ auto-updater nội bộ** — mọi cập nhật do **`TouchSmpAutoUpdater`** đảm nhận.

## 2. Bedrock UI Builder (`ui-v1.0.5` / pack `v1.0.6`)
- Chi tiết: [bedrock-ui/README.md](bedrock-ui/README.md).
- Reskin toàn bộ SimpleForm sang **nền tối + lưới 2 cột cuộn dọc**, CustomForm khung tối an toàn.
- Chữ to & cân đối hơn: tách `label` (`0.94`) & `subtext` (`0.80`), nút động (`0.90`), chỉnh được trong `config.yml` và từng `menus/*.yml`.
- **Chế độ giao diện cá nhân (`/tsui mode [grid|chest|classic]`):** lưu theo UUID vào `data.yml`, mở Form 3 nút chọn trên Bedrock, có nút chuyển nhanh ở góc dưới menu.

## 3. Standalone Auto-Updater (`updater-v1.0.0`)
- Chi tiết: [updater/README.md](updater/README.md).
- **Cài 1 lần dùng mãi mãi** — không bao giờ tự xóa/tự cập nhật chính nó, không đụng config/data/secrets.
- Tự cập nhật `TouchSmpBotBridge`, `TouchSmpBedrockUI` + đồng bộ `.mcpack` sang `plugins/Geyser-Spigot/packs/`, và dễ thêm plugin mới trong `config.yml` → `targets:`.
- Lệnh: `/tsupdate [check|download|status|apply|reload]`.

## 4. Java Client Mod (`client-v1.0.1` — Fabric `1.20.4` + `1.21.4`)
- Chi tiết: [client-fabric/README.md](client-fabric/README.md).
- Dual-target: `TouchSmpBotBridge-Client-Fabric-1.20.4-1.0.1.jar` (Java 17) & `TouchSmpBotBridge-Client-Fabric-1.21.4-1.0.1.jar` (Java 21).
- Giao diện `Obsidian Glass` (5 theme), API v2 + Live SSE (`/api/mod/events`), 74 lệnh `b-tver`, 11 Kit (Bridge/OP/Survival), Touch Keyboard, Dual HUD, Vòng tròn Bot, Camera Kèo điện ảnh & 6 phím tắt.

## Build trên Termux + `proot-distro` Ubuntu

```bash
proot-distro login ubuntu
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/bedrock-ui clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/updater clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/client-fabric -PmcVersion=1.20.4 clean build
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/client-fabric -PmcVersion=1.21.4 clean build
```
