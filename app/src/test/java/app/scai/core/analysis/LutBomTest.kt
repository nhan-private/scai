package app.scai.core.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class LutBomTest {
    @Test fun lutWithUtf8ByteOrderMarkParses() {
        val cube = "﻿TITLE \"bom\"\nLUT_1D_SIZE 2\n0 0 0\n1 1 1\n"
        val lut = Lut.parse(cube.toByteArray(Charsets.UTF_8))
        val px = intArrayOf(0xFF808080.toInt())
        lut.apply(px, 1, 1f)
        assertEquals(0xFF808080.toInt(), px[0])
    }
}
