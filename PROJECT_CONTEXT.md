PROJECT CONTEXT — ANDROID MICRO-APPS FACTORY
1. Mục tiêu dự án
Tôi muốn xây dựng một portfolio gồm nhiều ứng dụng Android nhỏ, giải quyết những bất tiện thực tế trong cuộc sống hằng ngày.
Ví dụ:

* Ứng dụng quản lý chi tiêu.
* Ứng dụng đọc ebook.
* Mini-games.
* Các tiện ích nhỏ giải quyết một vấn đề cụ thể.

Mục tiêu:

* Phát triển nhiều ứng dụng độc lập.
* Phát hành trên Google Play.
* Kiếm tiền từ quảng cáo và/hoặc In-App Purchases.
* Tái sử dụng nền tảng kỹ thuật để giảm thời gian phát triển mỗi ứng dụng.
* Tự động hóa tối đa quy trình coding, testing, build và release.

2. Điều kiện làm việc
Đây là những ràng buộc quan trọng, không được bỏ qua:

* Tôi chỉ sử dụng điện thoại Android.
* Không có PC/laptop.
* Không sử dụng Android Studio hay IDE cài trên máy.
* Sử dụng Claude Code Cloud để phát triển phần mềm.
* Sử dụng GitHub để quản lý source code.
* Sử dụng GitHub Actions để build, test và release.
* Các thao tác quản lý dự án cần thực hiện được qua trình duyệt hoặc ứng dụng trên điện thoại.

Không đề xuất quy trình bắt buộc phải mở Android Studio hoặc chạy lệnh trên máy tính cá nhân.
3. Công nghệ đã lựa chọn

* Native Android.
* Kotlin.
* Jetpack Compose.
* MVVM.
* Kotlin Coroutines và Flow.
* Room khi cần database local.
* DataStore khi cần lưu preferences.
* Gradle Kotlin DSL.
* GitHub Actions.
* Google Play Console.

Ưu tiên kiến trúc đơn giản, dễ bảo trì, không over-engineering.
4. Chiến lược GitHub
Mỗi ứng dụng là một repository riêng.
Các repository nền tảng dự kiến:
android-app-template
Repository template dùng để tạo ứng dụng mới.
app-ideas hoặc app-factory-docs
Lưu ý tưởng, PRD, tài liệu và kế hoạch phát triển ứng dụng.
Các repository ứng dụng
Mỗi ứng dụng có repository riêng được tạo từ template.
Ví dụ:

* expense-tracker
* ebook-reader
* mini-game-01

Không gộp tất cả ứng dụng vào một repository monorepo.
5. Cấu trúc Android template dự kiến

```
android-app-template/
├── .github/
│   ├── workflows/
│   │   ├── ci.yml
│   │   └── release.yml
│   └── pull_request_template.md
├── app/
│   └── src/
│       ├── main/
│       ├── test/
│       └── androidTest/
├── core/
│   ├── common/
│   ├── ui/
│   ├── database/
│   └── analytics/
├── gradle/
│   └── wrapper/
├── CLAUDE.md
├── README.md
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
└── gradlew
```

Lưu ý:

* Phải commit đầy đủ Gradle Wrapper.
* Không bắt buộc phải giữ tất cả module `core` nếu ứng dụng chưa cần.
* Không tích hợp AdMob hoặc Billing thành dependency bắt buộc của template ban đầu.
* Giữ nền tảng nhỏ gọn, chỉ bổ sung tính năng khi có nhu cầu thực tế.

6. Quy tắc phát triển trong CLAUDE.md
Mỗi repository cần có `CLAUDE.md` chứa quy tắc dành cho Claude Code.
Các nguyên tắc:

* Đọc PRD trước khi code.
* Phân tích yêu cầu và lập implementation plan trước khi triển khai.
* Dùng Kotlin và Jetpack Compose.
* Dùng MVVM, tách UI khỏi business logic.
* Dùng StateFlow/Flow cho state và data streams phù hợp.
* Không đưa business logic vào Composable.
* Viết unit test cho business logic quan trọng.
* Viết UI test khi có giá trị thực tế.
* Không thêm dependency không cần thiết.
* Không tự ý mở rộng phạm vi sản phẩm.
* Không commit secrets, keystore hoặc API keys.
* Không tự ý thay đổi package name.
* Không tự ý thay đổi signing configuration.
* Không tự ý phát hành production.
* Mọi thay đổi cần build và test trước khi tạo PR.

Mỗi app cần có:
`docs/PRD.md`
PRD phải mô tả:

* Vấn đề cần giải quyết.
* Người dùng mục tiêu.
* Các tính năng MVP.
* User flows.
* Data model.
* UI screens.
* Monetization nếu có.
* Acceptance criteria.
* Các trường hợp lỗi và edge cases.

7. CI workflow
File:
`.github/workflows/ci.yml`
Trigger:

* Pull request vào main.
* Push vào main.
* Workflow dispatch.

Các bước:

1. Checkout source.
2. Setup JDK 17.
3. Setup Gradle.
4. Validate Gradle Wrapper.
5. Chạy unit tests.
6. Chạy lint.
7. Build debug APK.
8. Upload APK và test reports thành GitHub Actions artifacts.

Các lệnh build dự kiến:

```
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Giả định ban đầu module là `app`, variant là `debug`. Điều chỉnh nếu cấu trúc thực tế khác.
8. Release workflow
File:
`.github/workflows/release.yml`
Trigger:

* Push tag theo format `v*.*.*`.

Quy trình:

1. Checkout source.
2. Setup JDK và Gradle.
3. Chạy lại unit tests.
4. Chạy lint.
5. Giải mã Android keystore từ GitHub Secrets.
6. Build signed Android App Bundle.
7. Upload AAB lên Google Play Console thông qua Google Play Developer API.

Các thông tin bí mật lưu trong GitHub Secrets:

* `ANDROID_KEYSTORE_BASE64`
* `ANDROID_STORE_PASSWORD`
* `ANDROID_KEY_ALIAS`
* `ANDROID_KEY_PASSWORD`
* `PLAY_SERVICE_ACCOUNT_JSON`

GitHub Repository Variable:

* `ANDROID_PACKAGE_NAME`

Release artifact dự kiến:
`app/build/outputs/bundle/release/app-release.aab`
Google Play track dự kiến: `production`.
Có thể sử dụng action `r0adkll/upload-google-play@v1`, nhưng phải kiểm tra phiên bản, schema và khả năng tương thích hiện tại trước khi triển khai.
9. Chính sách bảo vệ release
Mục tiêu là tự động hóa tối đa nhưng không được để Claude tự ý phát hành production.
Quy tắc:

* Claude có thể code, test, tạo branch và pull request.
* Claude không được giữ hoặc truy cập private signing key.
* Claude không được tự ý tạo release tag.
* Chỉ tài khoản quản trị được phép tạo tag `v*.*.*`.
* Bảo vệ tag namespace bằng GitHub Rulesets.
* Release workflow chỉ chạy khi tag hợp lệ được tạo.
* Workflow phải test lại trước khi upload.
* Version code phải tăng liên tục, không được tái sử dụng.
* Version name phải khớp release tag.

Ví dụ:

* Tag: `v1.0.0`
* Version name: `1.0.0`

Không được tự động phát hành khi CI thất bại.
10. Google Play và signing

* Keystore phải được bảo quản an toàn.
* Không commit keystore lên GitHub.
* Không đưa private signing key cho Claude.
* Signing secrets chỉ được GitHub Actions sử dụng.
* Cần cấu hình Google Play service account với quyền phù hợp.
* Phải kiểm tra yêu cầu hiện hành của Google Play về target SDK, testing và quyền phát hành production.

Không giả định rằng có thể bỏ qua các yêu cầu xét duyệt hoặc testing của Google Play.
Đặc biệt, tài khoản developer cá nhân mới có thể phải hoàn thành yêu cầu closed testing trước khi được cấp quyền production. Phải kiểm tra điều kiện thực tế trong Play Console.
11. Quy trình làm việc cho mỗi ứng dụng

1. Tôi đưa ý tưởng cho Claude.
2. Claude phân tích ý tưởng.
3. Claude tạo PRD và implementation plan.
4. Tôi review và xác nhận phạm vi MVP.
5. Claude triển khai trên branch riêng.
6. Claude chạy test và build.
7. Claude tạo pull request.
8. GitHub Actions chạy CI.
9. Tôi tải debug APK artifact về điện thoại Android.
10. Tôi cài đặt và kiểm tra UX thực tế.
11. Claude sửa lỗi nếu cần.
12. Khi sẵn sàng, tôi xác nhận release.
13. Tài khoản quản trị tạo release tag.
14. GitHub Actions build signed AAB và upload lên Google Play.

Không được bỏ qua bước kiểm thử APK trên điện thoại trước khi phát hành.
12. Chiến lược triển khai theo giai đoạn
Không xây dựng một hệ thống factory quá phức tạp ngay từ đầu.
Giai đoạn 1 — Foundation

* Tạo GitHub Organization.
* Tạo repository `android-app-template`.
* Kết nối Claude Code Cloud.
* Bootstrap Android project.
* Cấu hình Gradle Wrapper.
* Cấu hình CLAUDE.md.
* Cấu hình CI.
* Cấu hình release workflow.
* Build được debug APK.

Giai đoạn 2 — Kiểm chứng

* Tải APK về điện thoại.
* Cài đặt và kiểm thử.
* Hoàn thiện signing.
* Cấu hình Google Play Console.
* Thực hiện internal testing.
* Kiểm chứng quy trình upload AAB.

Giai đoạn 3 — Tái sử dụng

* Tạo ứng dụng thứ hai từ template.
* Kiểm tra khả năng tái sử dụng.
* Điều chỉnh template dựa trên vấn đề thực tế.

Giai đoạn 4 — Mở rộng

* Xây dựng thư viện UI dùng chung nếu có nhu cầu.
* Tích hợp AdMob khi ứng dụng phù hợp.
* Tích hợp Billing khi có nhu cầu IAP.
* Tự động hóa thêm các tác vụ lặp lại.
* Phát triển portfolio nhiều ứng dụng.

Không xây dashboard, hệ thống quản lý hàng loạt app hoặc automation phức tạp trước khi template đầu tiên hoạt động ổn định.
13. Nguyên tắc phối hợp với tôi
Tôi không phải developer làm việc trên máy tính cá nhân. Tôi cần Claude tối ưu quy trình để có thể điều khiển qua điện thoại.
Khi thực hiện công việc:

* Chia thành các task nhỏ, có thứ tự.
* Giải thích rõ tôi cần thao tác gì trên GitHub hoặc Google Play Console.
* Không yêu cầu tôi chạy lệnh trên máy tính cá nhân.
* Ưu tiên thao tác qua GitHub UI và Claude Code Cloud.
* Nếu cần thông tin hoặc quyền truy cập từ tôi, hỏi cụ thể.
* Không giả định đã tạo repository, cấu hình secret hoặc kết nối tài khoản nếu chưa thực sự thực hiện.
* Không báo thành công nếu chưa xác minh kết quả.

14. Nhiệm vụ hiện tại
Bắt đầu từ repository `android-app-template`.
Mục tiêu trước mắt:

1. Kiểm tra các yêu cầu và thiết kế tổng thể.
2. Tạo Android template tối thiểu nhưng có thể build.
3. Tạo `CLAUDE.md`.
4. Tạo cấu trúc thư mục.
5. Cấu hình CI workflow.
6. Chuẩn bị release workflow nhưng không tự phát hành production.
7. Kiểm tra Gradle Wrapper, build, lint và test.
8. Tạo pull request để tôi review.

Trước khi triển khai, hãy kiểm tra tính tương thích giữa Kotlin, Android Gradle Plugin, Gradle, JDK và Android SDK. Không sử dụng các phiên bản cũ chỉ vì chúng xuất hiện trong tài liệu ví dụ.
Ưu tiên số một: tạo được một template thực sự build thành công và cài đặt được trên điện thoại Android. Không over-engineering.
