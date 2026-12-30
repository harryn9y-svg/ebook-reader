# ebook-reader

App Android đọc ebook offline: EPUB, PDF, MOBI, PRC, AZW, AZW3, CBZ, CBR. Tạo từ `android-app-template`.
Toàn bộ build/test/release chạy trên GitHub Actions — không cần PC hay Android Studio.

Bối cảnh dự án: [PROJECT_CONTEXT.md](PROJECT_CONTEXT.md) · Quyết định: [DECISIONS.md](DECISIONS.md) · Quy tắc cho Claude: [CLAUDE.md](CLAUDE.md)

## Phiên bản (kiểm tra ngày 2026-12-17)

| Thành phần | Phiên bản | Ghi chú |
|---|---|---|
| Android Gradle Plugin | 9.5.3 | Bản stable mới nhất (9.6 còn preview). Built-in Kotlin. |
| Gradle | 9.8.2 | AGP 9.5 cần ≥ 9.6.0; KGP 2.5.0 hỗ trợ tới 9.8.x |
| Kotlin (KGP + Compose compiler) | 2.5.0 | |
| JDK | 17 (CI) | Tối thiểu của AGP 9.5 |
| compileSdk / targetSdk | 37.1 / 37 | Android 17 (Compose BOM cần compileSdk ≥ 37.1). Play yêu cầu target ≥ 36 từ 31/08/2026 |
| minSdk | 26 | |
| Compose BOM | 2026.12.00 | |

## Cấu trúc

```
app/                      # module duy nhất; thêm core/* khi thật sự cần
  src/main/.../ui/home    # ví dụ MVVM: HomeViewModel (StateFlow) + HomeScreen
  src/test                # unit test
  src/androidTest         # UI test (cần emulator, không chạy trong CI)
docs/PRD.md               # PRD mẫu, điền cho từng app
.github/workflows/ci.yml       # PR/push main: test, lint, build debug APK
.github/workflows/release.yml  # tag vX.Y.Z trên main: test, lint, signed AAB, upload Play (draft)
.github/workflows/generate-keystore.yml  # chạy tay 1 lần: tạo upload keystore vào Secrets
```

## Tải debug APK về điện thoại
1. Mở repo trên GitHub → tab **Actions** → chọn lần chạy **CI** mới nhất (dấu ✓ xanh).
2. Kéo xuống **Artifacts** → bấm **app-beta-apk** (file .zip).
3. Giải nén bằng trình quản lý file → mở file `.apk` → cho phép "Cài ứng dụng không rõ nguồn gốc" nếu được hỏi.

## Release (chỉ chủ dự án)
Release chạy khi tag `vX.Y.Z` được push **và tag nằm trên `main`**. Mặc định upload lên track **internal**, trạng thái **draft**: không ai nhận được bản cập nhật cho tới khi chủ dự án tự bấm phát hành trong Play Console.
Track `production` bị chặn trừ khi đặt biến `ALLOW_PRODUCTION_RELEASE=true`. (GitHub Free + repo private không có Rulesets/Environments, nên đây là cổng duyệt thay thế.)

### Bước 1 — Tạo upload keystore (một lần, trên điện thoại)
1. Tạo token: GitHub → ảnh đại diện → Settings → Developer settings → Personal access tokens → **Fine-grained tokens** → Generate new token.
   Repository access: *Only select repositories* → `android-app-template`. Permissions → Repository → **Secrets: Read and write**. Hết hạn: 1 ngày.
2. Repo → Settings → Secrets and variables → Actions → **New repository secret**:
   - `ANDROID_STORE_PASSWORD`: mật khẩu mạnh ≥ 12 ký tự, lưu vào trình quản lý mật khẩu.
   - `SECRETS_ADMIN_TOKEN`: token vừa tạo.
3. Tab Actions → **Generate upload keystore** → Run workflow.
4. Khi xong: tải artifact `upload-keystore-backup-encrypted` (đã mã hoá bằng mật khẩu ở bước 2) lưu vào Google Drive; xoá secret `SECRETS_ADMIN_TOKEN` và xoá token.

Workflow tự ghi `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Không ai (kể cả Claude) thấy key.

### Bước 2 — Play Console
- Secret `PLAY_SERVICE_ACCOUNT_JSON` (service account có quyền release cho app).
- Variable `ANDROID_PACKAGE_NAME` (bắt buộc), tuỳ chọn `PLAY_TRACK` (mặc định `internal`), `PLAY_RELEASE_STATUS` (mặc định `draft`).

Version: tag `v1.2.3` → versionName `1.2.3`, versionCode `1002003` (tăng dần theo tag).

## Tạo app mới từ template
1. Repo này → Settings → tick **Template repository** (một lần).
2. **Use this template** → **Create a new repository**.
3. Nhờ Claude: đổi `namespace`/`applicationId` thành `com.ann.<tên-app>`, tên app, điền `docs/PRD.md`.
