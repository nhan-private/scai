package app.scai.core.sony

import app.scai.core.camera.MagnifierAction

/**
 * Bodies from 2020 on have no magnifier keys in protocol 3.00. They take one value instead (0xD254, 64 bits): ten times the
 * ratio in the upper half, then the position on a grid of 640 × 480 (libgphoto2: _put_Sony_FocusMagnifySetting). The values
 * the camera lists only tell its ratios, their position is not filled in, so they are never sent back as they are.
 */
internal object SonyMagnifier {
    private const val WIDTH = 640L
    private const val HEIGHT = 480L

    fun ratio(value: Long): Long = value ushr 32

    /** The value for [action], or null when there is nothing to do (moving while the picture is not enlarged). */
    fun target(now: Long, listed: List<Long>, action: MagnifierAction): Long? {
        val ratios = listed.map(::ratio).filter { it > 0 }.distinct().sorted()
        val ratio = ratio(now)
        var x = (now ushr 16) and 0xFFFF
        var y = now and 0xFFFF
        if (x >= WIDTH || y >= HEIGHT) { x = WIDTH / 2; y = HEIGHT / 2 }
        val next = when (action) {
            MagnifierAction.STEP -> ratios.firstOrNull { it > ratio } ?: ratios.firstOrNull() ?: return null
            MagnifierAction.EXIT -> 0L
            else -> if (ratio == 0L) return null else ratio
        }
        // A press moves by a quarter of what is visible.
        val dx = (WIDTH * 10 / next.coerceAtLeast(10) / 4).coerceAtLeast(1)
        val dy = (HEIGHT * 10 / next.coerceAtLeast(10) / 4).coerceAtLeast(1)
        when (action) {
            MagnifierAction.LEFT -> x -= dx
            MagnifierAction.RIGHT -> x += dx
            MagnifierAction.UP -> y -= dy
            MagnifierAction.DOWN -> y += dy
            else -> {}
        }
        return (next shl 32) or (x.coerceIn(0, WIDTH - 1) shl 16) or y.coerceIn(0, HEIGHT - 1)
    }
}
