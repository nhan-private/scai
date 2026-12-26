# Danh mục nguồn

Kiểm tra ngày 2026-12-25 bằng một yêu cầu HTTP tới từng địa chỉ trong danh sách ban đầu (55 địa chỉ), rồi tìm thêm nguồn khác. Ngày 2026-12-26 đọc thêm
được 11 nguồn có kho mã công khai trên GitHub (lấy bằng `git`, đúng cách GitHub cho phép).

**Đọc bảng này thế nào.** Môi trường làm việc này chỉ cho ra một số trang mạng. “Mạng từ chối” nghĩa là yêu cầu chưa tới được trang đó; nó **không** cho biết
trang còn sống hay không, và không có nội dung nào của trang được dùng ở đây. Chỉ những nguồn ở phần 1 đã thật sự được đọc và dùng; phần 1b là nguồn đã mở,
xem giấy phép rồi chọn không dùng.

## 1. Nguồn đã đọc và dùng

### S1. Hướng dẫn tiếng Việt cho máy Sony ILME-FR7

| | |
|---|---|
| Địa chỉ | https://helpguide.sony.net/ilc/2240/v1/vi/print.pdf |
| Đơn vị | Sony |
| Loại | Tài liệu của nhà sản xuất, bản dịch chính thức |
| Khai thác được | Thuật ngữ máy ảnh: lấy nét, cân bằng trắng, khẩu độ, góc màn trập, mã thời gian, Base ISO, LUT |
| Độ tin cậy | Cao về thuật ngữ. Câu văn nhiều chỗ dịch sát, không dùng làm mẫu câu |
| Truy cập, định dạng | Tải được trực tiếp, PDF (14 MB) và web; không có API |
| Giấy phép | Bản quyền của Sony. Chỉ tra cứu; không chép đoạn văn vào dự án |
| Hạn chế | Là máy quay PTZ, không phải Alpha hay FX30. Không tìm thấy hướng dẫn tiếng Việt cho các máy đó |
| Dùng thế nào | Chọn thuật ngữ, đếm tần suất từ |

### S2. Hướng dẫn tiếng Việt cho Sony Xperia 1 V và 1 VII, phần chụp ảnh

| | |
|---|---|
| Địa chỉ | https://helpguide.sony.net/mobile/xperia-1m7/v1/vi/contents/function_menu_pro_mode.html và các trang cùng nhóm |
| Đơn vị | Sony |
| Loại | Tài liệu của nhà sản xuất |
| Khai thác được | Tên chế độ chụp, đo sáng, cân bằng trắng, hẹn giờ, kiểu chụp liên tục |
| Độ tin cậy | Cao về thuật ngữ |
| Truy cập, định dạng | Trang web mở công khai, HTML; không có API |
| Giấy phép | Bản quyền của Sony. Chỉ tra cứu |
| Dùng thế nào | Chọn thuật ngữ; nơi S1 và S2 khác nhau thì ghi lý do trong [thuật ngữ](vi-VN-terminology.md) |

### A1. Chuỗi tiếng Việt của Android 16

| | |
|---|---|
| Địa chỉ | `platforms/android-36/data/res/values-vi/strings.xml` trong Android SDK (nguồn: AOSP `frameworks/base`) |
| Đơn vị | Google, dự án mã nguồn mở Android |
| Loại | Bản dịch giao diện chính thức |
| Khai thác được | Cách gọi các việc quen thuộc: Hủy, Xóa, Sao chép, Chia sẻ, Cài đặt, ghép nối, tệp, thư mục |
| Độ tin cậy | Cao về từ ngữ trên điện thoại; không hoàn toàn nhất quán (xóa/xoá, hủy/huỷ, khóa/khoá) |
| Truy cập, định dạng | Tải cùng SDK, XML |
| Giấy phép | Apache License 2.0 |
| Dùng thế nào | Giữ cho app cùng tiếng nói với điện thoại; đếm tần suất hai kiểu chính tả |

### C1. CLDR 45, dữ liệu tiếng Việt

| | |
|---|---|
| Địa chỉ | gói npm `cldr-misc-modern` và `cldr-numbers-modern` 45.0.0 |
| Đơn vị | Unicode Consortium |
| Loại | Dữ liệu chuẩn về ngôn ngữ và vùng |
| Khai thác được | Ngoặc kép “ ” và ‘ ’, dấu phẩy thập phân, phần trăm viết liền số |
| Độ tin cậy | Cao |
| Truy cập, định dạng | Tải tự do, JSON |
| Giấy phép | Unicode License v3 |
| Dùng thế nào | Quy tắc NGOAC-KEP, PHAN-TRAM và cách viết số |

### H1. Apple Human Interface Guidelines

| | |
|---|---|
| Địa chỉ | https://developer.apple.com/design/human-interface-guidelines |
| Đơn vị | Apple |
| Loại | Hướng dẫn thiết kế, tiếng Anh |
| Khai thác được | Nguyên tắc chung khi viết giao diện: rõ, ngắn, nói về việc người dùng làm được |
| Độ tin cậy | Cao về nguyên tắc; không nói gì về tiếng Việt |
| Giấy phép | Bản quyền của Apple. Chỉ tham khảo ý, viết lại bằng lời của dự án |

### N1. Bộ kiểm tra chính tả hunspell tiếng Việt

| | |
|---|---|
| Địa chỉ | gói npm `dictionary-vi` 3.0.0 |
| Đơn vị | Cộng đồng (Ivan Garcia, Nguyễn Xuân Minh) |
| Loại | Danh sách tiếng, nguồn cộng đồng |
| Khai thác được | 6.632 tiếng để đối chiếu lỗi gõ |
| Độ tin cậy | Vừa: thiếu một số tiếng thông dụng (“sạc”), chỉ nhận một kiểu đặt dấu |
| Giấy phép | GPL-2.0. Không đưa vào app, không chép vào kho mã |
| Dùng thế nào | Chạy một lần khi phát triển để tìm lỗi gõ |

### N2, N3. Underthesea 9.6.0 và pyvi 0.1.1

Công cụ tách từ tiếng Việt cho Python, tải từ PyPI (Apache-2.0 và MIT). Đã chạy thử trên câu của SCAI; kết quả và kết luận ở
[báo cáo chất lượng nguồn](source-quality-report.md#công-cụ-xử-lý-ngôn-ngữ).

### M1. Hướng dẫn viết tiếng Việt của Mozilla

| | |
|---|---|
| Địa chỉ | https://github.com/mozilla-l10n/styleguides, thư mục `docs/vi` (bản gốc của https://mozilla-l10n.github.io/styleguides/vi/index.html) |
| Đơn vị | Mozilla, nhóm dịch tiếng Việt |
| Loại | Hướng dẫn viết giao diện và nội dung giới thiệu, tiếng Việt |
| Khai thác được | Cách dùng số nhiều, câu chủ động, dấu câu, viết hoa, dấu ba chấm; vài thuật ngữ giao diện; giọng văn “tôn trọng nhưng không quá trang trọng” |
| Độ tin cậy | Cao về nguyên tắc. Bảng thuật ngữ cũ (thời Firefox OS) và có câu còn đang bàn |
| Truy cập, định dạng | Markdown, đọc ngày 2026-12-26 ở bản `50ad513` (2025-12-19) |
| Giấy phép | CC BY 4.0. Chỉ lấy ý, viết lại bằng lời của dự án |
| Dùng thế nào | So từng quy tắc với câu trong app; kết quả ở [báo cáo chất lượng nguồn](source-quality-report.md#so-với-hướng-dẫn-của-mozilla) |

### W1. Danh sách từ của Hồ Ngọc Đức (kho duyet/vietnamese-wordlist)

| | |
|---|---|
| Địa chỉ | https://github.com/duyet/vietnamese-wordlist |
| Đơn vị | Hồ Ngọc Đức; Duyệt Lê đăng lại |
| Loại | Bốn danh sách từ, không có nghĩa |
| Khai thác được | 72.480 từ và cụm từ sau khi gộp, bỏ trùng |
| Độ tin cậy | Khá cho chính tả của từ ghép; không có thuật ngữ máy ảnh mới |
| Truy cập, định dạng | Tệp văn bản, đọc ngày 2026-12-26 ở bản `688b095` (2019-05-03) |
| Giấy phép | GPL. Không đưa vào app, không chép vào kho mã |
| Dùng thế nào | Chạy một lần khi phát triển: mọi tiếng trong 1.365 câu của app đều có trong danh sách, trừ tên riêng, tên menu của máy ảnh và thuật ngữ giữ tiếng Anh |

### U1. Từ điển UVD của Underthesea

| | |
|---|---|
| Địa chỉ | https://github.com/undertheseanlp/resources, thư mục `resources/DI_Vietnamese-UVD` |
| Đơn vị | Underthesea |
| Loại | Từ điển giải nghĩa, 31.327 từ theo lời giới thiệu |
| Khai thác được | Nghĩa của từng từ khi phân vân |
| Độ tin cậy | Vừa: không ghi nguồn của lời giải nghĩa; “khẩu độ” chỉ có nghĩa quang học; không có “màn trập”, “phơi sáng”, “lấy nét”, “độ nhạy”, “khung hình”, “hẹn giờ”, “phóng to” |
| Truy cập, định dạng | YAML, đọc ngày 2026-12-26 ở bản `cbdb3c3` (2021-05-03) |
| Giấy phép | Kho mã ghi GPL-3.0; nguồn của lời giải nghĩa không rõ. Chỉ tra từng từ, không chép |
| Dùng thế nào | Tra 38 từ đang dùng trong app: 31 từ có trong từ điển, không từ nào bị dùng trái nghĩa; 7 từ không có (ở dòng trên) lấy theo tài liệu của Sony |

### V1. VnCoreNLP 1.2, phần tách từ

Công cụ Java, kho https://github.com/vncorenlp/VnCoreNLP ở bản `62bbc58` (2023-02-11), GPL-3.0. Đã chạy thử ngày 2026-12-26 trên cùng 30 câu như Underthesea và
pyvi; kết quả ở [báo cáo chất lượng nguồn](source-quality-report.md#công-cụ-xử-lý-ngôn-ngữ).

## 1b. Đã mở, chọn không dùng

Xem ngày 2026-12-26. Chỉ đọc phần giới thiệu và giấy phép, không tải dữ liệu.

| Nguồn | Địa chỉ | Giấy phép | Vì sao không dùng |
|---|---|---|---|
| minhqnd/dictionary | https://github.com/minhqnd/dictionary | Mã MIT, dữ liệu CC BY-SA 4.0 | Là dịch vụ tra từ qua mạng. App không gửi chữ của người dùng đi đâu, và U1, W1 đã đủ để đối chiếu |
| zeloru/vietnamese-wordnet | https://github.com/zeloru/vietnamese-wordnet | Không có tệp giấy phép; ghi bản quyền thuộc Wiktionary và viet.wordnet.vn | Chưa được phép dùng lại |
| lingskr/Vietnamese-Corpus-and-Dictionary | https://github.com/lingskr/Vietnamese-Corpus-and-Dictionary | Tệp LICENSE chỉ có lời trích dẫn | Bài báo gom lại, không rõ quyền; có thể chứa thông tin cá nhân |
| EVBCorpus | https://github.com/qhungngo/EVBCorpus | Không ghi; mời liên hệ tác giả, dùng cho học thuật | Có sách, phụ đề, báo của người khác |
| NIIVTB | https://github.com/mynlp/niivtb | CC BY-NC-SA 4.0 | Chỉ có phần chú giải, không có câu văn; cấm mục đích thương mại |
| Underthesea (kho mã) | https://github.com/undertheseanlp/underthesea | Apache-2.0 | Công cụ đã thử ở N2. Phần chuẩn hóa chữ của họ cũng đổi “hoá” thành “hóa”, giống cách SCAI chọn |
| Universal Dependencies, Vietnamese VTB | https://github.com/UniversalDependencies/UD_Vietnamese-VTB | CC BY-SA 4.0 | Câu báo chí đã phân tích cú pháp để huấn luyện máy, không giúp cho câu giao diện |

## 2. Nguồn chưa mở được

Chưa đọc nên **chưa đánh giá** độ tin cậy, định dạng hay giấy phép. Tên ghi theo danh sách ban đầu.

### A. Từ điển

Nếu mở được sẽ dùng để: tra nghĩa và cách dùng khi hai từ gần nhau.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| Từ điển tiếng Việt Hoàng Phê | https://cdt.gov.vn/data/tu-dien-tieng-viet-hoang-phe | mạng của môi trường làm việc từ chối |
| Vietlex | https://vietlex.com | mạng của môi trường làm việc từ chối |
| Oxford Languages (từ điển của Google) | https://languages.oup.com/google-dictionary-vn-en | mạng của môi trường làm việc từ chối |
| VDict | https://vdict.com | mạng của môi trường làm việc từ chối |
| Wiktionary tiếng Việt | https://vi.wiktionary.org | mạng của môi trường làm việc từ chối |
| VietDic | https://vietdic.net | mạng của môi trường làm việc từ chối |
| Từ điển từ Hán Việt | https://tudientuhanviet.com | mạng của môi trường làm việc từ chối |
| Glosbe | https://vi.glosbe.com/vi/vi | mạng của môi trường làm việc từ chối |
| YOPO | https://yopo.vn/cong-cu/tu-dien-tieng-viet | mạng của môi trường làm việc từ chối |
| Vietnamese WordNet | https://viet.wordnet.vn | mạng của môi trường làm việc từ chối |
| LiveLanguage, vie-ukc-lexicon | https://datascientiafoundation.github.io/LiveLanguage/datasets/vie-ukc-lexicon- | mạng của môi trường làm việc từ chối |
| CJK Dictionary Institute | https://cjk.org/data/others/vietnamese | mạng của môi trường làm việc từ chối |
| Từ điển của Hồ Ngọc Đức | https://informatik.uni-leipzig.de/~duc/Dict | mạng của môi trường làm việc từ chối |
| Rung.vn | https://rung.vn | mạng của môi trường làm việc từ chối |

### B. Ngữ liệu

Nếu mở được sẽ dùng để: xem người việt thật sự viết thế nào.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| VLSP | https://vlsp.org.vn/resources | mạng của môi trường làm việc từ chối |
| CLC, ĐH Khoa học Tự nhiên TP.HCM | https://clc.hcmus.edu.vn | mạng của môi trường làm việc từ chối |
| CLC, trang của Đinh Điền | https://clc.hcmus.edu.vn/ddien | mạng của môi trường làm việc từ chối |
| Sketch Engine, ngữ liệu tiếng Việt | https://sketchengine.eu/corpora-and-languages/vietnamese-text-corpora | mạng của môi trường làm việc từ chối |
| CulturaX (bản tiếng Việt) | https://huggingface.co/datasets/vietgpt/CulturaX | mạng của môi trường làm việc từ chối |
| UDD-1 | https://huggingface.co/datasets/undertheseanlp/UDD-1 | mạng của môi trường làm việc từ chối |

### C. Ngôn ngữ học

Nếu mở được sẽ dùng để: đối chiếu ngữ pháp, nguồn gốc từ.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| Viện Ngôn ngữ học | https://vienngonnguhoc.gov.vn | mạng của môi trường làm việc từ chối |
| Encyclopedia.com | https://encyclopedia.com | mạng của môi trường làm việc từ chối |
| MoeDict | https://moedict.tw | mạng của môi trường làm việc từ chối |

### D. Thành ngữ, văn học

Nếu mở được sẽ dùng để: tra thành ngữ, đọc văn mẫu.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| Thi Viện | https://thivien.net | mạng của môi trường làm việc từ chối |
| NXB Kim Đồng | https://nxbkimdong.com.vn | mạng của môi trường làm việc từ chối |
| NXB Trẻ | https://nxbtre.com.vn | mạng của môi trường làm việc từ chối |
| NXB Văn học | https://nxbvanhoc.com.vn | mạng của môi trường làm việc từ chối |
| Văn Việt Nam | https://vanvn.vn | mạng của môi trường làm việc từ chối |

### E. Viết giao diện

Nếu mở được sẽ dùng để: so quy tắc và thuật ngữ giao diện.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| Microsoft Language Resources | https://learn.microsoft.com/vi-vn/globalization/reference/microsoft-language-resources | mạng của môi trường làm việc từ chối |
| Microsoft, hướng dẫn viết tiếng Việt (PDF) | https://download.microsoft.com/download/b/f/e/bfecb1b4-21ab-48fd-a48c-c2471b026f8f/vie-vnm-StyleGuide.pdf | mạng của môi trường làm việc từ chối |
| Material Design 3 | https://m3.material.io | mạng của môi trường làm việc từ chối |
| Microsoft Learn tiếng Việt | https://learn.microsoft.com/vi-vn | mạng của môi trường làm việc từ chối |
| Trợ giúp Google tiếng Việt | https://support.google.com/?hl=vi | mạng của môi trường làm việc từ chối |

### F. Xử lý ngôn ngữ

Nếu mở được sẽ dùng để: công cụ, dữ liệu để kiểm tra tự động.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| Hugging Face, mô hình tiếng Việt | https://huggingface.co/models?language=vi | mạng của môi trường làm việc từ chối |
| Hugging Face, dữ liệu tiếng Việt | https://huggingface.co/datasets?language=vi | mạng của môi trường làm việc từ chối |
| GitHub, chủ đề vietnamese-nlp | https://github.com/topics/vietnamese-nlp | trang danh sách của GitHub, trả 403; chỉ lấy được từng kho mã bằng `git` |
| GitHub, chủ đề vietnamese-dictionary | https://github.com/topics/vietnamese-dictionary | trang danh sách của GitHub, trả 403; chỉ lấy được từng kho mã bằng `git` |
| Sketch Engine | https://sketchengine.eu | mạng của môi trường làm việc từ chối |

### G. Học thuật

Nếu mở được sẽ dùng để: bài nghiên cứu khi cần dẫn chứng.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| Tạp chí Khoa học Việt Nam trực tuyến | https://vjol.info.vn | mạng của môi trường làm việc từ chối |
| Google Scholar | https://scholar.google.com | mạng của môi trường làm việc từ chối |
| Tạp chí Cộng sản | https://tapchicongsan.org.vn | mạng của môi trường làm việc từ chối |
| Viện Hàn lâm Khoa học xã hội Việt Nam | https://vass.gov.vn | mạng của môi trường làm việc từ chối |
| Đại học Quốc gia Hà Nội | https://vnu.edu.vn | mạng của môi trường làm việc từ chối |

## 3. Nguồn thay thế đã tìm

| Thay cho | Dùng | Vì sao đủ dùng |
|---|---|---|
| Hướng dẫn viết của Microsoft | Hướng dẫn của Mozilla (M1), chuỗi tiếng Việt của Android (A1), hướng dẫn của Sony (S1, S2), CLDR (C1) | Có giọng văn, thuật ngữ thật và quy tắc dấu câu |
| Từ điển Hoàng Phê, Vietlex | Từ điển UVD (U1), danh sách từ (W1) | Đủ để tra từng từ; khi hai nghĩa gần nhau, vẫn ghi vào mục “chưa chắc” của [thuật ngữ](vi-VN-terminology.md) |
| Trang thành ngữ, văn học | Không có | App không dùng thành ngữ |

## 4. Mở thêm nguồn

Các trang ở phần 2 mở được khi chủ môi trường cho phép tên miền của chúng trong cài đặt mạng. Đọc xong nguồn nào thì chuyển nguồn đó lên phần 1 với đủ các dòng
như trên, ghi ngày đọc, rồi mới được ghi mã nguồn vào từ điển.
