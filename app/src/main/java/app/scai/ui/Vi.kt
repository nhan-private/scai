package app.scai.ui

/** Vietnamese translations keyed by the English UI string (SCAI 0.3.0 defaulted to Vietnamese). */
object Vi {
    val table: Map<String, String> = mapOf(
        // Navigation
        "Monitor" to "Giám sát", "Control" to "Điều khiển", "Capture" to "Chụp", "Library" to "Thư viện",
        "Connect" to "Kết nối", "Settings" to "Cài đặt",
        // Common
        "Cancel" to "Hủy", "Close" to "Đóng", "Retry" to "Thử lại", "Remove" to "Xóa", "Delete" to "Xóa", "Share" to "Chia sẻ",
        "Refresh" to "Làm mới", "Search" to "Tìm", "Searching…" to "Đang tìm…", "Stop" to "Dừng", "Scan" to "Quét", "Join" to "Tham gia",
        "Create" to "Tạo", "Dismiss" to "Bỏ qua", "Clear" to "Dọn", "Info" to "Thông tin", "Off" to "Tắt", "On" to "Bật", "None" to "Không",
        "All" to "Tất cả", "Ready" to "Sẵn sàng", "Loading…" to "Đang tải…", "Play" to "Phát", "Read-only" to "Chỉ đọc", "Increase" to "Tăng",
        "Decrease" to "Giảm", "yes" to "có", "no" to "không", "verified" to "đã kiểm chứng", "paired" to "đã ghép nối", "gateway" to "cổng",
        "not chosen" to "chưa chọn", "Try again" to "Thử lại", "Disconnect" to "Ngắt kết nối", "Connect " to "Kết nối ",
        // STEP 9-10
        "Microphone permission is needed to read the camera's USB audio." to "Cần quyền micrô để đọc âm thanh USB của máy ảnh.",
        "The USB audio input could not be opened (it may be in use by another app)." to "Không mở được đầu vào âm thanh USB (có thể ứng dụng khác đang dùng).",
        "No USB audio input. Audio meters need the camera in USB Streaming mode." to "Không có đầu vào âm thanh USB. Đồng hồ âm thanh cần máy ảnh ở chế độ USB Streaming.",
        "link lost" to "mất kết nối",
        "unconfirmed" to "chưa xác nhận",
        // UI redesign (STEP 8)
        "MODE" to "CHẾ ĐỘ",
        "SHUTTER" to "MÀN TRẬP",
        "APERTURE" to "KHẨU ĐỘ",
        "EV" to "EV",
        "EI" to "EI",
        "WB" to "WB",
        "FOCUS" to "LẤY NÉT",
        "METERING" to "ĐO SÁNG",
        "DRO" to "DRO",
        "DRIVE" to "CHẾ ĐỘ CHỤP",
        "The camera accepts only one step at a time" to "Máy ảnh chỉ nhận từng bước một",
        "Auto" to "Tự động",
        // Remote shooting & media (STEP 7)
        "Save to Gallery" to "Lưu vào Thư viện ảnh",
        "Burst: shutter held — release to stop" to "Chụp liên tiếp: đang giữ màn trập — thả ra để dừng",
        "Continuous bracket: SCAI holds the shutter until the camera has taken the whole set" to "Bracket liên tục: SCAI giữ màn trập cho đến khi máy chụp xong cả bộ",
        "Single bracket: the camera takes one frame of the set per shutter press" to "Bracket đơn: mỗi lần bấm máy chụp một khung của bộ",
        "Bracket: one press records three images" to "Bracket: một lần bấm ghi ba ảnh",
        "Camera thumbnail (low resolution). Import the file to see it in full." to "Ảnh thu nhỏ từ máy (độ phân giải thấp). Nhập tệp để xem đầy đủ.",
        "The camera provides no thumbnail for this file." to "Máy ảnh không cung cấp ảnh thu nhỏ cho tệp này.",
        "Already saved on this phone" to "Đã lưu trên điện thoại này",
        // Monitoring tools (STEP 6)
        "RGB Histogram" to "Histogram RGB", "Scopes measure" to "Biểu đồ đo", "displayed image" to "hình đang hiển thị",
        "camera signal" to "tín hiệu máy ảnh", "Manage LUTs" to "Quản lý LUT", "Delete LUT" to "Xóa LUT", "LUT deleted" to "Đã xóa LUT",
        "LUTs are validated when imported and stored only on this phone." to "LUT được kiểm tra khi nhập và chỉ lưu trên điện thoại này.",
        "Crushed black" to "Đen bệt", "Near black" to "Gần đen", "Mid grey (18 %)" to "Xám trung tính (18 %)", "Skin / +1 stop" to "Da / +1 stop",
        "Near clip" to "Gần cháy", "Clipped" to "Cháy sáng", "Overlays" to "Lớp phủ", "Diagonals" to "Đường chéo",
        "Digital magnification %s×" to "Phóng to kỹ thuật số %s×",
        "For S-Log3/HLG, SCAI converts only the tone curve to Rec.709, not the colour gamut. Use a LUT for accurate colour conversion." to
            "Với S-Log3/HLG, SCAI chỉ chuyển đường cong tông về Rec.709, không chuyển gam màu. Dùng LUT để chuyển màu chính xác.",
        "Scopes and overlays are computed from the actual live view pixels at the processing resolution (Settings → Monitoring). Remote live view is a compressed 8-bit preview, so treat readings as a guide; USB Streaming/HDMI gives the most accurate signal." to
            "Biểu đồ và lớp phủ được tính từ điểm ảnh live view thực ở độ phân giải xử lý (Cài đặt → Giám sát). Live view từ xa là ảnh xem trước 8-bit đã nén, nên chỉ dùng số đo để tham khảo; USB Streaming/HDMI cho tín hiệu chính xác nhất.",
        // Monitor
        "No camera" to "Chưa có máy ảnh", "Full screen" to "Toàn màn hình", "Monitoring tools" to "Công cụ giám sát",
        "Focus Peaking" to "Focus Peaking", "Zebra" to "Zebra", "False Color" to "False Color", "Waveform" to "Waveform",
        "Histogram" to "Histogram", "Vectorscope" to "Vectorscope", "RGB Parade" to "RGB Parade", "Grid" to "Lưới",
        "Focus assist" to "Hỗ trợ lấy nét", "Video source" to "Nguồn hình", "Video device" to "Thiết bị video",
        "Magnified %s×" to "Phóng to %s×", "live view resolution limits detail" to "độ chi tiết giới hạn bởi độ phân giải live view",
        "Exposure" to "Phơi sáng", "Audio" to "Âm thanh", "No USB audio input" to "Không có đầu vào âm thanh USB",
        "vs 18%% grey (%s, average of linear light)" to "so với xám 18%% (%s, trung bình ánh sáng tuyến tính)", "Avg" to "TB", "Clip" to "Cháy", "Crush" to "Bệt",
        "Exposure & focus" to "Phơi sáng & lấy nét", "Exposure meter" to "Đo sáng", "Zebra level" to "Mức zebra",
        "Low zebra (shadows)" to "Zebra vùng tối", "Peaking sensitivity" to "Độ nhạy peaking", "False colour opacity" to "Độ đậm false color",
        "Scopes" to "Biểu đồ", "Audio meters" to "Đồng hồ âm thanh", "Luma" to "Luma", "RGB" to "RGB", "Guides" to "Đường dẫn",
        "Safe areas" to "Vùng an toàn", "Center mark" to "Dấu tâm", "Aspect" to "Tỷ lệ", "Anamorphic" to "Anamorphic",
        "Mirror" to "Lật ngang", "Rotate 90°" to "Xoay 90°", "Info bar" to "Thanh thông tin", "Colour" to "Màu", "Input" to "Đầu vào",
        "LUT" to "LUT", "Import LUT" to "Nhập LUT", "LUT intensity" to "Cường độ LUT", "Aspect guide" to "Khung tỷ lệ",
        "Anamorphic desqueeze" to "Giải nén anamorphic", "Input profile" to "Hồ sơ màu đầu vào",
        "Thirds" to "Một phần ba", "Quarters" to "Một phần tư", "Crosshair" to "Chữ thập",
        "For S-Log3/HLG, SCAI converts only the tone curve to Rec.709, not the colour gamut. Use a LUT for accurate colour conversion." to
            "Với S-Log3/HLG, SCAI chỉ chuyển đường cong tông sang Rec.709, không chuyển gam màu. Hãy dùng LUT để chuyển màu chính xác.",
        "Scopes and overlays are computed from the actual live view pixels at the processing resolution (Settings → Monitoring). Remote live view is a compressed 8-bit preview, so treat readings as a guide; USB Streaming/HDMI gives the most accurate signal." to
            "Biểu đồ và lớp phủ được tính từ điểm ảnh live view thật ở độ phân giải xử lý (Cài đặt → Giám sát). Live view từ xa là ảnh xem trước 8-bit đã nén nên chỉ mang tính tham khảo; USB Streaming/HDMI cho tín hiệu chính xác nhất.",
        "Camera live view (USB / Wi-Fi remote)" to "Live view từ máy ảnh (USB / Wi-Fi)",
        "this phone does not report external camera (UVC) support" to "điện thoại này không báo hỗ trợ camera ngoài (UVC)",
        "Camera is in MTP mode" to "Máy ảnh đang ở chế độ MTP",
        "Live view needs \"PC Remote\" (control) or \"USB Streaming\" (video) as the camera's USB connection mode. You can still import photos and videos in Library." to
            "Live view cần chế độ USB \"PC Remote\" (điều khiển) hoặc \"USB Streaming\" (video) trên máy ảnh. Bạn vẫn có thể nhập ảnh và video ở Thư viện.",
        "Waiting for video…" to "Đang chờ hình…", "Starting the camera's live view." to "Đang khởi động live view của máy ảnh.",
        "No live view on this connection" to "Kết nối này không có live view", "This camera/connection does not provide live view." to "Máy ảnh/kết nối này không cung cấp live view.",
        "No video source" to "Chưa có nguồn hình",
        "Connect a camera (USB PC Remote or Wi-Fi) in Connect, or plug in a camera in USB Streaming mode / an HDMI capture card and choose it as the video source." to
            "Kết nối máy ảnh (USB PC Remote hoặc Wi-Fi) ở tab Kết nối, hoặc cắm máy ảnh ở chế độ USB Streaming / capture card HDMI rồi chọn làm nguồn hình.",
        "Choose video source" to "Chọn nguồn hình",
        "Phone rear camera" to "Camera sau của điện thoại", "Phone front camera" to "Camera trước của điện thoại",
        // Control
        "Remote control unavailable" to "Không điều khiển từ xa được",
        "This connection (%s) does not allow camera settings to be changed. Use USB \"PC Remote\" or Wi-Fi remote shooting." to
            "Kết nối này (%s) không cho phép đổi cài đặt máy ảnh. Hãy dùng USB \"PC Remote\" hoặc chụp từ xa qua Wi-Fi.",
        "Connect a camera in the Connect tab. Settings appear here exactly as the camera reports them." to
            "Kết nối máy ảnh ở tab Kết nối. Cài đặt hiển thị đúng như máy ảnh báo về.",
        "Focus" to "Lấy nét", "File" to "Tệp", "White balance & colour" to "Cân bằng trắng & màu", "Shooting" to "Chụp",
        "Image & recording" to "Ảnh & quay", "All other camera properties" to "Các thuộc tính khác của máy ảnh",
        "Only settings reported by the connected camera are shown. Locked tiles are read-only in the camera's current mode (e.g. aperture in S mode). Changes are sent to the camera and the tile updates when the camera confirms." to
            "Chỉ hiển thị cài đặt mà máy ảnh báo về. Ô bị khóa là chỉ đọc ở chế độ hiện tại (ví dụ khẩu độ ở chế độ S). Thay đổi được gửi tới máy ảnh và ô cập nhật khi máy ảnh xác nhận.",
        "Focused" to "Đã lấy nét", "Focusing" to "Đang lấy nét", "No focus" to "Không lấy nét được", "AF idle" to "AF chờ",
        "Tap the preview to focus there" to "Chạm vào ảnh xem trước để lấy nét", "Autofocus" to "Lấy nét tự động",
        "Hold to focus (half-press). Tap the preview for touch AF." to "Giữ để lấy nét (nhấn nửa). Chạm ảnh xem trước để lấy nét chạm.",
        "Manual focus drive" to "Lấy nét tay từ xa", "Near · Far" to "Gần · Xa", "Near, fine step" to "Gần, bước nhỏ", "Near, large step" to "Gần, bước lớn",
        "Far, fine step" to "Xa, bước nhỏ", "Far, large step" to "Xa, bước lớn",
        "Works when the camera is in MF or DMF. Large steps move ~7× faster." to "Hoạt động khi máy ảnh ở MF hoặc DMF. Bước lớn nhanh hơn ~7 lần.",
        "Manual focus drive is not available on this connection. Use the focus ring on the lens, or connect over USB PC Remote." to
            "Kết nối này không hỗ trợ lấy nét tay từ xa. Hãy dùng vòng lấy nét trên ống kính hoặc kết nối USB PC Remote.",
        "Touch AF is not reported for this camera/connection." to "Máy ảnh/kết nối này không báo hỗ trợ lấy nét chạm.",
        "ISO" to "ISO", "Shutter speed" to "Tốc độ màn trập", "Aperture" to "Khẩu độ", "Exposure compensation" to "Bù phơi sáng",
        "Exposure mode" to "Chế độ phơi sáng", "White balance" to "Cân bằng trắng", "Colour temperature" to "Nhiệt độ màu",
        "Metering" to "Đo sáng", "Focus mode" to "Chế độ lấy nét", "Drive mode" to "Chế độ chụp", "File format / quality" to "Định dạng / chất lượng",
        "Image size" to "Kích thước ảnh", "Aspect ratio" to "Tỷ lệ khung hình", "Still image save destination" to "Nơi lưu ảnh",
        "Flash mode" to "Chế độ flash", "Shooting mode" to "Chế độ chụp", "Self-timer" to "Hẹn giờ", "Transfer size" to "Kích thước truyền",
        "Movie quality" to "Chất lượng video", "Movie file format" to "Định dạng tệp video", "Picture effect" to "Hiệu ứng ảnh",
        // Capture
        "Live view appears here when a camera is connected" to "Live view hiện ở đây khi đã kết nối máy ảnh",
        "Photo" to "Ảnh", "Video" to "Video", "Self-timer %d s" to "Hẹn giờ %d giây", "Hold the shutter for burst shooting" to "Giữ nút chụp để chụp liên tiếp",
        "Bluetooth remote: shutter only — no image transfer over Bluetooth" to "Điều khiển Bluetooth: chỉ bấm chụp — không truyền ảnh qua Bluetooth",
        "Last capture" to "Ảnh vừa chụp", "Auto Transfer" to "Tự động truyền", "Resume transfers" to "Tiếp tục truyền", "Pause transfers" to "Tạm dừng truyền",
        "Saved" to "Đã lưu", "Active" to "Đang chạy", "Remaining" to "Còn lại", "Failed" to "Lỗi",
        "Paused: card imports wait. Photos captured remotely are still received so the camera buffer never blocks." to
            "Đã tạm dừng: việc nhập từ thẻ sẽ chờ. Ảnh chụp từ xa vẫn được nhận để bộ đệm máy ảnh không bị nghẽn.",
        "Gallery" to "Thư viện ảnh", "SCAI library (private)" to "Thư viện SCAI (riêng)", "Folder" to "Thư mục", "JPEG only" to "Chỉ JPEG",
        "RAW only" to "Chỉ RAW", "RAW + JPEG" to "RAW + JPEG", "Optimized preview" to "Bản xem tối ưu", "Originals" to "Tệp gốc",
        "Each capture is pulled from the camera as the original file (JPEG, HEIF, RAW or RAW+JPEG as set on the camera) and saved only after size and format verification." to
            "Mỗi ảnh được lấy từ máy ảnh dưới dạng tệp gốc (JPEG, HEIF, RAW hoặc RAW+JPEG theo cài đặt máy) và chỉ được lưu sau khi kiểm tra kích thước và định dạng.",
        "Photos taken with the camera's own shutter button are also transferred while connected." to "Ảnh chụp bằng nút trên máy ảnh cũng được truyền khi đang kết nối.",
        "Movies cannot be transferred in PC Remote mode; they stay on the card. Switch the camera to MTP to import them with verification." to
            "Ở chế độ PC Remote không truyền được video; video nằm trên thẻ. Chuyển máy ảnh sang MTP để nhập có kiểm chứng.",
        "This camera sends the original-size JPEG after each shot." to "Máy ảnh này gửi JPEG kích thước gốc sau mỗi lần chụp.",
        "This camera only offers a reduced 2 MP postview over Wi-Fi; it is saved and clearly labelled. The original stays on the card." to
            "Máy ảnh này chỉ gửi bản xem 2 MP qua Wi-Fi; bản này được lưu và ghi rõ. Tệp gốc vẫn nằm trên thẻ.",
        "RAW files cannot be transferred over the Wi-Fi Remote API (Sony limitation)." to "Không thể truyền RAW qua Wi-Fi Remote API (giới hạn của Sony).",
        "MTP mode: remote shutter is unavailable. New files written to the card while connected are imported automatically if Auto Transfer is on." to
            "Chế độ MTP: không chụp từ xa được. Tệp mới ghi lên thẻ khi đang kết nối sẽ được tự động nhập nếu bật Tự động truyền.",
        "No camera connected. Connect over USB (PC Remote) for full-quality direct saving, or over Wi-Fi." to
            "Chưa kết nối máy ảnh. Kết nối USB (PC Remote) để lưu trực tiếp chất lượng gốc, hoặc qua Wi-Fi.",
        "Saved & verified" to "Đã lưu & kiểm chứng", "Reduced postview — original stays on the card" to "Bản xem thu nhỏ — tệp gốc vẫn trên thẻ",
        // Library
        "On phone" to "Trên điện thoại", "On camera" to "Trên máy ảnh", "Transfers" to "Truyền tệp", "SCAI" to "SCAI", "All on device" to "Tất cả trên máy",
        "Photos" to "Ảnh", "RAW" to "RAW", "Videos" to "Video", "Favourites" to "Yêu thích", "Sort" to "Sắp xếp", "All albums" to "Tất cả album",
        "%d items · %s · %s free on device" to "%d mục · %s · còn trống %s", "No photos or videos yet" to "Chưa có ảnh hoặc video",
        "Photos captured or imported with SCAI appear here after they are saved and verified." to "Ảnh chụp hoặc nhập bằng SCAI hiện ở đây sau khi đã lưu và kiểm chứng.",
        "Cancel selection" to "Bỏ chọn", "Select all" to "Chọn tất cả", "Favourite" to "Yêu thích", "Add to album" to "Thêm vào album",
        "Export to folder" to "Xuất ra thư mục", "Sort by" to "Sắp xếp theo", "Newest first" to "Mới nhất", "Oldest first" to "Cũ nhất",
        "Name" to "Tên", "Largest first" to "Lớn nhất", "New album…" to "Album mới…", "New album" to "Album mới", "Search file names" to "Tìm tên tệp",
        "Private" to "Riêng", "Embedded RAW preview — the original RAW file is unchanged" to "Ảnh xem nhúng trong RAW — tệp RAW gốc không đổi",
        "Card browsing unavailable" to "Không duyệt thẻ được",
        "Connect the camera over USB with the USB connection mode set to MTP (file transfer), or use a Wi-Fi camera that supports contents transfer. In PC Remote mode only new captures are transferred." to
            "Kết nối máy ảnh qua USB với chế độ MTP (truyền tệp), hoặc dùng máy ảnh Wi-Fi hỗ trợ truyền nội dung. Ở chế độ PC Remote chỉ ảnh mới chụp được truyền.",
        "Reading the memory card…" to "Đang đọc thẻ nhớ…", "%d files on the card" to "%d tệp trên thẻ", "Import all" to "Nhập tất cả",
        "%d selected" to "Đã chọn %d", "Import" to "Nhập", "Pause" to "Tạm dừng", "Resume" to "Tiếp tục", "Retry failed" to "Thử lại mục lỗi",
        "No transfers yet" to "Chưa có lượt truyền nào", "Captures and imports appear here with their verification result." to "Ảnh chụp và tệp nhập hiện ở đây kèm kết quả kiểm chứng.",
        "Pending" to "Đang chờ", "Completed & history" to "Đã xong & lịch sử", "Receiving" to "Đang nhận", "Verifying" to "Đang kiểm tra",
        "Duplicate" to "Trùng lặp", "Skipped" to "Bỏ qua", "Cancelled" to "Đã hủy", "Remote capture" to "Chụp từ xa", "Card import" to "Nhập từ thẻ",
        "Auto import" to "Tự động nhập", "Recorded movie" to "Video đã quay", "Already saved" to "Đã lưu trước đó",
        "Identical file already saved" to "Tệp giống hệt đã được lưu", "Filtered: JPEG-only transfer" to "Đã lọc: chỉ truyền JPEG",
        "Filtered: RAW-only transfer" to "Đã lọc: chỉ truyền RAW", "Video transfer is turned off" to "Đã tắt truyền video",
        "Size" to "Dung lượng", "Type" to "Loại", "Location" to "Vị trí", "Dimensions" to "Kích thước", "Duration" to "Thời lượng",
        "Resolution" to "Độ phân giải", "Frame rate" to "Tốc độ khung hình", "Bit rate" to "Bitrate", "Container" to "Định dạng", "Recorded" to "Ngày quay",
        "Camera" to "Máy ảnh", "Lens" to "Ống kính", "Captured" to "Thời điểm chụp", "Shutter" to "Màn trập", "Exposure comp." to "Bù sáng",
        "Focal length" to "Tiêu cự", "Pixels" to "Điểm ảnh", "Transferred from" to "Truyền từ", "Note" to "Ghi chú",
        // Connect
        "Connecting…" to "Đang kết nối…", "Reconnecting (attempt %d of %d)" to "Đang kết nối lại (lần %d/%d)", "Connected for" to "Thời gian kết nối", "Connected" to "Đã kết nối", "Reconnects" to "Kết nối lại", "Model" to "Mẫu máy",
        "Bluetooth remote (experimental)" to "Điều khiển Bluetooth (thử nghiệm)", 
        "Recording settings" to "Cài đặt quay", "Standby" to "Chờ", "Starting…" to "Đang bắt đầu…", "Stopping…" to "Đang dừng…", "Recording unavailable" to "Không thể quay", "Confirmed by the camera" to "Máy ảnh đã xác nhận", "Waiting for the camera to confirm" to "Đang chờ máy ảnh xác nhận", "REC (not confirmed)" to "REC (chưa xác nhận)", "Standby (not confirmed)" to "Chờ (chưa xác nhận)", "Focus assistance" to "Hỗ trợ lấy nét", "AF tracking sensitivity" to "Độ nhạy bám nét AF", "Recording setting (resolution / frame rate / bitrate)" to "Cài đặt quay (độ phân giải / tốc độ khung hình / bitrate)", "Picture profile" to "Picture profile", "Still" to "Ảnh tĩnh", "Movie" to "Phim", "S&Q (slow & quick)" to "S&Q (chậm & nhanh)", "High frame rate" to "Tốc độ khung hình cao", 
        "Metering & dynamic range" to "Đo sáng & dải động", "Drive" to "Chế độ chụp", "Exposure index (EI)" to "Chỉ số phơi sáng (EI)", "Focus area" to "Vùng lấy nét", "WB shift A–B" to "Dịch WB A–B", "WB shift G–M" to "Dịch WB G–M", "Metering mode" to "Chế độ đo sáng", "DRO / Auto HDR" to "DRO / HDR tự động", "Previous value" to "Giá trị trước", "Next value" to "Giá trị sau", "Not offered by this camera: %s" to "Máy ảnh này không có: %s", "Disabled by the camera in its current mode" to "Máy ảnh đã tắt mục này ở chế độ hiện tại", "The camera does not allow changing this now" to "Máy ảnh không cho thay đổi mục này lúc này", "Choose colour-temperature white balance to set Kelvin" to "Chọn cân bằng trắng theo nhiệt độ màu để đặt Kelvin", "Auto — turn Auto off to choose a value" to "Tự động — tắt Auto để chọn giá trị", "Single shooting" to "Chụp đơn", "Continuous shooting" to "Chụp liên tiếp", "Exposure bracketing" to "Bù trừ phơi sáng", "White balance bracketing" to "Bù trừ cân bằng trắng", "DRO bracketing" to "Bù trừ DRO", "Other modes reported by the camera" to "Chế độ khác do máy ảnh báo", 
        "Show overlays" to "Hiện lớp phủ", "Fill screen" to "Lấp đầy màn hình", "Fit whole frame" to "Hiển thị toàn khung", "Overlays" to "Lớp phủ", "Diagonals" to "Đường chéo", "Focus indicators" to "Chỉ báo lấy nét", "Layout" to "Bố cục", "Fit" to "Vừa khung", "Fill" to "Lấp đầy", "Guide opacity" to "Độ mờ đường kẻ", "Grid columns" to "Số cột lưới", "Grid rows" to "Số hàng lưới", "Square grid rows" to "Số hàng lưới vuông", "Rule of thirds" to "Quy tắc một phần ba", "Square" to "Ô vuông", "Custom" to "Tùy chỉnh", "Restart" to "Khởi động lại", "Live view stopped" to "Live view đã dừng", "Live view interrupted" to "Live view bị gián đoạn", "Lens zoom in" to "Zoom ống kính vào", "Lens zoom out" to "Zoom ống kính ra", "Reconnecting…" to "Đang kết nối lại…", "No video from the camera" to "Máy ảnh không gửi hình", "Reconnecting (attempt %d)" to "Đang kết nối lại (lần %d)", "No camera connected" to "Chưa kết nối máy ảnh",
        "Choose USB, Wi-Fi or Bluetooth below." to "Chọn USB, Wi-Fi hoặc Bluetooth bên dưới.", "Signal" to "Tín hiệu", "Link" to "Liên kết",
        "Quality" to "Chất lượng", "Transfer" to "Truyền", "Battery" to "Pin", "Excellent" to "Rất tốt", "Good" to "Tốt", "Fair" to "Khá", "Poor" to "Yếu", "Unknown" to "Chưa rõ",
        "USB-C" to "USB-C", "Allow USB access" to "Cho phép truy cập USB", "No Sony camera on USB" to "Chưa có máy ảnh Sony qua USB",
        "This device does not report USB host support, so cameras cannot be connected by cable." to "Thiết bị này không báo hỗ trợ USB host nên không thể kết nối máy ảnh bằng cáp.",
        "Connect with a USB-C data cable. On the camera set the USB connection mode: \"PC Remote\" for control, shooting and direct transfer; \"MTP\" to import from the card; \"USB Streaming\" for video monitoring." to
            "Dùng cáp USB-C truyền dữ liệu. Trên máy ảnh chọn chế độ kết nối USB: \"PC Remote\" để điều khiển, chụp và truyền trực tiếp; \"MTP\" để nhập từ thẻ; \"USB Streaming\" để giám sát video.",
        "USB gives the most reliable control and the fastest original-file transfer. Avoid USB hubs and charge-only cables. If Android shows \"Use USB for\", keep \"File transfer\" selected." to
            "USB cho điều khiển ổn định nhất và truyền tệp gốc nhanh nhất. Tránh hub USB và cáp chỉ sạc. Nếu Android hỏi \"Dùng USB để\", hãy giữ \"Truyền tệp\".",
        "Current network" to "Mạng hiện tại", "Not connected to Wi-Fi" to "Chưa kết nối Wi-Fi", "Wi-Fi connected" to "Đã kết nối Wi-Fi",
        "Find cameras" to "Tìm máy ảnh", "No cameras found yet" to "Chưa tìm thấy máy ảnh",
        "On the camera start \"Ctrl w/ Smartphone\" (older models) or \"PC Remote\" over Wi-Fi, join its network, then search." to
            "Trên máy ảnh bật \"Ctrl w/ Smartphone\" (đời cũ) hoặc \"PC Remote\" qua Wi-Fi, vào mạng của máy ảnh rồi tìm.",
        "Connect by address" to "Kết nối theo địa chỉ", "Probe" to "Dò", "Join the camera's Wi-Fi" to "Vào Wi-Fi của máy ảnh",
        "Password (shown on the camera)" to "Mật khẩu (hiện trên máy ảnh)", "Join network" to "Vào mạng",
        "Android will ask you to approve the connection. SCAI binds its traffic to this network, because camera networks have no internet." to
            "Android sẽ hỏi bạn chấp thuận kết nối. SCAI gắn lưu lượng vào mạng này vì mạng của máy ảnh không có internet.",
        "Newer cameras (2020+) with \"Access Authentication\" enabled only accept Sony's licensed SDK over Wi-Fi. Turn access authentication off for PC Remote over Wi-Fi, or use USB." to
            "Máy ảnh đời mới (2020+) bật \"Xác thực truy cập\" chỉ chấp nhận SDK có bản quyền của Sony qua Wi-Fi. Hãy tắt xác thực truy cập để dùng PC Remote qua Wi-Fi, hoặc dùng USB.",
        "This device has no Bluetooth LE." to "Thiết bị không có Bluetooth LE.", "Bluetooth remote" to "Điều khiển Bluetooth",
        "No cameras found" to "Không tìm thấy máy ảnh",
        "On the camera: Network → Bluetooth → Pairing, and turn on \"Bluetooth Rmt Ctrl\"." to "Trên máy ảnh: Mạng → Bluetooth → Ghép nối, và bật \"Bluetooth Rmt Ctrl\".",
        "Pairing…" to "Đang ghép nối…", "Remote" to "Điều khiển", "AF" to "AF", "Record" to "Quay", "Focus near" to "Nét gần", "Focus far" to "Nét xa",
        "Zoom in" to "Phóng to", "Zoom out" to "Thu nhỏ", "Bluetooth → Wi-Fi handoff (experimental)" to "Chuyển Bluetooth → Wi-Fi (thử nghiệm)",
        "The camera shared its Wi-Fi details over Bluetooth." to "Máy ảnh đã gửi thông tin Wi-Fi qua Bluetooth.",
        "Bluetooth can release the shutter, start/stop recording and drive focus/zoom. It cannot carry live view or images; use Wi-Fi or USB for those." to
            "Bluetooth có thể bấm chụp, bắt đầu/dừng quay và điều khiển lấy nét/zoom. Bluetooth không truyền live view hay ảnh; hãy dùng Wi-Fi hoặc USB.",
        "Could not read the camera's settings. The values shown are the last ones read and may be out of date." to "Không đọc được thông số của máy ảnh. Các giá trị đang hiển thị là lần đọc gần nhất và có thể không còn đúng.",
        "Diagnostics" to "Chẩn đoán", "Copy report" to "Sao chép báo cáo", "Export diagnostics" to "Xuất dữ liệu chẩn đoán", "No events yet." to "Chưa có sự kiện.",
        "External camera (UVC) support" to "Hỗ trợ camera ngoài (UVC)", "SCAI recovered from a crash" to "SCAI đã khôi phục sau sự cố",
        "Camera compatibility" to "Tương thích máy ảnh", "Search model (e.g. FX30, α7 IV)" to "Tìm mẫu máy (vd. FX30, α7 IV)",
        "Capabilities below come from Sony's documentation and protocol research. SCAI has not yet been verified with physical cameras: every entry is expected, not tested, until a hardware test is recorded." to
            "Khả năng bên dưới dựa trên tài liệu của Sony và nghiên cứu giao thức. SCAI chưa được kiểm chứng với máy ảnh thật: mọi mục là dự kiến, chưa kiểm thử, cho đến khi có kết quả thử trên phần cứng.",
        "Not yet verified" to "Chưa kiểm chứng", "Documented" to "Theo tài liệu", "Unsupported" to "Không hỗ trợ",
        "Connected camera" to "Máy ảnh đang kết nối", "%d models in the database" to "%d mẫu máy trong cơ sở dữ liệu", "Connections" to "Kết nối", "Firmware" to "Phần mềm",
        "Fully supported" to "Dùng được", "Partially supported" to "Dùng được một phần", "Unsupported by the camera" to "Máy ảnh không hỗ trợ",
        "Unsupported by Android or the protocol" to "Android hoặc giao thức không hỗ trợ",
        "Could not connect over USB" to "Không kết nối được qua USB", "Could not connect over Wi-Fi" to "Không kết nối được qua Wi-Fi",
        "Camera disconnected" to "Máy ảnh đã ngắt kết nối", "Connection lost" to "Mất kết nối", "USB access not allowed" to "Chưa được phép truy cập USB",
        "Not on the camera's Wi-Fi" to "Chưa vào Wi-Fi của máy ảnh", "Could not join the camera's Wi-Fi" to "Không vào được Wi-Fi của máy ảnh",
        "Opening USB connection" to "Đang mở kết nối USB", "Starting remote control" to "Đang khởi động điều khiển từ xa", "Reading memory card" to "Đang đọc thẻ nhớ",
        "Tap \"Allow USB access\" and choose Allow when Android asks." to "Chạm \"Cho phép truy cập USB\" và chọn Cho phép khi Android hỏi.",
        "USB · PC Remote" to "USB · PC Remote", "USB · MTP (file transfer)" to "USB · MTP (truyền tệp)", "Wi-Fi · Remote API" to "Wi-Fi · Remote API", "Wi-Fi · PC Remote" to "Wi-Fi · PC Remote",
        // Settings
        "Transfer automatically after capture" to "Tự động truyền sau khi chụp", "Files the camera produces are saved straight to this phone" to "Tệp máy ảnh tạo ra được lưu thẳng vào điện thoại",
        "Over Wi-Fi" to "Qua Wi-Fi", "Over USB" to "Qua USB", "File types" to "Loại tệp", "Original file" to "Tệp gốc",
        "Byte-for-byte originals at full resolution and quality." to "Tệp gốc nguyên vẹn từng byte, đủ độ phân giải và chất lượng.",
        "Saves a 2048 px JPEG copy with EXIF instead of the original (explicitly named _preview). RAW files are not kept in this mode; originals stay on the camera card." to
            "Lưu bản JPEG 2048 px kèm EXIF thay cho tệp gốc (tên có đuôi _preview). Chế độ này không giữ RAW; tệp gốc vẫn trên thẻ máy ảnh.",
        "Transfer videos" to "Truyền video", "Original movie files, never re-encoded" to "Tệp video gốc, không mã hóa lại",
        "Import new card files automatically" to "Tự động nhập tệp mới trên thẻ", "MTP mode: watches the card and imports new photos/videos" to "Chế độ MTP: theo dõi thẻ và nhập ảnh/video mới",
        "Camera save destination" to "Nơi lưu trên máy ảnh", "Phone + camera card (recommended: keeps a backup)" to "Điện thoại + thẻ máy ảnh (khuyên dùng: giữ bản sao)",
        "Phone only" to "Chỉ điện thoại", "Phone + camera card" to "Điện thoại + thẻ máy ảnh", "Automatic retries" to "Số lần tự thử lại", "Pause transfer queue" to "Tạm dừng hàng đợi truyền",
        "Storage destination" to "Nơi lưu trữ", "SCAI private" to "SCAI riêng",
        "Visible in Google Photos and gallery apps (Pictures / Movies). Also shown in the SCAI Library." to "Hiện trong Google Photos và ứng dụng thư viện ảnh (Pictures / Movies). Cũng hiện trong Thư viện SCAI.",
        "Kept in SCAI's own storage, hidden from gallery apps. Removed if SCAI is uninstalled." to "Lưu trong bộ nhớ riêng của SCAI, ẩn khỏi ứng dụng thư viện ảnh. Bị xóa khi gỡ SCAI.",
        "Saved into a folder you chose (SD card, USB drive or cloud folder via the system picker)." to "Lưu vào thư mục bạn chọn (thẻ SD, ổ USB hoặc thư mục đám mây qua trình chọn của hệ thống).",
        "Album folder" to "Thư mục album", "Chosen folder" to "Thư mục đã chọn", "Monitoring" to "Giám sát", "Processing resolution" to "Độ phân giải xử lý",
        "Higher is sharper but uses more power. Scopes always use the frame being shown." to "Cao hơn thì nét hơn nhưng tốn pin hơn. Biểu đồ luôn dùng khung hình đang hiển thị.",
        "Signal format (video devices)" to "Định dạng tín hiệu (thiết bị video)", "Signal format" to "Định dạng tín hiệu", "Automatic" to "Tự động",
        "BT.709 · legal 16–235" to "BT.709 · giới hạn 16–235", "BT.709 · full range" to "BT.709 · toàn dải", "BT.601 · full range" to "BT.601 · toàn dải",
        "Restore monitoring defaults" to "Khôi phục mặc định giám sát", "Interface & accessibility" to "Giao diện & trợ năng", "Glass intensity" to "Độ trong của kính",
        "Reduce transparency" to "Giảm độ trong suốt", "Solid surfaces for maximum legibility" to "Bề mặt đặc để dễ đọc nhất", "Reduce motion" to "Giảm chuyển động",
        "Also follows Android's \"Remove animations\"" to "Cũng theo tùy chọn \"Xóa hiệu ứng động\" của Android", "Haptic feedback" to "Phản hồi rung",
        "Keep screen on while SCAI is open" to "Giữ màn hình sáng khi mở SCAI", "Half-press before capture (Wi-Fi)" to "Nhấn nửa trước khi chụp (Wi-Fi)",
        "Language" to "Ngôn ngữ", "System default" to "Theo hệ thống", "Application" to "Ứng dụng", "App version" to "Phiên bản ứng dụng",
        "Permissions" to "Quyền", "Open Android app settings" to "Mở cài đặt ứng dụng Android", "SCAI Library" to "Thư viện SCAI",
        "%d items saved through SCAI this session" to "%d mục đã lưu qua SCAI trong phiên này",
        "Remote control, transfer and monitoring follow Sony's documented and community-documented protocols. This build has not yet been validated with physical cameras — see the compatibility list in Connect → Info." to
            "Điều khiển, truyền tệp và giám sát dựa trên giao thức được Sony và cộng đồng mô tả. Bản này chưa được kiểm chứng với máy ảnh thật — xem danh sách tương thích ở Kết nối → Thông tin.",
        // Toasts
        "Connect a camera first" to "Hãy kết nối máy ảnh trước", "Nothing new to import" to "Không có gì mới để nhập",
        "Diagnostic report copied" to "Đã sao chép báo cáo chẩn đoán", "Monitoring settings restored" to "Đã khôi phục cài đặt giám sát",
        "Turn on Bluetooth first." to "Hãy bật Bluetooth trước.", "Bluetooth permission is needed to find the camera." to "Cần quyền Bluetooth để tìm máy ảnh.",
        // Phase 08: remote shooting & media
        "Organise by date" to "Sắp xếp theo ngày", "One subfolder per day of capture (yyyy-MM-dd)" to "Mỗi ngày chụp một thư mục con (năm-tháng-ngày)",
        "Delete from camera" to "Xóa trên máy ảnh", "Delete %d file(s) from the camera's card?" to "Xóa %d tệp trên thẻ nhớ máy ảnh?",
        "The files are removed from the memory card in the camera. This cannot be undone. Copies already saved on this phone are kept." to
            "Các tệp sẽ bị xóa khỏi thẻ nhớ trong máy ảnh và không thể khôi phục. Bản đã lưu trên điện thoại vẫn được giữ nguyên.",
        "Checking which files are saved on this phone…" to "Đang kiểm tra tệp nào đã lưu trên điện thoại…",
        "All of them are saved on this phone" to "Tất cả đã được lưu trên điện thoại",
        "%d of them are NOT saved on this phone" to "%d tệp CHƯA được lưu trên điện thoại",
        // Notices from the camera and the transfer engine (sentence by sentence; see I18n.translate)
        "Auto Transfer is off" to "Tự động truyền đang tắt", "Auto Transfer is off over USB" to "Tự động truyền qua USB đang tắt",
        "Auto Transfer is off over Wi-Fi" to "Tự động truyền qua Wi-Fi đang tắt", "Video transfer is turned off" to "Truyền video đang tắt",
        "Filtered: JPEG-only transfer" to "Đã lọc: chỉ truyền JPEG", "Filtered: RAW-only transfer" to "Đã lọc: chỉ truyền RAW",
        "RAW files are not kept in optimized-preview mode" to "Chế độ bản xem trước tối ưu không giữ tệp RAW",
        "The photo stays in the camera's buffer until there is room." to "Ảnh được giữ trong bộ nhớ đệm của máy ảnh cho đến khi đủ chỗ.",
        "The photo stays on the camera card." to "Ảnh vẫn nằm trên thẻ nhớ máy ảnh.", "It stays on the camera card." to "Tệp vẫn nằm trên thẻ nhớ máy ảnh.",
        "Free some space, then tap Retry." to "Hãy giải phóng dung lượng rồi chạm Thử lại.",
        "Recording started on the camera" to "Máy ảnh đã bắt đầu quay", "Recording stopped on the camera." to "Máy ảnh đã dừng quay.",
        "Movie saved to the camera card." to "Video đã được lưu trên thẻ nhớ máy ảnh.",
        "Sony PC Remote mode cannot transfer movies; switch the camera's USB mode to MTP (or use Wi-Fi contents transfer) and SCAI will import it with verification." to
            "Chế độ PC Remote của Sony không truyền được video; hãy chuyển chế độ USB của máy ảnh sang MTP (hoặc dùng truyền nội dung qua Wi-Fi), SCAI sẽ nhập và kiểm tra tệp.",
        "This camera cannot transfer movies over Wi-Fi remote control." to "Máy ảnh này không truyền được video khi điều khiển từ xa qua Wi-Fi.",
        "Recorded movie is not transferable over Wi-Fi (format not offered by the camera)." to "Không truyền được video vừa quay qua Wi-Fi (máy ảnh không cung cấp định dạng này).",
        "The camera did not deliver an image." to "Máy ảnh không gửi ảnh về.",
        "Check that the save destination includes the phone (PC) and that a card/RAM buffer is available." to
            "Hãy kiểm tra nơi lưu của máy ảnh có gồm điện thoại (PC) và máy còn thẻ nhớ hoặc bộ nhớ đệm.",
        "The camera's recording state changed." to "Trạng thái quay của máy ảnh đã thay đổi.",
        "Start or stop recording once from SCAI so it can follow the camera's REC button." to "Hãy bắt đầu hoặc dừng quay một lần từ SCAI để SCAI theo dõi được nút REC của máy ảnh.",
        "LUT deleted" to "Đã xóa LUT",
        // Phase 09 monitoring tools
        "Highlight & shadow warning" to "Cảnh báo vùng sáng & vùng tối",
        "Highlight warning" to "Cảnh báo vùng sáng",
        "Shadow warning" to "Cảnh báo vùng tối",
        "Solid red: at or above the highlight level. Solid blue: at or below the shadow level. Levels are percent of the live view's 8-bit luma, not of the camera's recorded signal." to
            "Tô đỏ: từ mức cảnh báo vùng sáng trở lên. Tô xanh: từ mức cảnh báo vùng tối trở xuống. Mức tính theo phần trăm độ sáng 8-bit của Live View, không phải của tín hiệu máy ảnh ghi lại.",
        "Peaking noise filter" to "Lọc nhiễu peaking",
        "Channels" to "Kênh", "Red" to "Đỏ", "Green" to "Lục", "Blue" to "Lam",
        "Red channel" to "Kênh đỏ", "Green channel" to "Kênh lục", "Blue channel" to "Kênh lam",
        "Action 90 % · Title 80 %" to "Vùng hành động 90 % · Vùng chữ 80 %",
        "Action 93 % · Title 90 %" to "Vùng hành động 93 % · Vùng chữ 90 %",
        "Custom frame (width : height)" to "Khung tùy chỉnh (rộng : cao)",
        "Guide colour" to "Màu đường kẻ",
        "Display sharpening" to "Làm nét hiển thị",
        "Sharpening changes only the picture on this screen. Tools and recorded files are not affected. It also makes live view compression noise more visible." to
            "Làm nét chỉ thay đổi hình trên màn hình này. Các công cụ đo và tệp ghi trên máy ảnh không bị ảnh hưởng. Làm nét cũng khiến nhiễu nén của Live View dễ thấy hơn.",
        "Lock screen" to "Khóa màn hình",
        "Screen locked · touch and hold to unlock" to "Đã khóa màn hình · chạm và giữ để mở khóa",
        // Phase 10 — advanced scopes and LUT library
        "Before" to "Trước", "After" to "Sau", "Before / after" to "Trước / sau", "Hue / saturation" to "Sắc độ / độ bão hòa",
        "LUT library" to "Thư viện LUT", "LUT preview" to "Xem trước LUT", "Next LUT" to "LUT tiếp theo", "Previous LUT" to "LUT trước",
        "Reset view" to "Đặt lại hiển thị", "Scope opacity" to "Độ mờ scope", "Scope position" to "Vị trí scope", "Scope size" to "Cỡ scope",
        "bottom left" to "dưới trái", "bottom right" to "dưới phải", "top left" to "trên trái", "top right" to "trên phải",
        "small" to "nhỏ", "medium" to "vừa", "large" to "lớn", "Waveform scale" to "Thang waveform", "percent" to "phần trăm",
        "8-bit codes" to "mã 8-bit", "Vectorscope zoom" to "Phóng vectorscope", "RGB Waveform" to "Waveform RGB",
        "Red waveform" to "Waveform đỏ", "Green waveform" to "Waveform xanh lá", "Blue waveform" to "Waveform xanh dương",
        "The LUT replaces SCAI's S-Log3/HLG to Rec.709 conversion; the two are never applied together." to
            "LUT thay thế bước chuyển S-Log3/HLG sang Rec.709 của SCAI; hai bước này không bao giờ áp dụng cùng lúc.",
        "Vectorscope: BT.709 Cb/Cr of the live view's 8-bit R'G'B'. Targets are the colour bars at 75 %. Hue is the angle on the scope (0° = 3 o'clock, counter-clockwise); saturation is the distance from the centre (100 % = scope edge)." to
            "Vectorscope: Cb/Cr BT.709 tính từ R'G'B' 8-bit của Live View. Các ô mục tiêu là thanh màu 75 %. Sắc độ là góc trên scope (0° = hướng 3 giờ, ngược chiều kim đồng hồ); độ bão hòa là khoảng cách từ tâm (100 % = mép scope).",
        "A .cube file does not record which camera colour space or gamma it expects. Choose LUTs made for the picture profile the camera is set to." to
            "File .cube không ghi không gian màu hay gamma mà nó cần. Hãy chọn LUT được làm cho đúng Picture Profile đang đặt trên máy ảnh.",
        "Category" to "Nhóm", "Delete this LUT?" to "Xóa LUT này?", "Imported" to "Ngày nhập", "Input range" to "Dải đầu vào",
        "LUT information" to "Thông tin LUT", "Rename" to "Đổi tên", "Rename and organise" to "Đổi tên và sắp xếp", "Save" to "Lưu",
        "Search LUTs" to "Tìm LUT", "Stored file" to "File đã lưu", "Title in file" to "Tiêu đề trong file", "e.g. S-Log3, Creative" to "ví dụ: S-Log3, Sáng tạo",
        "in use" to "đang dùng",
        "No LUTs imported yet." to "Chưa nhập LUT nào.", "No LUT matches." to "Không có LUT nào khớp.",
        "Preview on the current live view frame" to "Xem trước trên khung hình Live View hiện tại",
        "Preview on SCAI's reference chart (no live view frame)" to "Xem trước trên bảng màu tham chiếu của SCAI (chưa có khung hình Live View)",
        "LUTs are validated when imported and stored only on this phone. Deleting removes SCAI's copy, not the file you imported from." to
            "LUT được kiểm tra khi nhập và chỉ lưu trên điện thoại này. Xóa chỉ xóa bản sao của SCAI, không xóa file gốc bạn đã nhập.",
        "Only the name shown in SCAI changes; the file itself is not modified." to "Chỉ đổi tên hiển thị trong SCAI; bản thân file không bị thay đổi.",
        "SCAI's copy is removed from this phone. The file you imported from is not changed." to
            "Bản sao của SCAI sẽ bị xóa khỏi điện thoại này. File gốc bạn đã nhập không bị thay đổi.",
    )

    /**
     * Messages with variable parts (counts, file names, sizes). `{n}` inserts group n as is,
     * `{tn}` inserts group n translated. Checked after the exact table.
     */
    val patterns: List<Pair<Regex, String>> = listOf(
        Regex("Photo taken but not transferred: (.+)\\. It stays on the camera card\\.") to "Đã chụp nhưng chưa truyền ảnh: {t1}. Ảnh vẫn nằm trên thẻ nhớ máy ảnh.",
        Regex("Saved to the SCAI library because the chosen destination failed: (.+)") to "Đã lưu vào thư viện SCAI vì nơi lưu đã chọn bị lỗi: {1}",
        Regex("Resuming (\\d+) interrupted transfer\\(s\\)") to "Đang tiếp tục {1} lượt truyền bị gián đoạn",
        Regex("Not enough free space on this phone \\((.+) free, (.+) needed\\)\\.(?: (.+))?") to "Điện thoại không đủ dung lượng trống (còn {1}, cần {2}). {t3}",
        Regex("Importing (\\d+) file\\(s\\)") to "Đang nhập {1} tệp",
        Regex("Deleted (\\d+) file\\(s\\) from the camera\\.?") to "Đã xóa {1} tệp khỏi máy ảnh.",
        Regex("(\\d+) not deleted: (.+)") to "{1} tệp chưa xóa được: {2}",
        Regex("Exported (\\d+) of (\\d+) file\\(s\\)") to "Đã xuất {1}/{2} tệp",
        Regex("A photo could not be downloaded from the camera \\((.+)\\)\\. SCAI keeps retrying; it stays in the camera's buffer until then\\.") to
            "Không tải được ảnh từ máy ảnh ({1}). SCAI sẽ tiếp tục thử; ảnh vẫn nằm trong bộ nhớ đệm của máy ảnh cho đến lúc đó.",
        Regex("Movie stays on the camera card: (.+)") to "Video vẫn nằm trên thẻ nhớ máy ảnh: {1}",
        Regex("Imported (.+)") to "Đã nhập {1}",
    )
}
