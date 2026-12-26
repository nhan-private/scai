# Báo cáo giấy phép

Ngày 2026-12-25, thêm nguồn ngày 2026-12-26. Đây là ghi chú kỹ thuật, không phải tư vấn pháp lý.

## Đang dùng

| Nguồn | Giấy phép | Xem ở đâu | Được dùng thế nào trong SCAI | Có trong APK | Có trong kho mã |
|---|---|---|---|---|---|
| Hướng dẫn Sony (S1, S2) | Bản quyền Sony | Trang của Sony | Đọc để biết thuật ngữ. Không chép câu, bảng hay hình | không | không |
| Chuỗi Android (A1) | Apache-2.0 | Tệp LICENSE của AOSP | Đọc, đếm tần suất. Nếu chép chuỗi thì phải kèm thông báo giấy phép; hiện không chép | không | không |
| CLDR 45 (C1) | Unicode-3.0 | `package.json` của gói | Ba quy tắc dấu câu, viết lại bằng lời | không | không |
| Apple HIG (H1) | Bản quyền Apple | Trang của Apple | Đọc nguyên tắc, viết lại bằng lời | không | không |
| hunspell-vi (N1) | GPL-2.0 | `package.json` của gói | Chạy khi phát triển. Không phân phối, vì GPL sẽ áp lên phần đi kèm | không | không |
| Underthesea (N2) | Apache-2.0 | Metadata của gói PyPI | Chỉ chạy thử | không | không |
| pyvi (N3) | MIT | Metadata của gói PyPI | Chỉ chạy thử | không | không |
| Hướng dẫn viết của Mozilla (M1) | CC BY 4.0 | `LICENSE.md` của kho mã | Đọc quy tắc, so với câu của app, viết lại bằng lời | không | không |
| Danh sách từ của Hồ Ngọc Đức (W1) | GPL | `LICENSE` của kho mã | Chạy khi phát triển. Không phân phối | không | không |
| Từ điển UVD (U1) | GPL-3.0 cho kho mã; nguồn lời giải nghĩa không rõ | `LICENSE` của kho mã | Tra từng từ. Không chép lời giải nghĩa | không | không |
| VnCoreNLP (V1) | GPL-3.0 | `LICENSE.md` của kho mã | Chỉ chạy thử | không | không |

Từ điển, quy tắc, ví dụ và bảng vần trong thư mục này do dự án tự viết. Một từ đơn lẻ hay cách gọi thông dụng không thuộc về ai; đoạn văn, định nghĩa và cả bộ dữ liệu thì có.

## Đã biết giấy phép, chọn không dùng

| Nguồn | Giấy phép | Vì sao không dùng |
|---|---|---|
| Bảy nguồn đã mở ngày 2026-12-26 | Ghi từng nguồn ở [phần 1b của danh mục](sources-registry.md#1b-đã-mở-chọn-không-dùng) | Không rõ quyền, cấm dùng thương mại, hoặc không giúp cho câu giao diện |

## Chưa biết giấy phép

Tất cả nguồn ở [phần 2 của danh mục](sources-registry.md#2-nguồn-chưa-mở-được). Trước khi dùng nguồn nào phải trả lời đủ:

1. Trang ghi giấy phép gì, ở địa chỉ nào? Không ghi thì coi như giữ toàn bộ bản quyền: chỉ tra cứu từng mục, không tải cả bộ.
2. Điều khoản có cấm tải tự động không?
3. Dữ liệu có thông tin cá nhân không? Có thì không lưu.
4. Có cần ghi nguồn trong app không?

## Mười nguyên tắc và cách giữ

| Nguyên tắc | Cách giữ |
|---|---|
| Không chép cả từ điển có bản quyền | Từ điển ở đây chỉ có thuật ngữ của SCAI, định nghĩa tự viết |
| Không thu thập trái điều khoản | Mỗi địa chỉ chỉ được hỏi một lần để xem có mở được không |
| Không vượt giới hạn truy cập | Trang bị chặn thì ghi lại, không đi đường vòng |
| Không dùng API chưa được phép | Không gọi API nào |
| Kiểm tra giấy phép từng bộ dữ liệu | Bảng ở trên |
| Ghi nguồn gốc | Cột *sources* trong từ điển |
| Tách dữ liệu mở và dữ liệu chỉ để tham khảo | Cột “Có trong APK”, “Có trong kho mã” |
| Không lưu thông tin cá nhân | Không tải ngữ liệu nào: các kho có bài báo, phụ đề chỉ đọc phần giới thiệu |
| Không đưa dữ liệu không rõ nguồn vào sản phẩm | Mã nguồn phải có trong danh mục thì mới ghi được vào từ điển (bài kiểm tra xem) |
| Loại bỏ được dữ liệu không đạt | Xem [README](README.md#bỏ-một-nguồn) |
