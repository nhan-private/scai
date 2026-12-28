# Từ điển thuật ngữ của SCAI (Anh → Việt)

Mỗi khái niệm có đúng một cách gọi. Bảng này được đọc tự động: `VietnameseTextTest` chạy trong mỗi lần build
và báo lỗi khi một câu trong app làm trái bảng.

- **term**: từ tiếng Anh trong mã nguồn. Số nhiều có “s” được nhận theo.
- **preferred_translation**: cách gọi chính. **alternatives**: cách gọi khác được chấp nhận, ngăn bằng dấu chấm phẩy.
- **avoid**: từ không được xuất hiện ở bất kỳ câu nào trong app. Từ chỉ sai trong một số ngữ cảnh thì ghi ở cột *context*, không ghi ở đây.
- **confidence**: `cao` = được kiểm tra tự động (câu tiếng Anh có *term* thì câu tiếng Việt phải có cách gọi chính hoặc cách gọi khác);
  `vừa` = dùng làm hướng dẫn, người viết tự cân nhắc.
- **sources**: xem mã ở cuối trang. `SP` = quyết định của SCAI, không phải trích dẫn.

Thêm hoặc sửa thuật ngữ: xem [README](README.md#them-hoac-sua-mot-thuat-ngu).

## Thuật ngữ

| term | preferred_translation | alternatives | avoid | category | context | examples | confidence | sources |
|---|---|---|---|---|---|---|---|---|
| camera | máy ảnh | máy; camera; thẻ nhớ; thông số | ca-mê-ra; máy quay phim | thiết bị | “máy” khi câu đã nhắc máy ảnh. Không cần viết “thẻ nhớ của máy ảnh”, “thông số máy ảnh” khi câu đã rõ. “camera” chỉ dành cho camera có sẵn của điện thoại và quyền Camera của Android | Kết nối máy ảnh | cao | S1 S2 A1 |
| phone | điện thoại | máy; vào ảnh | di động | thiết bị | Điện thoại đang chạy SCAI | Lưu vào điện thoại | cao | A1 |
| memory card | thẻ nhớ | thẻ | thẻ lưu trữ | thiết bị | Thẻ trong máy ảnh | Xóa khỏi thẻ nhớ | cao | S1 S2 |
| lens | ống kính | zoom | thấu kính | thiết bị | | Xoay trực tiếp trên ống kính | cao | S1 S2 |
| shutter button | nút chụp | | nút màn trập | thiết bị | Nút trên máy ảnh và nút tròn trong app | Nhấn nửa nút chụp | cao | S2 SP |
| mode dial | vòng xoay chế độ | vòng xoay; vòng chế độ | bánh xe chế độ | thiết bị | | Đổi trên máy ảnh, bằng vòng xoay chế độ hoặc MENU | cao | SP |
| cable | cáp | | dây dữ liệu | thiết bị | | Cáp USB đã bị rút | cao | S1 A1 |
| battery | pin | | ắc quy | thiết bị | | Pin máy ảnh | cao | S1 S2 A1 |
| microphone | micrô | | mi-crô | thiết bị | Theo cách viết của Android và Sony | Cho phép dùng micrô | cao | S1 A1 |
| firmware | firmware | | phần sụn | thiết bị | Người chơi máy ảnh quen gọi thẳng là firmware | Cần firmware máy ảnh | cao | SP |
| file | tệp | video; RAW; ảnh | tập tin; file | tệp | | Đã chọn 3 tệp | cao | S1 A1 |
| folder | thư mục | | | tệp | | Chọn thư mục khác | cao | S1 A1 |
| photo | ảnh | | tấm hình | tệp | Tệp ảnh đã chụp | Ảnh mới | cao | S2 A1 |
| picture | hình | ảnh; xem; Picture; Pictures | | tệp | “hình” là thứ đang thấy trên màn hình (Live View); “ảnh” là tệp đã chụp | Đang chờ hình… | vừa | SP |
| movie | video | ghi hình; quay; ghi; Movie | quay phim; đoạn phim; thước phim | tệp | | Lưu video | cao | S1 S2 A1 |
| original | gốc | | nguyên bản | tệp | | Tệp gốc | cao | SP |
| small copy | bản nhỏ | | bản xem trước tối ưu | tệp | JPEG thu nhỏ, luôn ghi rõ để không nhầm với tệp gốc | Bản nhỏ do SCAI tạo | cao | SP |
| preset | bộ thông số | bộ; Preset | cấu hình sẵn; thiết lập sẵn | tệp | Các giá trị máy ảnh lưu dưới một tên | Lưu bộ thông số | cao | SP |
| Gallery | thư viện ảnh | | bộ sưu tập | tệp | Thư viện chung của Android. Thư viện của SCAI viết hoa: Thư viện | Lưu vào thư viện ảnh | cao | A1 SP |
| library | thư viện | | kho lưu trữ | tệp | | Mở Thư viện | cao | SP |
| temporary file | tệp tạm | | bộ nhớ đệm; cache | tệp | | Xóa tệp tạm | cao | SP |
| free space | chỗ trống | trống; dung lượng; chỗ | khả dụng | tệp | | Điện thoại không đủ chỗ trống | vừa | SP |
| file size | dung lượng | kích thước; nặng; nhẹ | kích cỡ | tệp | Số MB của tệp. Số điểm ảnh gọi là kích thước | Dung lượng | vừa | S1 A1 |
| copy | chép | sao chép; bản; copy | nhân bản | hành động | “chép” tệp giữa thẻ nhớ và điện thoại; “sao chép” chữ | Chép về điện thoại | cao | S1 A1 |
| save | lưu | giữ; cất | lưu trữ | hành động | | Lưu ngay sau khi chụp | cao | S1 A1 |
| delete | xóa | | xoá; gỡ bỏ; loại bỏ | hành động | Viết “xóa”, không viết “xoá” (xem chính tả) | Xóa tệp | cao | S1 A1 |
| rename | đổi tên | | đặt lại tên | hành động | | Đổi tên tệp | cao | S1 |
| share | chia sẻ | | | hành động | | Chia sẻ | cao | A1 |
| connect | kết nối | nối; vào | đấu nối; liên kết | hành động | “nối” khi nói về sợi cáp | Kết nối máy ảnh | cao | S1 S2 A1 |
| disconnect | ngắt kết nối | mất kết nối; rút; ngắt; mất | | hành động | “ngắt” khi người dùng chủ động, “mất” khi tự rớt | Ngắt kết nối | cao | S1 A1 |
| pairing | ghép nối | Pairing | bắt cặp; ghép đôi | hành động | Giữ “Pairing” khi chỉ mục menu trên máy ảnh | Đang ghép nối… | cao | S2 A1 |
| search | tìm | từ khóa | tìm kiếm | hành động | Động từ một tiếng là đủ | Tìm theo tên tệp | cao | SP |
| try again | thử lại | thử thêm; xuất lại | tái thử | hành động | | Thử lại sau giây lát | cao | A1 |
| allow | cho phép | cho; không; khóa | chấp thuận | hành động | “cấp phép” chỉ dùng cho giấy phép phần mềm | Cho phép dùng Bluetooth | cao | A1 |
| turn on | bật | bật sẵn | kích hoạt | hành động | | Bật Bluetooth trên điện thoại trước | cao | S1 S2 A1 |
| turn off | tắt | | vô hiệu hóa; vô hiệu | hành động | | Tắt Access Authen. | cao | S1 S2 A1 |
| press | nhấn | | bấm; ấn; nhấp; click | hành động | Nút trên máy ảnh và trên màn hình | Nhấn nửa nút chụp | cao | S1 S2 A1 |
| tap | chạm | nhấn | | hành động | Chạm vào hình; nhấn một nút | Chạm vào hình để lấy nét | cao | S2 A1 |
| import | nhập | chép | nạp; nhập khẩu | hành động | LUT thì “nhập”; ảnh và video từ thẻ nhớ thì “chép” | Nhập LUT | cao | SP |
| confirm | xác nhận | | xác thực | hành động | | Máy ảnh đã xác nhận | cao | A1 SP |
| reset | đặt lại | | thiết lập lại; tái thiết lập | hành động | | Đặt lại công cụ kiểm tra hình | cao | A1 SP |
| network | mạng | Network | mạng lưới | kết nối | Giữ “Network” khi chỉ mục menu trên máy ảnh | Vào mạng | cao | A1 |
| password | mật khẩu | | | kết nối | | Mật khẩu hiện trên máy ảnh | cao | A1 |
| reconnect | kết nối lại | nối lại; thử lại | tái kết nối | kết nối | | Dừng kết nối lại | cao | SP |
| remote shooting | chụp từ xa | Remote Shooting | | kết nối | Giữ “Remote Shooting” khi chỉ mục menu trên máy ảnh | Bật chụp từ xa trên máy ảnh | cao | SP |
| exposure | phơi sáng | chế độ chụp; ISO; đo sáng | lộ sáng | máy ảnh | | Bù phơi sáng | cao | S1 S2 |
| shutter speed | tốc độ màn trập | tốc độ | tốc độ cửa trập | máy ảnh | Dưới hình chỉ ghi “Tốc độ” | Tốc độ màn trập | cao | S1 S2 |
| aperture | khẩu độ | | độ mở ống kính | máy ảnh | | Khẩu độ | cao | S1 |
| white balance | cân bằng trắng | WB | | máy ảnh | | Cân bằng trắng | cao | S1 S2 |
| colour temperature | nhiệt độ màu | | | máy ảnh | | Nhiệt độ màu | cao | S1 S2 |
| metering | đo sáng | | | máy ảnh | | Chế độ đo sáng | cao | S1 S2 |
| dynamic range | dải động | | dải tương phản động | máy ảnh | Sony viết “dải động” trong hướng dẫn Xperia | Đo sáng và dải động | cao | S2 |
| focus | lấy nét | nét; Focus; AF | tiêu điểm | máy ảnh | “đã nét” là trạng thái, “lấy nét” là hành động | Lấy nét trước khi chụp | cao | S1 S2 |
| focus area | vùng lấy nét | khu vực lấy nét | | máy ảnh | Sony dùng “khu vực lấy nét” nhiều hơn; SCAI chọn cách ngắn, Sony cũng dùng | Vùng lấy nét | cao | S1 S2 |
| manual focus | lấy nét thủ công | MF | lấy nét tay | máy ảnh | | Lấy nét thủ công | cao | S1 S2 |
| tracking | bám nét | theo dõi | truy vết | máy ảnh | Sony viết “theo dõi”; người chụp ảnh Việt quen nói “bám nét” | Độ nhạy bám nét | vừa | SP S1 |
| drive mode | kiểu chụp | | chế độ truyền động; chế độ lái | máy ảnh | Chụp từng ảnh, liên tục, hẹn giờ, bracket | Kiểu chụp | cao | SP |
| continuous shooting | chụp liên tục | | chụp liên tiếp | máy ảnh | | Chụp liên tục | cao | S1 S2 |
| self-timer | hẹn giờ | | | máy ảnh | | Hẹn giờ: 5 giây | cao | S2 |
| bracketing | bracket | | bủa vây | máy ảnh | Từ nghề, chưa có cách gọi Việt phổ biến | Bracket phơi sáng | cao | SP |
| image stabilization | chống rung | | ổn định hình ảnh | máy ảnh | | Chống rung | cao | S1 |
| frame rate | tốc độ khung hình | | tần số khung hình | máy ảnh | Khác với tỷ lệ khung hình (aspect ratio) | Tốc độ khung hình | cao | S1 |
| aspect ratio | tỷ lệ khung hình | tỷ lệ | tỉ lệ | máy ảnh | | Tỷ lệ khung hình | cao | S1 S2 |
| resolution | độ phân giải | | | máy ảnh | | Độ phân giải | cao | S1 S2 |
| recording | ghi hình | ghi; quay | quay phim; thu hình | máy ảnh | “ghi hình” cho nút và trạng thái; “quay video” khi nói về chế độ của máy | Đang ghi hình | cao | S1 S2 |
| settings | thông số | cài đặt; Settings; chỉnh; Màu | thiết đặt; cấu hình | máy ảnh | Của máy ảnh: “thông số”. Của app và Android: “cài đặt” | Tất cả thông số | cao | S1 A1 SP |
| monitoring tool | công cụ kiểm tra hình | công cụ | công cụ giám sát | công cụ hình | Zebra, Peaking, biểu đồ, lưới… | Công cụ kiểm tra hình | cao | SP |
| scope | biểu đồ | Vectorscope | phạm vi | công cụ hình | Tên chung của Histogram, Waveform, RGB Parade, Vectorscope | Cỡ biểu đồ | cao | SP |
| grid | lưới | | | công cụ hình | | Số cột lưới | cao | S2 |
| clipping | cháy sáng | | cắt xén | công cụ hình | | Cảnh báo cháy sáng | cao | SP |
| highlight | vùng sáng | | điểm nổi bật | công cụ hình | | Zebra vùng sáng | cao | SP |
| drop shadow | đổ bóng | bóng | | khung ảnh | Bóng của tấm ảnh trên nền, khác với vùng tối trong ảnh | Đổ bóng | cao | SP |
| photo frame | khung ảnh | khung | | khung ảnh | Viền, thẻ hoặc vé bao quanh một tấm ảnh | Khung ảnh | cao | SP |
| shadow | vùng tối | | bóng đổ | công cụ hình | | Zebra vùng tối | cao | SP |
| saturation | độ bão hòa | | | công cụ hình | | Sắc độ và độ bão hòa | cao | SP |
| sharpen | làm nét | | mài sắc | công cụ hình | Làm nét hình trên màn hình, khác với lấy nét | Làm nét hình | cao | SP |
| appearance | giao diện | | | giao diện | | Đổi sang giao diện tối | cao | A1 |
| version | phiên bản | bản | | giao diện | | Phiên bản 0.7.0 | cao | A1 |
| report | báo cáo | báo | | giao diện | Danh từ “báo cáo”; động từ (máy ảnh báo) là “báo” | Chia sẻ báo cáo | vừa | A1 SP |
| default | mặc định | | | giao diện | | Về thứ tự mặc định | cao | A1 |
| licence | giấy phép | | | giao diện | không viết “bản quyền”: đó là copyright | Bản quyền và giấy phép | cao | SP |
| copyright | bản quyền | | tác quyền | giao diện | quyền của người làm ra SCAI | Bản quyền và giấy phép | cao | SP |

## Giữ nguyên tiếng Anh

Người dùng gặp đúng các chữ này trên máy ảnh, trong menu, trên hộp cáp hoặc trong nghề quay chụp, nên dịch ra sẽ khó tìm hơn.
Bảng này cũng là danh sách các từ tiếng Anh được phép có mặt trong câu tiếng Việt.

| keep | category | context | sources |
|---|---|---|---|
| SCAI; Sony; Android; Google Photos; Files; Creators' App; PlayMemories Camera Apps; Imaging Edge; Smart Remote; Smart Remote Control | tên riêng | Ứng dụng, hãng | SP |
| G Master; Master; ZEISS; Carl Zeiss AG; SIGMA; TAMRON; VILTROX; ARRI; Logo | tên riêng | Tên dòng ống kính và hãng in trên ống kính; “logo” là từ mượn đã quen | SP |
| Alpha; NEX; ZV; Cinema Line; CineAlta; Cyber-shot; RX; QX; Action Cam; Handycam; FX30; SLT; DSLR | tên riêng | Dòng máy | S1 SP |
| Live View | máy ảnh | Đúng tên trên menu và trong giới dùng máy ảnh | SP |
| USB; USB-C; USB Streaming; Hub; HDMI; Wi-Fi; Bluetooth; Bluetooth LE; MTP; PC Remote; Remote API; Remote Shooting; Mass Storage; IP; TCP; VPN; DIRECT | kết nối | Tên chuẩn, tên chế độ | S1 A1 |
| MENU; Setup; USB Connection Mode; Network; Network Option; Access Authen.; Access Authen. Settings; Cnct./Remote Sht.; Remote Shoot Function; Ctrl w/ Smartphone; Bluetooth Function; Bluetooth Rmt Ctrl; Pairing; Wi-Fi Connect; Wi-Fi Direct Info.; Access Point Set.; Wi-Fi Frequency Band; USB Power Supply; Remote Shoot Setting; Save Image Size; RAW+J Save Image; Original | mục menu | Viết đúng như trên máy ảnh để người dùng dò theo. Tên nhiều chữ chỉ được chấp nhận khi viết đủ cả cụm | SP |
| P; A; S; M; C; F; B; G; MF; AF; AF-S; AF-C; AF-A; AF-D; DMF; AEL; AE; EV; EI; WB; DRO; Auto HDR; HDR; ISO; Base ISO; Cine EI; Cine EI Quick; Quick; PL; LPL; NR; Hi; Mid; Lo; MR; APS-C; Super 35; REC; HFR; S&Q; Interval REC; Timelapse; MotionShot; Bracket; LPF; flash; Kelvin; zoom | máy ảnh | Ký hiệu trên máy ảnh và ống kính | S1 S2 |
| Picture Profile; Creative Look; Creative Style; S-Log2; S-Log3; S-Cinetone; HLG; Rec.709; BT.709; gamma; Look; Standard; Fine; Light; Extra; Extra fine; stop; anamorphic | màu và gamma | Tên trong menu, từ nghề | S1 SP |
| LUT; .cube; Zebra; Focus Peaking; peaking; False Color; Histogram; Waveform; RGB Parade; RGB; Vectorscope; Luma; DOMAIN_MIN; DOMAIN_MAX; LUT_1D_SIZE; LUT_3D_SIZE; 1D; 3D | công cụ hình | Tên công cụ dùng chung trong nghề | SP |
| RAW; JPEG; HEIF; ARW; cRAW; MXF; AVCHD; XAVC; ProRes; All-Intra; H.264; H.265; SDR; codec; bitrate; Mbps; bit; video; album; GPS; SHA; SHA-256; MP; MB; GB; px; mm; GHz; fps; Full HD; HD; 4K; UAC; SD | tệp | Định dạng, đơn vị, từ đã Việt hóa trong dùng hằng ngày | S1 A1 |
| menu; pin; internet; web; QR; micrô; firmware; vlog; full-frame; α7 IV | chung | Từ mượn đã quen, ký hiệu dòng máy | A1 SP |
| OK | nút của Android | Tên nút trong hộp thoại của Android; Android tiếng Việt cũng viết “OK” | A1 |
| OTG | cài đặt của điện thoại | Công tắc để điện thoại nhận thiết bị cắm cáp. Trang hỗ trợ của vivo, realme và Xiaomi đều gọi như vậy; mới thấy qua kết quả tìm kiếm ngày 2026-12-26, chưa mở được trang | SP |
| Inter; SIL Open Font License; Apache License; AndroidX; Jetpack Compose; Kotlin; kotlinx.coroutines | giấy phép | Tên giấy phép và thư viện | SP |
| Trần Đắc Nhân | giấy phép | Tác giả và chủ sở hữu SCAI | SP |

## Mã nguồn

| Mã | Nguồn | Đã đọc |
|---|---|---|
| S1 | Hướng dẫn tiếng Việt của Sony cho máy ILME-FR7 (helpguide.sony.net/ilc/2240/v1/vi) | Có, toàn văn |
| S2 | Hướng dẫn tiếng Việt của Sony cho Xperia 1 V và 1 VII, phần chụp ảnh (helpguide.sony.net/mobile) | Có, các trang về chế độ chụp |
| A1 | Chuỗi tiếng Việt của Android 16 (AOSP `frameworks/base`, tệp `values-vi/strings.xml` trong SDK) | Có |
| C1 | CLDR 45, dữ liệu tiếng Việt | Có |
| SP | Quyết định của SCAI khi chưa có nguồn hoặc các nguồn dùng khác nhau; lý do ghi ở cột *context* hoặc trong [thuật ngữ](vi-VN-terminology.md) | – |

Các nguồn chưa mở được từ môi trường làm việc này không được ghi vào đây; xem [sources-registry](sources-registry.md).
