# CLAUDE.md — quy tắc cho Claude Code

## BẮT BUỘC trước mọi task
1. Đọc `PROJECT_CONTEXT.md` (bối cảnh, ràng buộc, chính sách release) và `DECISIONS.md` (quyết định đã chốt, ưu tiên hơn khi mâu thuẫn). Đọc lại mỗi khi bắt đầu task mới.
   Gặp điểm mâu thuẫn hoặc chưa rõ: hỏi chủ dự án trước khi triển khai.
2. Đọc `docs/PRD.md` của app trước khi code.
3. Phân tích yêu cầu và lập implementation plan trước khi triển khai.

## Người dùng
- Chủ dự án chỉ dùng điện thoại Android: không PC, không Android Studio.
- Không yêu cầu chạy lệnh trên máy cá nhân. Mọi thao tác qua GitHub UI / Claude Code Cloud / Play Console.
- Giao tiếp tiếng Việt, ngắn gọn; chia task nhỏ, nói rõ cần bấm gì ở đâu.
- Không báo thành công khi chưa xác minh (CI xanh, artifact tồn tại).

## Kỹ thuật
- Kotlin, Jetpack Compose, MVVM, Coroutines/Flow, StateFlow cho UI state.
- Không đặt business logic trong Composable: Composable chỉ nhận state + callback.
- Room khi cần DB local, DataStore khi cần preferences — chỉ thêm khi thật sự cần.
- Version tập trung ở `gradle/libs.versions.toml`. AGP 9 dùng built-in Kotlin: KHÔNG thêm plugin `org.jetbrains.kotlin.android`.
- Unit test cho business logic quan trọng (`app/src/test`). UI test (`app/src/androidTest`) khi có giá trị thực tế.
- Không thêm dependency không cần thiết. Không over-engineering. Không tự mở rộng phạm vi sản phẩm.

## Cấm
- Không commit secrets, keystore, API keys, service account JSON.
- Không tự ý đổi package name (`namespace`/`applicationId`, tiền tố `com.ann.*`) hoặc signing configuration.
- Không tự ý thay đổi kiến trúc.
- Không động vào repo `expense-tracker`, `android-app-01`.
- Không tạo hoặc push tag `v*.*.*`. Không tự phát hành production.
- Không sửa `release.yml` để nới lỏng bảo vệ (track mặc định `internal`, status `draft`).

## Quy trình thay đổi
1. Làm trên branch riêng.
2. Build + test trước khi tạo PR: `./gradlew testDebugUnitTest lintDebug assembleDebug`.
   Nếu môi trường cloud không tải được Android SDK/Google Maven, dùng CI trên PR làm bằng chứng và nói rõ điều đó.
3. Tạo PR theo `.github/pull_request_template.md`; chờ CI xanh rồi mới báo kết quả.
4. Debug APK nằm trong artifact `app-debug-apk` của lần chạy CI.
