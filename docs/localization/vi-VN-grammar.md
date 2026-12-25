# Ngữ pháp hay sai khi dịch giao diện

Không phải sách ngữ pháp. Đây là tám chỗ câu tiếng Việt do máy viết hay hỏng, kèm cách sửa đã dùng trong app.

## 1. Bị động kiểu “được … bởi”

Tiếng Việt thích nói ai làm gì.

- Hỏng: “Giá trị được xác nhận bởi máy ảnh”
- Sửa: “Máy ảnh đã xác nhận”

“Được” và “bị” vẫn dùng khi người đọc là bên chịu ảnh hưởng: “Cáp USB đã bị rút”, “ảnh vẫn được lưu”.

## 2. Biến động từ thành danh từ

- Hỏng: “Việc nhập từ thẻ sẽ chờ”, “trong quá trình truyền tệp”
- Sửa: “Tệp chép từ thẻ nhớ sẽ chờ”, “khi đang chép”

## 3. “Không thể” ở khắp nơi

“Không thể” là khẳng định chắc chắn. Khi thử lại vẫn có thể được, viết “chưa … được”.

- “Chưa kết nối được qua USB” (cắm lại là xong)
- “Điện thoại này không đọc được thiết bị USB” (phần cứng không có, thử lại cũng vậy)

## 4. Đã, đang, chưa, sẽ

Bốn chữ này gánh hết thời gian của câu, đừng dùng thừa.

| Ý | Viết |
|---|---|
| đang diễn ra | Đang chép 3 tệp |
| vừa xong | Đã chép 3 tệp |
| chưa tới, còn chờ | Chưa có ảnh hoặc video |
| chắc chắn xảy ra sau đó | Tệp gốc trên thẻ nhớ sẽ mất |

“Hiện tại đang” nói một ý hai lần: chỉ cần “đang”.

## 5. Số nhiều

Danh từ tiếng Việt không đổi khi nhiều. “3 tệp”, không phải “3 các tệp”. “Các”, “những” chỉ dùng khi nói cả nhóm: “các tệp này”.
Tiếng Anh có hai câu (1 file / %d files) thì tiếng Việt viết hai câu giống nhau, chỉ khác số.

## 6. Từ chỉ loại

Ảnh đếm bằng *tấm* trong lời nói, nhưng trên giao diện “3 ảnh” gọn và vẫn đúng. Tệp, video, LUT, album không cần từ chỉ loại.

## 7. Thứ tự

Phần chính đứng trước, phần phụ đứng sau: “chế độ USB của máy ảnh”, không phải “máy ảnh USB chế độ”. Điều kiện và mục đích đưa lên đầu câu:
“Muốn dùng Wi-Fi, tắt Access Authen. trên máy ảnh.”

## 8. Câu ghép từ nhiều mảnh

App ghép một số câu từ hai phần (“Lưu tệp: Điện thoại đã đầy.”). Vì vậy mỗi mảnh phải tự đứng được: có chủ ngữ hoặc động từ riêng, không
bắt đầu bằng “và”, “nhưng”. Số và tên được chèn vào chỗ trống phải đọc xuôi ở cả hai ngôn ngữ; `NoticeTranslationTest` giữ các câu ghép này.
