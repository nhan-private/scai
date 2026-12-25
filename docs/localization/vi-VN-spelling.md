# Chính tả

Phần này mô tả đúng những gì `VietnameseTextTest` kiểm tra ở mã CHINH-TA, KIEU-DAU và UNICODE. Quy tắc ghép vần là kiến thức phổ thông;
bảng vần do dự án tự lập và đã đối chiếu với 1.336 câu của app.

## Một tiếng gồm gì

Âm đầu + vần + thanh. Tiếng nào không ghép được theo ba bảng dưới đây thì hoặc là lỗi gõ, hoặc là từ mượn phải có trong từ điển.

**Âm đầu và chữ đi sau**

| Viết | Đứng trước | Ví dụ |
|---|---|---|
| k, gh, ngh | e, ê, i, y | kết, ghép, nghiêng |
| c, g, ng | các chữ còn lại | cáp, gốc, ngắt |
| q | luôn đi với u | quét, quay |
| gi | giữ nguyên i trước vần khác: giờ, giữ; “gì” chỉ có một i | giảm, giây |

**Thanh.** Tiếng tận cùng bằng c, ch, p, t chỉ mang thanh sắc hoặc nặng: *cáp, tệp, thích, một*. Thấy “cap”, “têp” là thiếu dấu.

**Dấu thanh đặt ở đâu**

| Trường hợp | Đặt dấu trên | Ví dụ |
|---|---|---|
| Có ê, ơ, ô, â, ă | chữ đó (với ươ là ơ) | thiếu, được, cuối |
| Hai nguyên âm, có phụ âm cuối | chữ thứ hai | toán, thoát |
| Hai nguyên âm, không có phụ âm cuối | chữ thứ nhất | hòa, khỏe, thủy, chìa |
| Ba nguyên âm | chữ giữa | ngoài, xoáy, khuỷu |

## Hai lựa chọn của dự án

**hòa, khỏe, thủy** (kiểu quen thuộc) thay vì *hoà, khoẻ, thuỷ*. Cả hai kiểu đều đang được dùng. Lý do chọn: chuỗi tiếng Việt của Android 16
viết “xóa” 65 lần và “xoá” 8 lần, “hủy” 11 và “huỷ” 2; hướng dẫn của Sony cho ILME-FR7 chỉ viết “xóa” và “hủy”. App viết giống
những gì người dùng thấy quanh nó.

**kỹ, tỷ, lý, mỹ** thay vì *kĩ, tỉ, lí, mĩ*. Sony viết “tỷ lệ khung hình”.

## Chữ hoa

Chỉ viết hoa đầu câu, tên riêng, và tên nút hay màn hình khi nhắc trong câu: “Mở Thư viện”, “nhấn Quét”. Không Viết Hoa Từng Chữ.
Tên trên máy ảnh viết đúng như trên máy: MENU, Pairing, Picture Profile.

## Chữ có dấu trong mã nguồn

Mọi chữ có dấu phải ở dạng dựng sẵn (Unicode NFC): “ạ” là một ký tự, không phải “a” cộng dấu nặng. Hai dạng nhìn giống nhau nhưng tìm kiếm
và ngắt dòng khác nhau. Bộ gõ Unikey, Gboard mặc định cho ra dạng đúng; chữ dán từ tệp PDF hoặc tên tệp trên macOS thì hay sai.

## Kiểm tra chéo bằng danh sách từ khác

Ngày 2026-12-25, toàn bộ 1.336 câu được so thêm với 6.632 tiếng của bộ kiểm tra chính tả hunspell tiếng Việt (GPL, chỉ dùng khi phát triển,
không đưa vào app). Kết quả: không có lỗi gõ. Các tiếng bị báo chỉ là khác kiểu đặt dấu (hủy/huỷ, xóa/xoá, khóa/khoá, tùy/tuỳ, hòa/hoà,
hóa/hoá, nhòe/nhoè), từ mượn (firmware, micrô, vlog) và “sạc”, một từ thông dụng mà danh sách đó còn thiếu.
