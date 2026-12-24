package app.scai.ui

import app.scai.core.transfer.TransferManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Transfer and camera notices are built at runtime; Vietnamese must still read naturally. */
class NoticeTranslationTest {
    private fun vi(s: String) = I18n.translate("vi", s)

    @Test fun englishIsUnchanged() = assertEquals("Importing 3 file(s)", I18n.translate("en", "Importing 3 file(s)"))

    @Test fun countsAndNamesAreKept() {
        assertEquals("Đang nhập 3 tệp", vi("Importing 3 file(s)"))
        assertEquals("Đang tiếp tục 2 lượt truyền bị gián đoạn", vi("Resuming 2 interrupted transfer(s)"))
        assertEquals("Đã xóa 4 tệp khỏi máy ảnh.", vi("Deleted 4 file(s) from the camera"))
    }

    @Test fun nestedReasonIsTranslated() {
        assertEquals("Đã chụp nhưng chưa truyền ảnh: Tự động truyền qua USB đang tắt. Ảnh vẫn nằm trên thẻ nhớ máy ảnh.",
            vi("Photo taken but not transferred: Auto Transfer is off over USB. It stays on the camera card."))
    }

    @Test fun storageNoticeIsFullyTranslated() {
        val msg = "${TransferManager.NOT_ENOUGH_STORAGE} (12 MB free, 88 MB needed). The photo stays in the camera's buffer until there is room."
        assertEquals("Điện thoại không đủ dung lượng trống (còn 12 MB, cần 88 MB). Ảnh được giữ trong bộ nhớ đệm của máy ảnh cho đến khi đủ chỗ.", vi(msg))
    }

    @Test fun multiSentenceMessagesAreTranslatedSentenceBySentence() {
        val msg = "Recording stopped on the camera. Movie saved to the camera card. Sony PC Remote mode cannot transfer movies; " +
            "switch the camera's USB mode to MTP (or use Wi-Fi contents transfer) and SCAI will import it with verification."
        val out = vi(msg)
        assertTrue(out, out.startsWith("Máy ảnh đã dừng quay. Video đã được lưu trên thẻ nhớ máy ảnh."))
        assertFalse(out, out.contains("Movie saved"))
    }
}
