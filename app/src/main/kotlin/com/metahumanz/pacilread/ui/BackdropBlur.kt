package com.metahumanz.pacilread.ui

import android.graphics.Bitmap

internal class BackdropBlur {
    private var blurWorkPixels = IntArray(0)
    private var blurTempPixels = IntArray(0)
    private var sampledWidth = 0

    // Reuse the just-computed CPU pixels for luminance and icon contrast.
    fun sample(x: Int, y: Int): Int = blurWorkPixels[y * sampledWidth + x]

    /**
     * 快速可分离两遍水平+垂直均值模糊，仅作用于降采样后的局部背景。
     */
    fun apply(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val total = w * h
        if (blurWorkPixels.size < total) {
            blurWorkPixels = IntArray(total)
            blurTempPixels = IntArray(total)
        }
        val src = blurWorkPixels
        val tmp = blurTempPixels
        sampledWidth = w
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        if (w < 3 || h < 3 || radius < 1) return
        var i = 1
        while (i < total && src[i] == src[0]) i++
        if (i == total) return
        repeat(2) {
            blurRows(src, tmp, w, h, radius)
            blurRows(tmp, src, h, w, radius)
        }
        bitmap.setPixels(src, 0, w, 0, 0, w, h)
    }

    // Transpose on write so the same sliding window handles both axes.
    private fun blurRows(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
        for (y in 0 until height) {
            val row = y * width
            var r = 0
            var g = 0
            var b = 0
            var start = 0
            var end = 0
            for (x in 0 until width) {
                while (end < width && end <= x + radius) {
                    val pixel = src[row + end++]
                    r += (pixel ushr 16) and 255
                    g += (pixel ushr 8) and 255
                    b += pixel and 255
                }
                if (start < x - radius) {
                    val pixel = src[row + start++]
                    r -= (pixel ushr 16) and 255
                    g -= (pixel ushr 8) and 255
                    b -= pixel and 255
                }
                val count = end - start
                dst[x * height + y] = (255 shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
    }
}
