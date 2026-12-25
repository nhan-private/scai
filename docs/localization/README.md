# Tiếng Việt trong SCAI

Bộ tài liệu và bài kiểm tra giữ cho mọi câu tiếng Việt trong app tự nhiên, thống nhất và đúng chính tả. Người viết đọc tài liệu; máy kiểm tra phần máy kiểm tra được.

## Bắt đầu từ đâu

| Cần | Mở |
|---|---|
| Viết một câu mới | [Quy tắc viết câu](vi-VN-writing-rules.md), rồi [ví dụ](vi-VN-examples.md) |
| Biết gọi một thứ là gì | [Từ điển thuật ngữ](vi-VN-glossary.md) |
| Hiểu giọng văn | [Phong cách](vi-VN-style-guide.md) |
| Phân vân giữa hai từ | [Từ gần nghĩa](vi-VN-synonyms.md), [cặp đối nhau](vi-VN-antonyms.md), [từ Hán Việt](vi-VN-han-viet.md) |
| Biết vì sao chọn từ đó | [Thuật ngữ](vi-VN-terminology.md) |
| Sửa lỗi câu | [Ngữ pháp](vi-VN-grammar.md), [chính tả](vi-VN-spelling.md) |
| Dùng thành ngữ | [Đọc trước đã](vi-VN-idioms-proverbs.md) |
| Xem nguồn | [Danh mục](sources-registry.md), [chất lượng](source-quality-report.md), [giấy phép](source-license-report.md) |
| Xem đã sửa gì | [Rà soát 2026-12-25](review-2026-12-25.md), [lịch sử](changelog.md) |

## Câu chữ nằm ở đâu trong mã nguồn

| Tệp | Chứa |
|---|---|
| `app/src/main/java/app/scai/ui/Vi.kt` | Mọi câu trong app: `table` (cả câu), `patterns` (câu có phần thay đổi), `values` (giá trị máy ảnh báo) |
| `app/src/main/java/app/scai/ui/I18n.kt` | Tìm và ghép câu |
| `app/src/main/res/values-vi/strings.xml` | Thông báo của Android và màn hình báo sự cố |

Mã nguồn viết câu tiếng Anh; `Vi.kt` cho bản tiếng Việt. Câu tiếng Anh phải rõ trước đã: câu gốc rối thì bản tiếng Việt cũng rối.

## Bài kiểm tra

Chạy cùng mọi bài kiểm thử khác: `./gradlew testDebugUnitTest --tests 'app.scai.ui.*Trans*' --tests '*VietnameseTextTest'`

| Bài | Bắt lỗi |
|---|---|
| `VietnameseTextTest` | Từ cần tránh, sai thuật ngữ, chính tả, đặt dấu, dấu câu, câu dài, viết hoa, từ tiếng Anh ngoài danh sách. Đọc thẳng bảng trong từ điển và quy tắc |
| `TranslationCoverageTest` | Câu trong mã nguồn chưa có tiếng Việt |
| `TranslationFormatTest` | Chỗ chèn số và tên (`%d`, `%s`) khác nhau giữa hai ngôn ngữ |
| `NoticeTranslationTest` | Câu ghép từ nhiều phần |

Bài kiểm tra chỉ báo, không tự sửa: thuật ngữ đúng có thể trông như lỗi, và câu nào cũng cần người đọc lại.

## Thêm hoặc sửa một thuật ngữ

<a id="them-hoac-sua-mot-thuat-ngu"></a>

1. Xem nguồn gọi là gì. Nguồn mới thì thêm vào [danh mục](sources-registry.md) trước, đủ giấy phép và ngày đọc.
2. Sửa dòng trong [từ điển](vi-VN-glossary.md). Chưa chắc thì để *confidence* là `vừa`.
3. Chạy bài kiểm tra. Nó liệt kê mọi câu đang dùng cách gọi cũ; đọc và sửa từng câu trong `Vi.kt`.
4. Có nhiều cách gọi thì ghi lý do vào [thuật ngữ](vi-VN-terminology.md).
5. Ghi một dòng vào [lịch sử](changelog.md).

Câu đúng mà bài kiểm tra vẫn báo: thêm vào bảng cuối của [quy tắc](vi-VN-writing-rules.md#câu-được-chấp-nhận-dù-trái-quy-tắc), kèm lý do và ngày.

## Bỏ một nguồn

1. Tìm mã của nó ở cột *sources* trong từ điển.
2. Dòng nào chỉ dựa vào nguồn đó thì tìm nguồn khác, hoặc đổi thành `SP` và ghi lý do, hoặc xóa.
3. Chuyển nguồn sang phần “chọn không dùng” của [báo cáo giấy phép](source-license-report.md), ghi vì sao.
4. Chạy lại bài kiểm tra.

## Dùng cho dự án khác

Chép thư mục này cùng `Vietnamese.kt` (trong `app/src/test/java/app/scai/ui/`), thay bảng thuật ngữ, giữ quy tắc. Hai tệp chỉ dùng thư viện chuẩn của Kotlin.
