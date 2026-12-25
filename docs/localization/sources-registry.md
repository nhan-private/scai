# Danh mục nguồn

Kiểm tra ngày 2026-12-25 bằng một yêu cầu HTTP tới từng địa chỉ trong danh sách ban đầu (55 địa chỉ), rồi tìm thêm nguồn khác.

**Đọc bảng này thế nào.** Môi trường làm việc này chỉ cho ra một số trang mạng. “Mạng từ chối” nghĩa là yêu cầu chưa tới được trang đó; nó **không** cho biết
trang còn sống hay không, và không có nội dung nào của trang được dùng ở đây. Chỉ những nguồn ở phần 1 đã thật sự được đọc.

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
| duyet/vietnamese-wordlist | https://github.com/duyet/vietnamese-wordlist | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| minhqnd/dictionary | https://github.com/minhqnd/dictionary | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| Vietnamese WordNet | https://viet.wordnet.vn | mạng của môi trường làm việc từ chối |
| zeloru/vietnamese-wordnet | https://github.com/zeloru/vietnamese-wordnet | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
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
| undertheseanlp/resources | https://github.com/undertheseanlp/resources | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| lingskr/Vietnamese-Corpus-and-Dictionary | https://github.com/lingskr/Vietnamese-Corpus-and-Dictionary | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| EVBCorpus | https://github.com/qhungngo/EVBCorpus | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| CulturaX (bản tiếng Việt) | https://huggingface.co/datasets/vietgpt/CulturaX | mạng của môi trường làm việc từ chối |
| UDD-1 | https://huggingface.co/datasets/undertheseanlp/UDD-1 | mạng của môi trường làm việc từ chối |
| NIIVTB | https://github.com/mynlp/niivtb | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |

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
| Mozilla, hướng dẫn viết tiếng Việt | https://mozilla-l10n.github.io/styleguides/vi/index.html | mạng của môi trường làm việc từ chối |
| Material Design 3 | https://m3.material.io | mạng của môi trường làm việc từ chối |
| Microsoft Learn tiếng Việt | https://learn.microsoft.com/vi-vn | mạng của môi trường làm việc từ chối |
| Trợ giúp Google tiếng Việt | https://support.google.com/?hl=vi | mạng của môi trường làm việc từ chối |

### F. Xử lý ngôn ngữ

Nếu mở được sẽ dùng để: công cụ, dữ liệu để kiểm tra tự động.

| Nguồn | Địa chỉ | Kết quả ngày 2026-12-25 |
|---|---|---|
| Underthesea (kho mã) | https://github.com/undertheseanlp/underthesea | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| VnCoreNLP | https://github.com/vncorenlp/VnCoreNLP | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| Hugging Face, mô hình tiếng Việt | https://huggingface.co/models?language=vi | mạng của môi trường làm việc từ chối |
| Hugging Face, dữ liệu tiếng Việt | https://huggingface.co/datasets?language=vi | mạng của môi trường làm việc từ chối |
| GitHub, chủ đề vietnamese-nlp | https://github.com/topics/vietnamese-nlp | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| GitHub, chủ đề vietnamese-dictionary | https://github.com/topics/vietnamese-dictionary | GitHub trả 403 (phiên này chỉ được đọc kho của SCAI) |
| Universal Dependencies, Vietnamese VTB | https://universaldependencies.org/treebanks/vi_vtb/index.html | mạng của môi trường làm việc từ chối |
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
| Hướng dẫn viết của Microsoft, Mozilla | Chuỗi tiếng Việt của Android (A1), hướng dẫn của Sony (S1, S2), CLDR (C1) | Có thuật ngữ thật và quy tắc dấu câu; thiếu phần giải thích giọng văn |
| Từ điển Hoàng Phê, Vietlex | Không có | Chưa cần cho các câu hiện có; khi hai nghĩa gần nhau, ghi vào mục “chưa chắc” của [thuật ngữ](vi-VN-terminology.md) |
| VnCoreNLP | Underthesea, pyvi | Cùng việc tách từ, tải được từ PyPI |
| Trang thành ngữ, văn học | Không có | App không dùng thành ngữ |

## 4. Mở thêm nguồn

Các trang ở phần 2 mở được khi chủ môi trường cho phép tên miền của chúng trong cài đặt mạng. Đọc xong nguồn nào thì chuyển nguồn đó lên phần 1 với đủ các dòng
như trên, ghi ngày đọc, rồi mới được ghi mã nguồn vào từ điển.
