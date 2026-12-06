package app.scai.core.ptp

/**
 * Physical link class of a camera connection, as far as Android lets an app observe it.
 * USB speed is inferred from the bulk-in endpoint's max packet size (Android has no API for the
 * negotiated speed): 1024 B = SuperSpeed, 512 B = High Speed, 64 B = Full Speed.
 */
enum class LinkSpeed(val label: String) {
    USB_SUPER_SPEED("USB 3.x SuperSpeed"),
    USB_HIGH_SPEED("USB 2.0 High Speed"),
    USB_FULL_SPEED("USB 1.1 Full Speed"),
    USB_UNKNOWN("USB (speed unknown)"),
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth LE"),
    UNKNOWN("Unknown");

    companion object {
        fun fromUsbPacketSize(bulkMaxPacket: Int): LinkSpeed = when {
            bulkMaxPacket >= 1024 -> USB_SUPER_SPEED
            bulkMaxPacket >= 512 -> USB_HIGH_SPEED
            bulkMaxPacket > 0 -> USB_FULL_SPEED
            else -> USB_UNKNOWN
        }
    }
}
