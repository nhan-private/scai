package app.scai.ui

import app.scai.core.transfer.TransferManager
import org.junit.Assert.assertEquals
import org.junit.Test

/** Messages put together at runtime from several parts must still read as one Vietnamese text. */
class NoticeTranslationTest {
    private fun vi(s: String) = I18n.translate("vi", s)

    @Test fun englishIsUnchanged() = assertEquals("Copying 3 files", I18n.translate("en", "Copying 3 files"))

    @Test fun countsAndNamesAreKept() {
        assertEquals("Đang chép 3 tệp", vi("Copying 3 files"))
        assertEquals("Đang chép 1 tệp", vi("Copying 1 file"))
        assertEquals("Đang chép tiếp 2 tệp bị gián đoạn", vi("Copying 2 files again after the interruption"))
        assertEquals("Đã xóa 4 tệp khỏi thẻ nhớ", vi("Deleted 4 files from the memory card"))
        assertEquals("Đã đổi tên thành DSC00001.JPG", vi("Renamed to DSC00001.JPG"))
    }

    @Test fun twoResultsInOneMessage() = assertEquals(
        "Đã xóa 2 tệp khỏi thẻ nhớ. 1 tệp chưa xóa được. Tệp đang được bảo vệ. Bỏ bảo vệ trên máy ảnh trước.",
        vi("Deleted 2 files from the memory card. 1 file not deleted. The file is protected. Remove the protection on the camera first."))

    @Test fun whatWasBeingDoneStandsInFrontOfTheReason() {
        assertEquals("Chụp: Máy ảnh đang bận. Thử lại sau giây lát.", vi("Capture: The camera is busy. Try again in a moment."))
        // The label can be the same word in both languages.
        assertEquals("LUT: Dòng 12 phải có đúng 3 số. Hãy xuất lại LUT.", vi("LUT: Line 12 must hold exactly 3 numbers. Export the LUT again."))
        assertEquals("ISO: Máy ảnh vẫn giữ 400.", vi("ISO: The camera stayed at 400."))
    }

    @Test fun storageNoticeIsFullyTranslated() = assertEquals(
        "Điện thoại không đủ chỗ trống (còn 12 MB, cần 88 MB). Ảnh nằm chờ trong máy ảnh đến khi đủ chỗ.",
        vi("${TransferManager.NOT_ENOUGH_STORAGE} (12 MB free, 88 MB needed). The photo waits in the camera until there is room."))

    /** A two-sentence text keeps its own wording when it is added to another one. */
    @Test fun longestKnownPartIsUsed() = assertEquals(
        "Tệp nhận về bị thiếu. Tệp gốc vẫn nằm trên thẻ nhớ. Chép lại ở Thư viện → Máy ảnh.",
        vi("${TransferManager.INCOMPLETE} The original is still on the memory card. Copy it from Library → Camera."))

    @Test fun reconnectingExplainsWhatWasTried() {
        assertEquals("Mất liên lạc với máy ảnh. SCAI đã thử kết nối lại 6 lần. Kiểm tra máy ảnh rồi kết nối lại.",
            vi("Lost contact with the camera. SCAI tried to reconnect 6 times. Check the camera and connect again."))
        assertEquals("Mất liên lạc với máy ảnh. SCAI đã thử kết nối lại 6 lần và sẽ tiếp tục tìm máy ảnh khi bạn còn mở ứng dụng. Kiểm tra máy ảnh hoặc nhấn Thử lại.",
            vi("Lost contact with the camera. SCAI tried to reconnect 6 times and keeps looking for the camera while it is open. Check the camera, or press Try again."))
    }

    @Test fun cameraValuesInsideAMessage() {
        assertEquals("Máy ảnh vẫn giữ Đa điểm, chưa nhận Điểm (chuẩn).", vi("The camera kept Multi instead of Spot (standard)."))
        assertEquals("Máy ảnh tự chọn ở chế độ Video P", vi("Set by the camera in Movie P mode"))
    }

    @Test fun cameraValues() {
        fun v(s: String) = I18n.value("vi", s)
        assertEquals("Ánh sáng ngày", v("Daylight"))
        assertEquals("Hẹn giờ 10 giây, 3 ảnh", v("Self-timer 10 s ×3"))
        assertEquals("Bám nét: Rộng", v("Tracking: Wide"))
        assertEquals("Bám nét: Điểm XL", v("Tracking: Spot XL"))
        assertEquals("Bám nét: đang tìm", v("Tracking: acquiring"))
        assertEquals("Tùy chỉnh 6", v("Custom Look 6"))
        assertEquals("Liên tục Hi-Live", v("Continuous Hi-Live"))
        assertEquals("Bracket từng ảnh 1.0 EV, 2 ảnh (+)", v("Bracket S 1.0 EV ×2 (+)"))
        for (same in listOf("1/50", "F2.8", "5500K", "AF-C", "ISO AUTO", "PP8", "RAW", "+0.3")) assertEquals(same, v(same))
        assertEquals("Daylight", I18n.value("en", "Daylight"))
    }

    /** Rows that 0.6.7 and earlier wrote into the transfer list. */
    @Test fun textsStoredByOlderVersions() {
        assertEquals("Đang tắt lưu qua USB", vi("Auto Transfer is off over USB"))
        assertEquals("Đang thử lại.", vi("Retrying: USB read timed out or failed"))
    }

    /** Whatever the app does not know is shown as it is, never dropped. */
    @Test fun unknownTextStays() = assertEquals("Something else happened", vi("Something else happened"))
}
