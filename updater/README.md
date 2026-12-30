# TouchSmpAutoUpdater v1.1.0

Plugin **tự động cập nhật độc lập** cho hệ sinh thái server Paper 1.21.4 (không bao giờ đụng vào file config/data/secrets cũ, tự merge mặc định mới khi nâng cấp):
- **`TouchSmpBotBridge`** (`server-v*`, `TouchSmpBotBridge-Server-*.jar`)
- **`TouchSmpBedrockUI`** (`ui-v*`, `TouchSmpBedrockUI-*.jar` + tự đồng bộ **`TouchSmpBedrockUI.mcpack`** vào `plugins/Geyser-Spigot/packs/`)
- **`TouchSmpOptimizer`** (`opt-v*`, `TouchSmpOptimizer-*.jar` — hỗ trợ **tải mới lần đầu** ngay cả khi chưa có file JAR trong `plugins/`)
- **Tự cập nhật chính nó an toàn (`self-update: true`)** theo tag `updater-v*`, asset `TouchSmpAutoUpdater-*.jar`
- Có thể **thêm plugin mới ngay trong `config.yml`** → `targets:` mà không cần build lại!

## Cơ chế an toàn (`v1.1.0`)
1. Chỉ gọi GitHub Releases API **1 lần/repo/chu kỳ** (`per_page=100` để không sót tag của sản phẩm nào trong monorepo).
2. Xác thực **kích thước**, **SHA-256 `digest`**, **cấu trúc ZIP + `plugin.yml` `name:`** (và `manifest.json` + `ui/server_form.json` với `.mcpack`).
3. **Self-Update chuẩn Paper:** đọc phiên bản thật từ **`plugin.yml` (`getPluginMeta().getVersion()`)**, không dựa vào tên file `.jar`. Khi có bản mới, chép vào **`plugins/update/<đúng-tên-file-đang-chạy>`** để Paper thay thế nguyên tử khi restart — **KHÔNG bao giờ tự xóa JAR của chính nó trong `onDisable()`**.
4. **Cài mới lần đầu (`auto-install-missing: true`):** nếu một target trong `config.yml` (như `TouchSmpOptimizer`) chưa có trong `plugins/`, `/tsupdate download` (hoặc auto-download) sẽ tải mới và cài vào `plugins/` lúc restart.
5. **Migration `config.yml` an toàn:** khi khởi động hoặc `/tsupdate reload`, tự merge các khóa mới (`self-update`, `auto-install-missing`) và target mặc định còn thiếu (`TouchSmpOptimizer`) mà **không ghi đè thiết lập cũ**.

## Lệnh quản trị (`/tsupdate`, quyền `touchsmp.updater` / OP / Console)
- `/tsupdate status` — xem bản đang chạy (kèm `TouchSmpAutoUpdater (self)`), mới nhất trên GitHub, bản chờ restart.
- `/tsupdate check` — kiểm tra bản mới (không tải).
- `/tsupdate download` — kiểm tra & tải sẵn (kể cả cài mới target chưa có) + xác thực SHA-256.
- `/tsupdate apply` — kiểm tra số bản cập nhật đã sẵn sàng chờ restart.
- `/tsupdate reload` — tải lại & merge `config.yml`, `secrets.yml`, `lang/`.
