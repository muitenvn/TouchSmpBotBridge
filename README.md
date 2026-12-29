# TouchSmpBotBridge — Hệ Sinh Thái 3 Bản Trong 1 Repo

Repo tổng hợp **3 sản phẩm độc lập**, tách biệt rõ thư mục, tag Release, tên file JAR và workflow CI để **Auto-Updater không bao giờ nhầm bản**.

| # | Sản phẩm | Thư mục | Chạy ở đâu | Tag Release | File bàn giao | Workflow CI |
|---|---|---|---|---|---|---|
| **1** | **Bot Controller (Server Plugin)** | `./` (gốc repo) | Paper/Spigot 1.21.4 (Bedrock Forms + Java Chest GUI) | `server-v*` *(hiện tại: `server-v4.4.0`)* | `TouchSmpBotBridge-Server-<ver>.jar` | [build-server.yml](.github/workflows/build-server.yml) |
| **2** | **Bedrock UI Builder (Server Plugin)** | [bedrock-ui/](bedrock-ui/) | Paper 1.21.4 + Geyser 2.13.0 + Floodgate 2.2.5 | `ui-v*` *(hiện tại: `ui-v1.0.3`)* | `TouchSmpBedrockUI-<ver>.jar` + `TouchSmpBedrockUI.mcpack` | [build-ui.yml](.github/workflows/build-ui.yml) |
| **3** | **Java Client Mod (Fabric)** | [client-fabric/](client-fabric/) | Minecraft Java 1.21.4 (PC / PojavLauncher) | `client-v*` *(dự kiến sau)* | `TouchSmpBotBridge-Client-Fabric-<ver>.jar` | *(thêm sau)* |

---

## 1. Bản điều khiển Bot trên Server (`server-v4.4.0`)
- Kết nối chuẩn **API v2** với **`muitenvn/b-tver`** (xem [BACKEND_CONTRACT.md](BACKEND_CONTRACT.md)).
- Đủ **74 lệnh** theo 5 nhóm (`config.yml` → `commands-map`: 21 Di chuyển, 18 Thu thập/Farm/Sinh tồn, 13 Túi đồ/Giao nhận, 7 Chiến đấu/Hỗ trợ, 15 Điều khiển/Giao tiếp/Hệ thống).
- Đủ **11 Kit / gói nhanh** trong `kits.yml` (`direct` / `drop`, tự gửi `!macdo`, Custom Give 1 chạm cho Bedrock có xác nhận 2 bước).
- **Whitelist tuyệt đối** (`whitelist-only: true`, chặn cả OP), chủ mặc định `Muitenvn` & `.Ngocmuiten`.
- **Zero-Loss Config Auto-Migration:** tự sao lưu file cũ vào `backups/` và chèn key mới còn thiếu — **không bao giờ ghi đè** `secrets.yml`, `data.yml` hay kit/farm đã sửa.
- **Server Auto-Updater an toàn (Repo Public):** chỉ lọc tag **`server-v*`** và **`TouchSmpBotBridge-Server-*.jar`**, kiểm SHA-256 + `plugin.yml`, tải sẵn vào `plugins/update/` và chờ lần restart sau (`/bot update [check|download|status]`).

## 2. Bản làm UI ngang/lưới cho Bedrock trên Server (`ui-v1.0.3` / pack `v1.0.4`)
- Chi tiết đầy đủ: [bedrock-ui/README.md](bedrock-ui/README.md).
- **KHÔNG dùng NegiLib** — tự xuất `.mcpack` chuẩn `format_version: 2` (`ui/server_form.json` + texture 9-slice siêu nhẹ `16 KB`, mặc định `pack.bind-mode: "static"` với panel pixel phẳng & `row_stack` `form_buttons` tương thích Bedrock 1.26.71).
- **Java Edition** giữ nguyên Chest GUI truyền thống; **Bedrock (MCPE)** chuyển `SimpleForm` có cờ ẩn sang lưới/ngang/xen kẽ tùy biến hoàn toàn bằng YAML (`menus/*.yml`).
- Menu mẫu **`menu_nhanh.yml`**: người thường (8 nút) thấy **`2 - 4 - 2`**, có quyền `touchsmp.bot` (9 nút) thấy **`2 - 4 - 3`** (hiện thêm nút `/bot`).
- Lệnh nóng: `/tsui reload`, `/tsui pack`, `/tsui open <menu> [player]`, `/tsui list`.

## 3. Bản điều khiển Bot trên Minecraft Java (Fabric — `client-fabric/`)
- Đã chừa sẵn thư mục [client-fabric/](client-fabric/) với tag riêng `client-v*` — sẽ triển khai sau mà không ảnh hưởng 2 bản Server.

## Build trên Termux + `proot-distro` Ubuntu (Java 17 bytecode)

```bash
proot-distro login ubuntu
# 1. Build Bot Controller Server Plugin
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge clean build
# 2. Build Bedrock UI Plugin
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge/bedrock-ui clean build
```
