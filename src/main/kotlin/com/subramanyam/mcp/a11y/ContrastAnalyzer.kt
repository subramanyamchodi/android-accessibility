package com.subramanyam.mcp.a11y

import java.awt.image.BufferedImage
import kotlin.math.pow

data class ContrastResult(
    val ratio: Double,
    val requiredRatio: Double,
    val isLargeText: Boolean,
    val isViolation: Boolean
)

object ContrastAnalyzer {

    fun analyze(image: BufferedImage, node: UiNode): ContrastResult? {
        if (node.text.isBlank() && node.resolvedAccessibleName.isBlank()) return null

        val bounds = node.boundsPx
        val cropLeft = maxOf(0, bounds.left + 2)
        val cropTop = maxOf(0, bounds.top + 2)
        val cropRight = minOf(image.width, bounds.right - 2)
        val cropBottom = minOf(image.height, bounds.bottom - 2)

        val width = cropRight - cropLeft
        val height = cropBottom - cropTop
        if (width <= 2 || height <= 2) return null

        val luminances = mutableListOf<Double>()
        for (y in cropTop until cropBottom) {
            for (x in cropLeft until cropRight) {
                val rgb = image.getRGB(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                luminances.add(calculateLuminance(r, g, b))
            }
        }

        if (luminances.isEmpty()) return null

        // Quantize luminances into 50 buckets [0..49]
        val buckets = IntArray(50)
        for (l in luminances) {
            val bucketIdx = (l * 49.999).toInt().coerceIn(0, 49)
            buckets[bucketIdx]++
        }

        // Dominant background luminance (mode bucket)
        val modeIdx = buckets.indices.maxByOrNull { buckets[it] } ?: return null
        val lBg = (modeIdx + 0.5) / 50.0

        // Find contrasting foreground text luminance
        val minCountThreshold = maxOf(2, (luminances.size * 0.005).toInt())
        var maxRatio = 1.0
        var lFg = lBg

        for (i in buckets.indices) {
            if (buckets[i] >= minCountThreshold) {
                val lCandidate = (i + 0.5) / 50.0
                val high = maxOf(lBg, lCandidate)
                val low = minOf(lBg, lCandidate)
                val candidateRatio = (high + 0.05) / (low + 0.05)
                if (candidateRatio > maxRatio) {
                    maxRatio = candidateRatio
                    lFg = lCandidate
                }
            }
        }

        val high = maxOf(lBg, lFg)
        val low = minOf(lBg, lFg)
        val ratio = (high + 0.05) / (low + 0.05)

        val isLargeText = node.heightDp >= 24
        val requiredRatio = if (isLargeText) 3.0 else 4.5
        val isViolation = ratio < requiredRatio

        return ContrastResult(
            ratio = (ratio * 100.0).toInt() / 100.0,
            requiredRatio = requiredRatio,
            isLargeText = isLargeText,
            isViolation = isViolation
        )
    }

    private fun calculateLuminance(r: Int, g: Int, b: Int): Double {
        val rs = linearize(r / 255.0)
        val gs = linearize(g / 255.0)
        val bs = linearize(b / 255.0)
        return 0.2126 * rs + 0.7152 * gs + 0.0722 * bs
    }

    private fun linearize(color: Double): Double {
        return if (color <= 0.04045) {
            color / 12.92
        } else {
            ((color + 0.055) / 1.055).pow(2.4)
        }
    }
}
