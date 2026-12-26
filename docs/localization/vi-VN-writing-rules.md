# Quy tắc viết câu trong app

Quy tắc ngắn, dùng khi viết hoặc sửa một câu. Giọng văn và lý do nằm ở [style guide](vi-VN-style-guide.md); từng thuật ngữ nằm ở
[từ điển](vi-VN-glossary.md). Các bảng dưới đây được `VietnameseTextTest` đọc trực tiếp, nên sửa bảng là sửa luôn bài kiểm tra.

## Viết loại câu nào thì theo mẫu đó

| Loại | Cách viết | Viết | Không viết |
|---|---|---|---|
| Nút | Động từ, 1–3 tiếng, nói đúng việc sẽ xảy ra | Xóa tệp | Xác nhận; Đồng ý |
| Nút hủy | Nói rõ khi có thể nhầm | Giữ lại | Không |
| Tiêu đề màn hình | Danh từ ngắn | Thư viện | Quản lý thư viện |
| Trạng thái đang chạy | “Đang …”, kết thúc bằng “…” | Đang chép 3 tệp | Tiến trình sao chép đang được thực hiện |
| Làm xong | “Đã …” | Đã lưu 3 tệp vào thư viện ảnh | Lưu thành công |
| Lỗi | Chuyện gì xảy ra. Làm gì tiếp theo. | Cáp USB đã bị rút hoặc máy ảnh đã tắt. Cắm lại cáp hoặc bật máy ảnh để tiếp tục. | Lỗi kết nối! |
| Lỗi chưa chắc | “Chưa …” thay cho “không thể …” | Chưa đọc được thẻ nhớ | Không thể truy xuất dữ liệu |
| Màn hình trống | “Chưa có …”, rồi cách bắt đầu | Chưa có ảnh hoặc video | Không có dữ liệu |
| Hỏi trước khi xóa | Câu hỏi ngắn, hậu quả, tên hành động | Xóa 3 tệp khỏi thẻ nhớ? | Bạn có chắc chắn muốn tiếp tục? |
| Giới hạn | Nói thẳng ai không cho và còn cách nào | Kết nối Wi-Fi này không gửi được tệp RAW. | Tính năng hiện không khả dụng |
| Chưa kiểm chứng | “Chưa thử trên máy ảnh thật.” | | Có thể không tương thích |

## Từ cần tránh

Từ sáo, từ hành chính và cách dịch từng chữ hay gặp trong tiếng Việt do máy viết. Không thay máy móc: đọc cả câu rồi viết lại.

| từ cần tránh | nên viết | lý do |
|---|---|---|
| vui lòng | thẳng động tác: “Cắm lại cáp” | Dịch từ “please”, câu dài mà không lịch sự hơn |
| xin lỗi | chuyện gì xảy ra và cách sửa | App không cần xin lỗi, người dùng cần cách sửa |
| rất tiếc | chuyện gì xảy ra và cách sửa | Dịch từ “sorry” |
| thành công | “Đã …” | “Đã lưu” là đủ |
| thất bại | “chưa … được” | Nặng nề, không nói phải làm gì |
| khả dụng | “có”, “dùng được”, “còn trống” | Dịch từ “available” |
| người dùng | “bạn” | Đang nói với chính người đó |
| quý khách | “bạn” | Giọng quảng cáo |
| chúng tôi | “SCAI” hoặc bỏ chủ ngữ | App không phải một nhóm người |
| hệ thống | tên thật: SCAI, Android, máy ảnh | Mơ hồ, đổ lỗi cho thứ vô hình |
| tiến hành | động từ chính | Từ đệm hành chính |
| thực thi | “làm”, “chạy” | Dịch từ “execute” |
| khởi tạo | “tạo”, “chuẩn bị” | Dịch từ “initialize” |
| truy xuất | “đọc”, “lấy” | Dịch từ “retrieve” |
| truy cập | “mở”, “vào”, “xem” | Dịch từ “access” |
| xử lý | việc cụ thể: “đang chép”, “đang đọc” | Không cho biết đang làm gì |
| tối ưu | điều thật sự khác: “nhẹ hơn”, “nhanh hơn” | Từ quảng cáo |
| một cách | tính từ hoặc trạng từ ngắn | “một cách nhanh chóng” = “nhanh” |
| sự | động từ | Danh từ hóa kiểu tiếng Anh |
| quá trình | động từ | “trong quá trình chép” = “khi đang chép” |
| tiến trình | “đang …” | Từ kỹ thuật |
| bởi | câu chủ động | “được xác nhận bởi máy ảnh” = “máy ảnh xác nhận” |
| nhằm | “để” | Văn hành chính |
| hiện tại đang | “đang” | Lặp nghĩa |
| đồng bộ hóa | “cập nhật”, “chép” | Dịch từ “synchronize” |
| phiên làm việc | “lần kết nối”, “lần chạy” | Dịch từ “session” |
| tính năng này | tên việc: “chụp từ xa” | Mơ hồ |
| kĩ thuật | kỹ thuật | Chính tả của dự án: y sau k, l, m, t khi đứng cuối tiếng Hán Việt |
| tỉ lệ | tỷ lệ | Chính tả của dự án |
| kích hoạt | bật | |
| bấm vào đây | tên nút | Không nói được nút dẫn tới đâu |

## Dấu câu và số

| Mã | Quy tắc | Đúng | Sai |
|---|---|---|---|
| DAU-CACH | Dấu câu dính vào chữ trước, cách chữ sau | Đã lưu, đã kiểm tra | Đã lưu , đã kiểm tra |
| BA-CHAM | Một ký tự “…”, không phải ba dấu chấm | Đang tìm… | Đang tìm... |
| NGOAC-KEP | Ngoặc kép cong, theo CLDR | “Bản nhỏ” | "Bản nhỏ" |
| PHAN-TRAM | Viết liền, theo CLDR | 18% | 18 % |
| CHAM-THAN | Không dùng dấu chấm than | Đã lưu | Đã lưu! |
| PHAY-VA | Không đặt dấu phẩy trước “và”, “hoặc” ở cuối danh sách | ảnh, video và LUT | ảnh, video, và LUT |
| DAU-CUOI | Câu trọn vẹn có dấu chấm; nhãn, nút, tiêu đề thì không | | |
| VIET-HOA | Chỉ viết hoa chữ đầu câu, tên riêng và tên nút, màn hình | Mở Thư viện | Mở Thư Viện Ảnh |
| CAU-DAI | Mỗi câu tối đa 38 tiếng; dài hơn thì tách | | |
| UNICODE | Chữ có dấu ở dạng dựng sẵn (NFC) để tìm kiếm và hiển thị đúng | | |

Số có phần thập phân viết theo tiếng Việt với những gì app tự tính (1,2 GB). Giá trị của máy ảnh giữ nguyên như trên máy (F2.8, 23.976 fps).

## Chính tả và thuật ngữ

| Mã | Kiểm tra |
|---|---|
| CHINH-TA | Mỗi tiếng phải ghép đúng âm đầu, vần và thanh ([chi tiết](vi-VN-spelling.md)), hoặc nằm trong danh sách giữ nguyên tiếng Anh |
| KIEU-DAU | Đặt dấu thanh kiểu quen thuộc: hòa, khỏe, thủy |
| THUAT-NGU | Có thuật ngữ trong câu tiếng Anh thì câu tiếng Việt dùng đúng cách gọi trong từ điển |
| TU-TRANH | Không dùng từ ở cột *avoid* của từ điển và bảng “Từ cần tránh” ở trên |

## Câu được chấp nhận dù trái quy tắc

Chỉ thêm khi đã đọc lại và thấy câu đúng là hay hơn. Ghi rõ lý do và ngày.

| câu được chấp nhận | quy tắc | lý do | ngày |
|---|---|---|---|
| Tên không được có các ký tự / \ : * ? " < > \| | DAU-CACH | Liệt kê ký tự | 2026-12-25 |
| Loại ảnh gửi về | THUAT-NGU | “PC save” là tên Sony đặt cho việc gửi ảnh về máy tính, ở đây là điện thoại | 2026-12-25 |
| Kích thước ảnh gửi về | THUAT-NGU | Như trên | 2026-12-25 |
| Chỉ trong SCAI | THUAT-NGU | Dịch câu cũ “SCAI library (private)” theo tên mới của nơi lưu | 2026-12-25 |
| Nét đặt sẵn | THUAT-NGU | “Preset focus” là một chế độ lấy nét, không phải bộ thông số | 2026-12-25 |
