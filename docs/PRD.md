# PRD — EReader

Plan đầy đủ: https://claude.ai/artifact/9gwLCrRBLZjvaZSvC8LdGp

## 1. Vấn đề cần giải quyết
Đọc mọi định dạng ebook hay gặp trong một app, không cần mạng, cuộn mượt, không nhảy trang.

## 2. Người dùng mục tiêu
Người Việt đọc sách trên điện thoại Android. Giao diện tiếng Việt.

## 3. Tính năng MVP
- Định dạng: EPUB, PDF, MOBI, PRC, AZW, AZW3, FB2, TXT, DOCX, CBZ, CBR, CB7. File ZIP, RAR, 7Z: chứa ảnh thì đọc như truyện, chứa sách thì mỗi cuốn bên trong là một sách trong thư viện. Không mở sách có DRM và KFX. Quét thư mục chỉ lấy TXT, DOCX khi bật công tắc ở màn Nhập sách.
- Thư viện: chọn từng file, quét thư mục (đều đọc tại chỗ, sách nằm nguyên chỗ cũ, không sao chép), lọc theo tác giả và tên.
- Bộ sưu tập: tự tạo, hoặc tự có từ thư mục con khi quét (tắt được).
- Đọc: lật trang (chạm hoặc vuốt; màn hình chia 9 ô, chọn việc cho từng ô trong Cài đặt; trang lật như giấy, chọn được tốc độ; trang truyện chọn được tỷ lệ ngang:dọc) hoặc cuộn, cắt viền trắng của truyện và PDF, đọc tiếp tập sau trong bộ sưu tập, đi tới trang, mục lục, bookmark, đổi font và bố cục, nhớ chỗ đọc, tìm trong sách. Khi đọc có tên chương ở đỉnh, số trang ở đáy; đọc toàn màn hình (truyện thì ẩn cả hai dòng này, trang phủ cả vùng camera); xoay ngang thì hai trang cạnh nhau, lật như sách.
- Dịch: chạm giữ để chọn chữ trong EPUB và nhóm Kindle, bấm Dịch, app mở Google Dịch với chữ đó (app Google Dịch, không có thì trang web trong trình duyệt). Không tải gói ngôn ngữ, không lưu từ. PDF và truyện tranh chưa chọn chữ được.
- Highlight: tô màu chữ trong EPUB và nhóm Kindle bằng 4 màu, đổi màu, xóa; xem lại trong từng sách hoặc gom mọi cuốn, lọc theo màu, chạm để mở đúng chỗ.
- Đọc thành tiếng cho EPUB và nhóm Kindle, dùng giọng offline của máy. Đọc tiếp khi tắt màn hình, điều khiển bằng thông báo media của Android; có cuộc gọi hoặc rút tai nghe thì tạm dừng. Tốc độ 70% đến 130%, mỗi nấc 5%. Từ lúc bấm Nghe tới lúc bấm Dừng đọc, trang sách không nhận chạm, vuốt, chọn chữ.
- Hẹn giờ tắt khi nghe: 15, 30, 45, 60 phút hoặc hết chương.
- Tự cuộn (kiểu cuộn) hoặc tự lật trang theo số giây (kiểu lật), chạm để dừng, chỉnh được tốc độ. Lật trang bằng phím âm lượng, bật trong màn Chạm và vuốt.
- Ánh sáng ấm để đọc đêm: bật trong menu khi đọc, kéo để chỉnh mức ấm từ 5% đến 100%, dùng chung cho mọi sách.
- Widget màn hình chính ba cỡ và menu khi giữ icon app: mở tiếp sách đang đọc, nghe tiếp, vào thư viện, tìm sách.
- Font của máy và font TTF, OTF tự thêm, bên cạnh font của sách và 4 font kèm app.
- Nhớ chỗ đọc: sách chữ theo đoạn, PDF và truyện theo trang và vị trí trong trang. Màn hình không tự tắt khi đang đọc, trừ khi 10 phút không chạm.
- Đánh dấu trang, tìm chữ trong sách (EPUB, nhóm Kindle, PDF có lớp chữ trên Android 15 trở lên), mục lục PDF.
- Tiến trình đọc: thời gian đọc hôm nay và trong tuần, số sách đã xong, chuỗi ngày đọc. Mỗi ngày đọc đủ mục tiêu (5 đến 60 phút, mặc định 30) có một dấu tích và được tính vào chuỗi; 5 phút không chạm màn hình thì ngừng tính giờ.
- Sao lưu ra một file và khôi phục: đánh dấu, highlight, chỗ đọc, thống kê, bộ sưu tập, thư mục quét, tên sách đã sửa, cài đặt chung và riêng từng cuốn. Khôi phục là gộp thêm, không xóa gì.
- Quyền đọc sách do người dùng chọn: chỉ vài thư mục, hoặc toàn bộ bộ nhớ. Đổi được ở màn Nhập sách.
- Mở sách từ app quản lý file: đọc tại chỗ nếu app có quyền đọc file đó, không thì sao chép vào app.

Giai đoạn 1 gồm: thư viện có bìa, bộ sưu tập, sửa tên và tác giả sách, trang giới thiệu khi mở sách chữ lần đầu, mở từng định dạng, cuộn liền chương, mục lục, đi tới trang có xem trước, nghe, và cài đặt chung hoặc riêng từng cuốn (font, cỡ, độ đậm, giãn ký tự, từ, dòng, đoạn, thụt đầu dòng, canh lề, 4 lề, nền).
Manga đóng gói dạng MOBI, AZW3, EPUB (mỗi trang một ảnh) được mở như truyện CBZ. Sách chữ không có trang thật nên số trang tính theo lượng chữ, không đổi khi đổi font.

## 4. User flows
1. Bấm Thêm sách, chọn file, sách hiện trong danh sách.
2. Bấm vào sách để đọc, cuộn liền từ chương này sang chương khác.
3. Bấm Nghe để đọc thành tiếng từ chỗ đang xem.
4. Chạm giữ một từ, kéo để chọn thêm, bấm Dịch để xem nghĩa ở Google Dịch, bấm quay lại để đọc tiếp.

## 5. Data model
Giai đoạn 1: mỗi sách một thư mục trong bộ nhớ riêng của app. Room từ giai đoạn 2.
Đánh dấu, nhật ký thời gian đọc: mỗi loại một file văn bản trong bộ nhớ riêng của app, mỗi dòng một mục.
Vị trí đọc lưu theo đoạn văn, không theo số trang.

## 6. UI screens
Ba theme cho cả app (Kẹo mềm, Đèn khuya, Khắc gỗ), mỗi theme có nền sáng và tối; màn đọc tối giản, có 6 màu nền trang chọn riêng. Trang chủ (chuỗi ngày, dấu tích trong tuần, số sách, 3 sách đang đọc) với menu bên phải; Thư viện (kệ bìa hoặc danh sách; tab Sách chữ, Truyện tranh); bộ sưu tập; thêm sách; màn đọc chữ (EPUB, nhóm Kindle); màn đọc trang ảnh (PDF, CBZ, CBR, manga); Cài đặt 3 tab. Khi đọc, chạm giữa màn hình mới hiện menu: mũi tên chương hoặc trang, và lưới nút (mục lục, tìm, đi tới trang, dấu trang, nghe, tự cuộn, nền tối, toàn màn hình, phải sang trái, cài đặt).

## 7. Monetization
Chưa có.

## 8. Acceptance criteria
- Đọc sách dùng được ở chế độ máy bay, app không có quyền Internet. Dịch là việc của Google Dịch, thường cần mạng.
- Mở được một file mẫu của mỗi định dạng.
- Cuộn qua ranh giới chương không nhảy vị trí, kể cả khi ảnh hoặc chương kế tải xong.
- Chạy nhanh, không crash, chiếm ít dung lượng và RAM.

## 9. Lỗi và edge cases
- Sách có DRM, KFX, file hỏng, file nén có mật khẩu: báo lỗi rõ, không dừng app.
- PDF có mật khẩu: Android 15 trở lên hỏi mật khẩu rồi mở, máy cũ hơn báo rõ là không mở được.
- Sách không có mục lục: báo rõ.
- Máy không có Google Dịch lẫn trình duyệt: báo trong màn đọc. Đoạn chọn quá dài được cắt ở từ cuối cùng còn vừa.
- Máy chưa có giọng tiếng Việt offline: mở phần cài giọng đọc của Android.
