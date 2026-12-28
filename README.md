# TouchSmpBotBridge — Server Plugin `v4.4.0`

Plugin chạy **trên Server** (**Paper/Spigot 1.21.4 + GeyserMC + Floodgate**), cung cấp giao diện điều khiển Bot đồng bộ cho cả **Bedrock/MCPE (Cumulus Forms cảm ứng 1 chạm)** và **Java Edition (Chest GUI 54 ô trên Server)**, kết nối chuẩn **API v2** với **`muitenvn/b-tver`**.

## Phân biệt rõ 2 sản phẩm trong cùng repo

| Sản phẩm | Chạy ở đâu | Tag Release | Tên file JAR | Workflow CI |
|---|---|---|---|---|
| **Server Plugin** *(bản hiện tại)* | Paper/Spigot 1.21.4 (phục vụ cả Bedrock Forms & Java Chest GUI) | `server-v*` (vd: `server-v4.4.0`) | `TouchSmpBotBridge-Server-<ver>.jar` | `.github/workflows/build-server.yml` |
| **Java Client Mod** *(dự kiến sau)* | Minecraft Java thật (Fabric 1.21.4) | `client-v*` (vd: `client-v1.0.0`) | `TouchSmpBotBridge-Client-Fabric-<ver>.jar` | Workflow riêng (tách biệt) |

---

## Điểm mới trong `server-v4.4.0`

### 1. Tự động gộp cấu hình không mất dữ liệu (Zero-Loss Config Auto-Migration)
- Thêm **`config-version`** vào `config.yml`, `kits.yml`, `secrets.yml`, `lang/vi.yml`, `lang/en.yml`.
- Mỗi khi nâng cấp bản mới:
  1. **Tự sao lưu** file cũ vào `plugins/TouchSmpBotBridge/backups/` (giữ 5 bản gần nhất cho mỗi file).
  2. **Tự chèn các key mới còn thiếu** và giữ nguyên 100% giá trị bạn đã tự sửa.
  3. **Không động vào** `secrets.yml` (`mod-api-key`), `data.yml` (allow/block/UUID/Bot đang chọn), và không hồi sinh kit/farm/preset bạn đã xóa.
  4. Nếu `secrets.yml` chưa có key mà `config.yml` cũ có `api.key`, tự chuyển sang `secrets.yml` an toàn.
- **Sửa lỗi dự phòng ngôn ngữ:** `lang/en.yml` giờ tự fallback về `en.yml` gốc trong `.jar` (thay vì `vi.yml`).

### 2. Server Auto-Updater an toàn (Repo Public — không cần token)
- Chạy **bất đồng bộ (Async)**, lọc **duy nhất** tag **`server-v*`** và asset **`TouchSmpBotBridge-Server-*.jar`** (không bao giờ đụng tới Java Client Mod `client-v*`).
- Kiểm tra **kích thước file**, **SHA-256 `digest`** từ GitHub Release, và kiểm tra cấu trúc ZIP/JAR có `plugin.yml` trước khi chuyển vào **`plugins/update/`**.
- **Không ép restart:** bản mới tự kích hoạt vào lần tắt/bật server tiếp theo.
- Lệnh quản lý: `/bot update` (kiểm tra & tự tải nếu `auto-download: true`), `/bot update download`, `/bot update status` (hỗ trợ cả Console).
- Tùy chọn tắt/bật trong `config.yml` → `auto-update:`.

### 3. Giữ nguyên toàn bộ tính năng `server-v4.3.0`
- Đủ **74 lệnh `b-tver`** theo 5 nhóm (`commands-map`: 21 Di chuyển, 18 Thu thập/Farm/Sinh tồn, 13 Túi đồ/Giao nhận, 7 Chiến đấu/Hỗ trợ, 15 Điều khiển/Giao tiếp/Hệ thống).
- Đủ **11 Kit / gói nhanh** trong `kits.yml` (`direct` / `drop`, tự gửi `!macdo`, Custom Give 1 chạm cho Bedrock có xác nhận 2 bước).
- **Whitelist tuyệt đối** (`whitelist-only: true`, chặn cả OP), chủ mặc định `Muitenvn` & `.Ngocmuiten`.

## Build (Termux + `proot-distro` Ubuntu & GitHub Actions)

```bash
proot-distro login ubuntu
/opt/gradle-8.11.1/bin/gradle -p /path/to/TouchSmpBotBridge clean build
```

- Bytecode: **Java 17** (`spigot-api:1.20.4-R0.1-SNAPSHOT`, `floodgate:api:2.2.3-SNAPSHOT`), chạy tốt trên Paper/Spigot **1.21.4 (Java 21)**.
- File xuất ra: **`build/libs/TouchSmpBotBridge-Server-4.4.0.jar`**.
