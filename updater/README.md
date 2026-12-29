# TouchSmpAutoUpdater v1.0.0

Plugin **tự động cập nhật độc lập — cài 1 lần dùng mãi mãi** cho hệ sinh thái server Paper/Spigot 1.21.4 (**không bao giờ tự cập nhật hay tự xóa chính mình**, và **không bao giờ đụng vào file config/data/secrets**).

## Vì sao tách riêng?
Trước đây tính năng cập nhật nằm bên trong `TouchSmpBotBridge` nên plugin không thể tự xóa file JAR cũ của chính nó và khó cập nhật đồng bộ cả `TouchSmpBedrockUI` + `.mcpack`. Giờ `TouchSmpAutoUpdater` đứng riêng bên ngoài để quản lý **tất cả plugin khác**:
- **`TouchSmpBotBridge`** (`server-v*`, `TouchSmpBotBridge-Server-*.jar`)
- **`TouchSmpBedrockUI`** (`ui-v*`, `TouchSmpBedrockUI-*.jar` + tự đồng bộ **`TouchSmpBedrockUI.mcpack`** vào `plugins/Geyser-Spigot/packs/`)
- Có thể **thêm plugin mới ngay trong `config.yml`** → `targets:` mà không cần build lại!

## Cơ chế an toàn
1. Chỉ gọi GitHub Releases API **1 lần duy nhất cho mỗi repo** mỗi chu kỳ (repo public không cần token).
2. Tải về thư mục tạm `plugins/TouchSmpAutoUpdater/staged/`, kiểm tra **kích thước**, **SHA-256 `digest`**, **cấu trúc ZIP + `plugin.yml` `name:`** (và `manifest.json` + `ui/server_form.json` với `.mcpack`).
3. Khi server tắt (`onDisable`), tự **xóa đúng file JAR cũ** và **chuyển file JAR mới đúng tên phiên bản** vào `plugins/` (không để trùng 2 bản cùng plugin!). Nếu hệ điều hành khóa file (ví dụ Windows), tự động fallback sang `plugins/update/<tên_cũ>`.
4. **Cấm tự cập nhật chính nó (`TouchSmpAutoUpdater`).**

## Lệnh quản trị (`/tsupdate`, quyền `touchsmp.updater` / OP / Console)
- `/tsupdate status` — xem bản đang chạy, mới nhất trên GitHub, bản chờ restart.
- `/tsupdate check` — kiểm tra bản mới (không tải).
- `/tsupdate download` — kiểm tra & tải sẵn + xác thực SHA-256.
- `/tsupdate apply` — kiểm tra số bản cập nhật đã sẵn sàng chờ restart.
- `/tsupdate reload` — tải lại `config.yml`, `secrets.yml`, `lang/`.
