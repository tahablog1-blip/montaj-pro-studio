package com.montajpro.core.effects

/**
 * The arithmetic around the U²-Net-p model that finds the person in a picture: the picture shrunk
 * to the model's square input, and the model's answer turned into a mask the shader can read.
 *
 * Pictures come as RGBA rows read back from OpenGL, so the first row is the bottom of the frame;
 * the model wants the top first, and the mask goes back the way the frame is stored.
 */
object PersonMask {
    const val SIZE = 320
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    /** Fills [out] (3 × [SIZE] × [SIZE], channels first) from a [width] × [height] RGBA picture. */
    fun input(rgba: ByteArray, width: Int, height: Int, out: FloatArray) {
        require(out.size == 3 * SIZE * SIZE)
        require(rgba.size >= width * height * 4)
        val plane = SIZE * SIZE
        for (y in 0 until SIZE) {
            // Row y of the model counts from the top; the picture's rows count from the bottom.
            val sy = height - 1 - ((y + 0.5f) * height / SIZE).toInt().coerceIn(0, height - 1)
            for (x in 0 until SIZE) {
                val sx = ((x + 0.5f) * width / SIZE).toInt().coerceIn(0, width - 1)
                val at = (sy * width + sx) * 4
                val i = y * SIZE + x
                for (c in 0 until 3) {
                    val v = (rgba[at + c].toInt() and 0xFF) / 255f
                    out[c * plane + i] = (v - MEAN[c]) / STD[c]
                }
            }
        }
    }

    /**
     * The model's answer ([SIZE] × [SIZE], top row first) stretched to 0–255 and stored bottom row
     * first, like the frame. A flat answer (nobody found) gives an empty mask.
     */
    fun texture(answer: FloatArray, out: ByteArray) {
        require(answer.size == SIZE * SIZE && out.size == SIZE * SIZE)
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (v in answer) {
            if (v < lo) lo = v
            if (v > hi) hi = v
        }
        val span = hi - lo
        for (y in 0 until SIZE) {
            val row = (SIZE - 1 - y) * SIZE
            for (x in 0 until SIZE) {
                val v = if (span < 1e-4f) 0f else (answer[y * SIZE + x] - lo) / span
                out[row + x] = (v * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
    }
}
