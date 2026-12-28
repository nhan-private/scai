package app.scai.core.video

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer

/**
 * Adds to an ordinary MP4 file what a Sony camera writes beside picture and sound, in the form that ExifTool and telemetry-parser describe:
 * the track "rtmd" with the settings of every picture and the text "NonRealTimeMeta". The numbers are made up; no recording is copied.
 */
internal object SonyMovie {
    fun box(type: String, vararg inside: ByteArray): ByteArray = ByteBuffer.allocate(8 + inside.sumOf { it.size }).putInt(8 + inside.sumOf { it.size }).put(type.toByteArray()).also { b -> inside.forEach { b.put(it) } }.array()
    private fun bytes(n: Int, put: ByteBuffer.() -> Unit) = ByteBuffer.allocate(n).apply(put).array()

    /** The entries for picture [i]: the ISO changes from picture to picture. */
    fun entries(i: Int, place: Boolean): ByteArray {
        val o = ByteArrayOutputStream()
        fun entry(tag: Int, data: ByteArray) { o.write(bytes(4) { putShort(tag.toShort()); putShort(data.size.toShort()) }); o.write(data) }
        o.write(bytes(0x1C) { putShort(0x1C); put(0x11, i.toByte()) })
        o.write(bytes(16) { putShort(0x060E); putShort(0x2B34); putShort(0x0253) }); o.write(bytes(4) { putShort(0x8300.toShort()); putShort(20) })
        entry(0x8000, bytes(2) { putShort(((8 - 3) * 8192).toShort()) }) // 2^3 = f/8
        entry(0x8005, bytes(2) { putShort(0xC15E.toShort()) }) // 350 × 10⁻⁴ m
        entry(0x8109, bytes(8) { putInt(1); putInt(125) })
        entry(0x810B, bytes(2) { putShort((800 + i).toShort()) })
        entry(0x8114, "ILME-FX30 1234567\u0000".toByteArray())
        if (place) { entry(0x8501, "N\u0000".toByteArray()); entry(0x8502, bytes(24) { for (v in intArrayOf(10, 1, 45, 1, 4567, 100)) putInt(v) }); entry(0x8512, "WGS-84\u0000".toByteArray()) }
        entry(0xE304, byteArrayOf(0, 0x20, 0x26, 0x09, 0x17, 0x06, 0x15, 0x03))
        o.write(ByteArray(8))
        return o.toByteArray()
    }

    fun text(place: Boolean) = """<?xml version="1.0" encoding="UTF-8"?>
<NonRealTimeMeta xmlns="urn:schemas-professionalDisc:nonRealTimeMeta:ver.2.00" lastUpdate="2026-09-17T13:15:03+07:00">
	<Duration value="12"/><CreationDate value="2026-09-17T13:15:03+07:00"/>
	<Device manufacturer="Sony" modelName="ILME-FX30" serialNo="4294967295"/>
	<Lens modelName="E PZ 18-105mm F4 G OSS"/>
	<AcquisitionRecord>${if (place) "<Group name=\"ExifGPS\"><Item name=\"LatitudeRef\" value=\"N\"/><Item name=\"Latitude\" value=\"10:45:45.670\"/></Group>" else ""}<Group name="CameraUnitMetadataSet"><Item name="CaptureGammaEquation" value="s-log3-cine"/></Group></AcquisitionRecord>
</NonRealTimeMeta>
"""

    /** [from] must have its index ("moov") as the last box, as FFmpeg writes it. [inMoov]: the text stands inside the index, otherwise behind it. */
    fun make(from: File, to: File, pictures: Int, place: Boolean = true, inMoov: Boolean = true) {
        val all = from.readBytes(); val b = ByteBuffer.wrap(all); var at = 0; var moov = -1
        while (at + 8 <= all.size) { val n = b.getInt(at); if (String(all, at + 4, 4) == "moov") { moov = at; check(at + n == all.size) { "the index is not at the end" } }; at += if (n == 1) b.getLong(at + 8).toInt() else n }
        check(moov > 0)
        val samples = List(pictures) { entries(it, place) }; val inside = moov + 8
        // Three pictures to a piece, as a camera does it: this makes a table with several entries.
        val pieces = samples.chunked(3); var next = inside; val starts = pieces.map { p -> next.also { next += p.sumOf { it.size } } }
        val scale = 30000; val step = 1001
        val track = box("trak",
            box("tkhd", bytes(84) { putInt(1); putInt(0); putInt(0); putInt(3); putInt(0); putInt(pictures * step * 1000 / scale) }),
            box("tref", box("cdsc", bytes(4) { putInt(1) })),
            box("mdia",
                box("mdhd", bytes(24) { putInt(0); putInt(0); putInt(0); putInt(scale); putInt(pictures * step); putInt(0x55C40000) }),
                box("hdlr", bytes(25) { putInt(0); putInt(0); put("meta".toByteArray()) }),
                box("minf", box("nmhd", ByteArray(4)), box("dinf", box("dref", bytes(8) { putInt(0); putInt(1) }, box("url ", bytes(4) { putInt(1) }))),
                    box("stbl",
                        box("stsd", bytes(8) { putInt(0); putInt(1) }, box("rtmd", bytes(8) { putInt(0); putInt(1) }, ByteArray(11))),
                        box("stts", bytes(16) { putInt(0); putInt(1); putInt(pictures); putInt(step) }),
                        box("stsc", bytes(if (samples.size % 3 == 0) 20 else 32) { putInt(0); putInt(if (samples.size % 3 == 0) 1 else 2); putInt(1); putInt(3); putInt(1); if (samples.size % 3 != 0) { putInt(pieces.size); putInt(samples.size % 3); putInt(1) } }),
                        box("stsz", bytes(12 + 4 * pictures) { putInt(0); putInt(0); putInt(pictures); samples.forEach { putInt(it.size) } }),
                        box("stco", bytes(8 + 4 * pieces.size) { putInt(0); putInt(pieces.size); starts.forEach { putInt(it) } })))))
        val meta = box("meta", ByteArray(4), box("hdlr", bytes(25) { putInt(0); putInt(0); put("nrtm".toByteArray()) }), box("xml ", ByteArray(4), text(place).toByteArray()))
        val old = all.copyOfRange(moov + 8, all.size)
        to.outputStream().use { o ->
            o.write(all, 0, moov); o.write(box("mdat", *samples.toTypedArray()))
            o.write(if (inMoov) box("moov", old, track, meta) else box("moov", old, track)); if (!inMoov) o.write(meta)
        }
    }
}
