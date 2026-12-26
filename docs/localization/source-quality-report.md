# Báo cáo chất lượng nguồn

Ngày 2026-12-25, thêm nguồn ngày 2026-12-26. Chỉ đánh giá những gì đã đọc hoặc đã chạy. 43 địa chỉ chưa mở được nằm ở [danh mục nguồn](sources-registry.md#2-nguồn-chưa-mở-được)
và không có điểm nào ở đây.

## Cách đánh giá

Mỗi nguồn được hỏi bốn câu: ai biên soạn, có dùng nhất quán không, có đúng lĩnh vực máy ảnh hoặc điện thoại không, người dùng SCAI có gặp cách nói đó không.
Nguồn cộng đồng không được xếp ngang tài liệu có đơn vị chịu trách nhiệm.

| Nguồn | Người chịu trách nhiệm | Nhất quán | Đúng lĩnh vực | Dùng làm |
|---|---|---|---|---|
| Hướng dẫn FR7 (S1) | Sony | Khá: “khu vực lấy nét” 37 lần, “vùng lấy nét” 4 lần | Máy quay Sony | Thuật ngữ |
| Hướng dẫn Xperia (S2) | Sony | Khá | Chụp ảnh trên điện thoại Sony | Thuật ngữ |
| Chuỗi Android 16 (A1) | Google | Khá: “xóa” 65, “xoá” 8 | Điện thoại | Từ ngữ giao diện |
| CLDR 45 (C1) | Unicode | Cao | Định dạng số, ngoặc kép, danh sách | Quy tắc dấu câu |
| Apple HIG (H1) | Apple | Cao | Nguyên tắc viết giao diện, tiếng Anh | Nguyên tắc chung |
| hunspell-vi (N1) | Cộng đồng | Cao, nhưng chỉ một kiểu đặt dấu | Chính tả chung | Đối chiếu khi phát triển |
| Hướng dẫn viết của Mozilla (M1) | Mozilla, nhóm dịch tiếng Việt | Khá: thuật ngữ cũ, vài mục còn đang bàn | Viết giao diện, tiếng Việt | So quy tắc |
| Danh sách từ của Hồ Ngọc Đức (W1) | Một nhà nghiên cứu, cộng đồng dùng nhiều năm | Cao | Từ chung | Đối chiếu khi phát triển |
| Từ điển UVD (U1) | Underthesea; không ghi nguồn lời giải nghĩa | Khá | Từ chung | Tra từng từ |

## Các nguồn nói khác nhau ở đâu

| Khái niệm | Sony FR7 | Sony Xperia | Android | SCAI chọn |
|---|---|---|---|---|
| focus area | khu vực lấy nét (37), vùng lấy nét (4) | khu vực (2), vùng (2) | – | vùng lấy nét, vì ô hẹp |
| zoom | thu phóng (221) | thu phóng (4), phóng to (6) | phóng to (4), thu phóng (3) | zoom cho ống kính; phóng to cho hình |
| record | ghi hình (38), ghi video (14), quay video (10) | quay video (11), ghi hình (4) | quay video (7) | ghi hình cho nút, quay video cho chế độ |
| tracking | theo dõi (204) | theo dõi (8) | theo dõi (23, nghĩa khác) | bám nét |
| file | tệp (155) | tập tin (6), tệp (4) | tệp (39) | tệp |
| device | camera (651) | camera (21), máy ảnh (12) | máy ảnh (13), camera (8) | máy ảnh |

Số trong ngoặc là số lần xuất hiện trong bản văn đã tải, đếm bằng chương trình, không phân biệt chữ hoa.

## So với hướng dẫn của Mozilla

So ngày 2026-12-26 với 1.365 câu trong `Vi.kt`, đếm bằng chương trình rồi đọc lại từng chỗ trúng.

| Mozilla khuyên | Trong SCAI |
|---|---|
| Ngắn nhưng không cụt | Giống |
| Thận trọng khi dùng số nhiều: “Settings” không phải “Các thiết lập” | Giống. “Những” có trong 6 câu, đều để chỉ rõ một nhóm; “Các” đứng đầu một câu: “Các dòng máy Sony” |
| Câu bị động tiếng Anh đổi thành chủ động | Giống. Không có câu “được/bị … bởi” |
| Dấu câu sát chữ trước, sau dấu có một dấu cách | Giống |
| Dấu ba chấm là một ký tự (…) | Giống. Không có chỗ nào viết ba dấu chấm |
| Không Viết Hoa Kiểu Tiếng Anh | Giống. Chỉ viết hoa tên mục khi nhắc tới mục đó: “Mở Thư viện” |
| cancel: hủy; OK: OK; tap: chạm; home screen: màn hình chính | Giống. “Chạm” dùng cho hình, “nhấn” dùng cho nút |
| Settings: Thiết lập | Khác: “Cài đặt”, theo Android, vì người dùng thấy chữ đó hằng ngày trên điện thoại |
| Please: Vui lòng | Khác: bỏ hẳn, nói thẳng việc cần làm |
| done: hoàn tất, “lịch sự hơn ‘xong’” | Khác: “Xong” trên nút, vì ngắn và SCAI nói giọng đời thường |

## Từ có trong từ điển không

Chạy ngày 2026-12-26 với danh sách W1 (72.480 từ và cụm từ): 1.365 câu của app không có tiếng Việt nào nằm ngoài danh sách. Phần còn lại là tên riêng (Sony,
Android), tên menu trên máy ảnh và thuật ngữ giữ tiếng Anh. Cũng không có tiếng nào chỉ sống trong từ ghép (như “truy” trong “truy cập”) mà đứng lẻ.

## Công cụ xử lý ngôn ngữ

Câu hỏi: công cụ tách từ có giúp tìm lỗi trong câu giao diện không?

**Cách thử.** 30 câu lấy từ app, tách từ bằng tay, rồi so với kết quả của công cụ. Mẫu nhỏ và do chính dự án tách, nên con số chỉ dùng để quyết định cho SCAI,
không phải để xếp hạng công cụ.

| Công cụ | F1 tách từ | Câu đúng hoàn toàn | Hay sai ở |
|---|---|---|---|
| pyvi 0.1.1 | 0,886 | 21/30 | lấy nét, hẹn giờ, màn trập, phơi sáng |
| VnCoreNLP 1.2 | 0,856 | 18/30 | lấy nét, thẻ nhớ, hẹn giờ, màn trập, phơi sáng |
| Underthesea 9.6.0 | 0,835 | 16/30 | lấy nét, thẻ nhớ, khẩu độ, cân bằng, hẹn giờ |

**Kết luận: không dùng trong app, cũng không đưa vào bước kiểm tra tự động.** Cả ba sai đúng ở thuật ngữ nhiếp ảnh, là chỗ cần chính xác nhất, nên sẽ báo nhầm nhiều.
Chúng cần Python và khoảng 320 MB gói đi kèm (VnCoreNLP: 28 MB, giấy phép GPL), trong khi kiểm tra bằng từ điển và quy tắc ghép vần chạy ngay trong bộ kiểm thử có sẵn, khoảng một giây.

| Công cụ khác | Tình trạng | Quyết định |
|---|---|---|
| Vietnamese WordNet | Trang không mở được; kho mã đăng lại không có giấy phép | Chưa thử. Có thể hữu ích khi cần nhóm từ gần nghĩa |
| Universal Dependencies (VTB) | Mở được, CC BY-SA 4.0 | Không dùng. Là dữ liệu huấn luyện, không giúp trực tiếp cho câu giao diện |
| Mô hình tiếng Việt trên Hugging Face | Không mở được | Chưa thử. Mô hình ngôn ngữ có thể gợi ý câu tự nhiên hơn, nhưng người vẫn phải duyệt |
| Sketch Engine | Không mở được | Chưa thử. Hữu ích để xem từ nào hay đi với nhau, nếu có tài khoản |

## Điều chưa biết

- Chưa có người Việt nào ngoài chủ dự án đọc thử các câu này khi đang cầm máy.
- Thuật ngữ máy ảnh Alpha và FX30 bằng tiếng Việt chưa có tài liệu chính thức nào của Sony để đối chiếu; FR7 và Xperia là gần nhất.
