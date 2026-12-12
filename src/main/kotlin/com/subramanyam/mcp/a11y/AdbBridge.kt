package com.subramanyam.mcp.a11y

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import kotlin.math.roundToInt

object AdbBridge {

    val adbPath: String by lazy {
        val userHome = System.getProperty("user.home") ?: ""
        val macSdkAdb = File(userHome, "Library/Android/sdk/platform-tools/adb")
        if (macSdkAdb.exists() && macSdkAdb.canExecute()) {
            macSdkAdb.absolutePath
        } else {
            "adb"
        }
    }

    private fun executeAdbCommand(vararg args: String, deviceId: String? = null): String {
        val cmd = mutableListOf(adbPath)
        if (!deviceId.isNullOrBlank()) {
            cmd.add("-s")
            cmd.add(deviceId)
        }
        cmd.addAll(args)

        val process = ProcessBuilder(cmd)
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText()
        process.waitFor(10, TimeUnit.SECONDS)
        return output.trim()
    }

    private fun executeAdbBytesCommand(vararg args: String, deviceId: String? = null): ByteArray {
        val cmd = mutableListOf(adbPath)
        if (!deviceId.isNullOrBlank()) {
            cmd.add("-s")
            cmd.add(deviceId)
        }
        cmd.addAll(args)

        val process = ProcessBuilder(cmd).start()
        val bytes = process.inputStream.readBytes()
        process.waitFor(15, TimeUnit.SECONDS)
        return bytes
    }

    fun getDeviceDensity(deviceId: String? = null): Int {
        val output = executeAdbCommand("shell", "wm", "density", deviceId = deviceId)
        val regex = Regex("(\\d+)")
        val matches = regex.findAll(output).mapNotNull { it.value.toIntOrNull() }.toList()
        return matches.lastOrNull() ?: 160
    }

    fun getScreenSize(deviceId: String? = null): Pair<Int, Int> {
        val output = executeAdbCommand("shell", "wm", "size", deviceId = deviceId)
        val regex = Regex("(\\d+)x(\\d+)")
        val match = regex.find(output)
        if (match != null) {
            val (w, h) = match.destructured
            return Pair(w.toInt(), h.toInt())
        }
        return Pair(1080, 2400)
    }

    fun getForegroundWindowOrientation(deviceId: String? = null): String {
        val output = executeAdbCommand("shell", "dumpsys", "window", "displays", deviceId = deviceId)
        if (output.contains("SCREEN_ORIENTATION_PORTRAIT") || output.contains("mAppOrientation=SCREEN_ORIENTATION_PORTRAIT") || output.contains("mOrientation=1")) {
            return "PORTRAIT"
        }
        if (output.contains("SCREEN_ORIENTATION_LANDSCAPE") || output.contains("mAppOrientation=SCREEN_ORIENTATION_LANDSCAPE") || output.contains("mOrientation=2")) {
            return "LANDSCAPE"
        }

        val autoRotate = executeAdbCommand("shell", "settings", "get", "system", "accelerometer_rotation", deviceId = deviceId)
        val userRotation = executeAdbCommand("shell", "settings", "get", "system", "user_rotation", deviceId = deviceId)
        if (autoRotate == "0") {
            return if ((userRotation == "1") || (userRotation == "3")) "LANDSCAPE" else "PORTRAIT"
        }

        return "UNLOCKED"
    }

    fun captureRawScreenshot(deviceId: String? = null): BufferedImage {
        var bytes = executeAdbBytesCommand("exec-out", "screencap", "-p", deviceId = deviceId)
        if (bytes.isEmpty()) {
            bytes = executeAdbBytesCommand("shell", "screencap", "-p", deviceId = deviceId)
        }
        if (bytes.isEmpty()) {
            throw IllegalStateException("Failed to capture screenshot over ADB")
        }
        return ImageIO.read(ByteArrayInputStream(bytes))
            ?: throw IllegalStateException("Failed to decode screenshot image format")
    }

    fun dumpHierarchy(deviceId: String? = null): List<UiNode> {
        executeAdbCommand("shell", "uiautomator", "dump", "--compressed", "/sdcard/window_dump.xml", deviceId = deviceId)

        var xmlContent = executeAdbCommand("exec-out", "cat", "/sdcard/window_dump.xml", deviceId = deviceId)
        if (xmlContent.isBlank() || !xmlContent.contains("<node")) {
            xmlContent = executeAdbCommand("shell", "cat", "/sdcard/window_dump.xml", deviceId = deviceId)
        }

        if (xmlContent.isBlank() || !xmlContent.contains("<node")) {
            return emptyList()
        }

        val densityDpi = getDeviceDensity(deviceId)
        val scale = densityDpi / 160.0
        var idCounter = 1

        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(InputSource(StringReader(xmlContent)))

        fun parseNodeElement(element: Element): UiNode? {
            val packageName = element.getAttribute("package") ?: ""
            // Filter out system UI chrome
            if (packageName == "com.android.systemui") {
                return null
            }

            val text = element.getAttribute("text") ?: ""
            val contentDesc = element.getAttribute("content-desc") ?: ""
            val resourceId = element.getAttribute("resource-id") ?: ""
            val className = element.getAttribute("class") ?: ""
            val clickable = element.getAttribute("clickable").toBoolean()
            val longClickable = element.getAttribute("long-clickable").toBoolean()
            val focusable = element.getAttribute("focusable").toBoolean()
            val checkable = element.getAttribute("checkable").toBoolean()
            val checked = element.getAttribute("checked").toBoolean()
            val enabled = element.getAttribute("enabled").let { if (it.isBlank()) true else it.toBoolean() }
            val password = element.getAttribute("password").toBoolean()
            val selected = element.getAttribute("selected").toBoolean()
            val heading = element.getAttribute("heading").toBoolean()
            val boundsStr = element.getAttribute("bounds") ?: ""

            val boundsPx = parseBounds(boundsStr)
            val widthDp = if (scale > 0) (boundsPx.width / scale).roundToInt() else boundsPx.width
            val heightDp = if (scale > 0) (boundsPx.height / scale).roundToInt() else boundsPx.height

            val childNodes = mutableListOf<UiNode>()
            val childList = element.childNodes
            for (i in 0 until childList.length) {
                val childItem = childList.item(i)
                if (childItem is Element && childItem.tagName == "node") {
                    parseNodeElement(childItem)?.let { childNodes.add(it) }
                }
            }

            val nodeId = idCounter++
            val tempNode = UiNode(
                id = nodeId,
                text = text,
                contentDesc = contentDesc,
                resourceId = resourceId,
                className = className,
                packageName = packageName,
                clickable = clickable,
                longClickable = longClickable,
                focusable = focusable,
                checkable = checkable,
                checked = checked,
                enabled = enabled,
                password = password,
                selected = selected,
                heading = heading,
                boundsPx = boundsPx,
                widthDp = widthDp,
                heightDp = heightDp,
                resolvedAccessibleName = "",
                children = childNodes,
            )

            val resolvedName = computeResolvedAccessibleName(tempNode)
            return tempNode.copy(resolvedAccessibleName = resolvedName)
        }

        val rootNodes = mutableListOf<UiNode>()
        val hierarchyList = doc.getElementsByTagName("hierarchy")
        val topElements = if (hierarchyList.length > 0) hierarchyList.item(0).childNodes else doc.childNodes
        for (i in 0 until topElements.length) {
            val item = topElements.item(i)
            if (item is Element && item.tagName == "node") {
                parseNodeElement(item)?.let { rootNodes.add(it) }
            }
        }

        return rootNodes
    }

    fun captureAnnotatedScreenshotBase64(violations: List<A11yViolation>, deviceId: String? = null): String {
        val image = captureRawScreenshot(deviceId)
        val g2d = image.createGraphics()
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

        val fontSize = maxOf(14, image.height / 100)
        val font = Font("SansSerif", Font.BOLD, fontSize)
        g2d.font = font
        val metrics = g2d.fontMetrics

        for (violation in violations) {
            val color = if ((violation.impact == "Critical") || (violation.impact == "Serious")) Color.RED else Color.ORANGE
            val bounds = violation.node.boundsPx

            // Draw bounding box rectangle
            g2d.color = color
            g2d.stroke = BasicStroke(4f)
            g2d.drawRect(bounds.left, bounds.top, bounds.width, bounds.height)

            // Draw numbered badge: e.g. "#1 ActiveViewName"
            val badgeText = "#${violation.index} ${violation.axeRuleId}"
            val textWidth = metrics.stringWidth(badgeText)
            val textHeight = metrics.height
            val padding = 6
            val badgeW = textWidth + padding * 2
            val badgeH = textHeight + padding

            // Ensure badge stays within screen bounds
            val badgeX = maxOf(0, minOf(bounds.left, image.width - badgeW))
            val badgeY = if (bounds.top - badgeH >= 0) bounds.top - badgeH else bounds.top

            // Fill badge background
            g2d.color = color
            g2d.fillRect(badgeX, badgeY, badgeW, badgeH)

            // Draw badge border
            g2d.color = Color.BLACK
            g2d.stroke = BasicStroke(1f)
            g2d.drawRect(badgeX, badgeY, badgeW, badgeH)

            // Draw badge text
            g2d.color = Color.WHITE
            g2d.drawString(badgeText, badgeX + padding, badgeY + badgeH - metrics.descent - (padding / 2))
        }

        g2d.dispose()

        val baos = ByteArrayOutputStream()
        ImageIO.write(image, "png", baos)
        return Base64.getEncoder().encodeToString(baos.toByteArray())
    }

    fun saveReportFiles(violations: List<A11yViolation>, base64Png: String): Pair<File, File> {
        val reportDir = File("build/reports/a11y").apply { mkdirs() }
        val screenshotFile = File(reportDir, "annotated_screen.png")
        val htmlFile = File(reportDir, "a11y_report.html")

        val pngBytes = Base64.getDecoder().decode(base64Png)
        screenshotFile.writeBytes(pngBytes)

        val criticals = violations.count { it.impact == "Critical" }
        val seriouses = violations.count { it.impact == "Serious" }
        val moderates = violations.count { it.impact == "Moderate" }
        val minors = violations.count { it.impact == "Minor" }

        val rowsHtml = violations.joinToString("\n") { v ->
            val badgeColor = when (v.impact) {
                "Critical" -> "#dc3545"
                "Serious" -> "#fd7e14"
                "Moderate" -> "#ffc107"
                else -> "#6c757d"
            }
            """
            <tr>
                <td><span class="badge" style="background:$badgeColor">#${v.index} ${v.axeRuleId}</span></td>
                <td><code>${v.wcagCriterion}</code></td>
                <td><strong>${v.impact}</strong></td>
                <td><code>${v.node.resourceId.ifBlank { "node #${v.node.id}" }}</code></td>
                <td><code>${v.node.className}</code></td>
                <td>${v.node.widthDp} x ${v.node.heightDp} dp</td>
                <td>
                    <div>${v.message}</div>
                    <div style="margin-top:5px; font-size:12px; color:#0d6efd;"><strong>Compose Fix:</strong> <code>${v.composeFixHint}</code></div>
                </td>
            </tr>
            """.trimIndent()
        }

        val htmlContent = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="UTF-8">
            <title>WCAG / Axe Android Accessibility Audit Report</title>
            <style>
                body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; margin: 20px; background-color: #f8f9fa; color: #212529; }
                h1 { color: #0d6efd; margin-bottom: 5px; }
                .subtitle { color: #6c757d; margin-bottom: 20px; }
                .stats { display: flex; gap: 15px; margin-bottom: 25px; flex-wrap: wrap; }
                .stat-card { background: white; border-radius: 8px; padding: 15px 25px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); border-left: 5px solid #0d6efd; }
                .stat-card.critical { border-left-color: #dc3545; }
                .stat-card.serious { border-left-color: #fd7e14; }
                .stat-card.moderate { border-left-color: #ffc107; }
                .stat-card.minor { border-left-color: #6c757d; }
                .stat-number { font-size: 24px; font-weight: bold; }
                .stat-label { font-size: 12px; color: #6c757d; text-transform: uppercase; }
                .container { display: flex; gap: 30px; flex-wrap: wrap; }
                .image-container { flex: 1; min-width: 320px; max-width: 450px; background: white; padding: 15px; border-radius: 8px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); }
                .image-container img { width: 100%; height: auto; border-radius: 4px; border: 1px solid #dee2e6; }
                .table-container { flex: 2; min-width: 500px; background: white; padding: 20px; border-radius: 8px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); }
                table { width: 100%; border-collapse: collapse; margin-top: 10px; }
                th, td { text-align: left; padding: 12px; border-bottom: 1px solid #dee2e6; font-size: 14px; }
                th { background-color: #f1f3f5; font-weight: 600; }
                .badge { color: white; padding: 4px 8px; border-radius: 4px; font-size: 12px; font-weight: bold; display: inline-block; }
                code { background: #e9ecef; padding: 2px 6px; border-radius: 4px; font-family: monospace; font-size: 12px; }
            </style>
        </head>
        <body>
            <h1>WCAG / Axe Android Accessibility Report</h1>
            <div class="subtitle">Generated via Enterprise Android Compose Accessibility MCP</div>
            <div class="stats">
                <div class="stat-card">
                    <div class="stat-number">${violations.size}</div>
                    <div class="stat-label">Total Violations</div>
                </div>
                <div class="stat-card critical">
                    <div class="stat-number">$criticals</div>
                    <div class="stat-label">Critical</div>
                </div>
                <div class="stat-card serious">
                    <div class="stat-number">$seriouses</div>
                    <div class="stat-label">Serious</div>
                </div>
                <div class="stat-card moderate">
                    <div class="stat-number">$moderates</div>
                    <div class="stat-label">Moderate</div>
                </div>
                <div class="stat-card minor">
                    <div class="stat-number">$minors</div>
                    <div class="stat-label">Minor</div>
                </div>
            </div>
            <div class="container">
                <div class="image-container">
                    <h3>Annotated Screen</h3>
                    <img src="data:image/png;base64,$base64Png" alt="Annotated Screen">
                </div>
                <div class="table-container">
                    <h3>Violation Details</h3>
                    <table>
                        <thead>
                            <tr>
                                <th>Rule</th>
                                <th>WCAG</th>
                                <th>Impact</th>
                                <th>ID</th>
                                <th>Class</th>
                                <th>Size</th>
                                <th>Issue & Fix</th>
                            </tr>
                        </thead>
                        <tbody>
                            $rowsHtml
                        </tbody>
                    </table>
                </div>
            </div>
        </body>
        </html>
        """.trimIndent()

        htmlFile.writeText(htmlContent)
        return Pair(screenshotFile, htmlFile)
    }

    fun tap(x: Int, y: Int, deviceId: String? = null): String {
        return executeAdbCommand("shell", "input", "tap", x.toString(), y.toString(), deviceId = deviceId)
    }

    fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int = 300, deviceId: String? = null): String {
        return executeAdbCommand("shell", "input", "swipe", x1.toString(), y1.toString(), x2.toString(), y2.toString(), durationMs.toString(), deviceId = deviceId)
    }

    fun scroll(direction: String, deviceId: String? = null): String {
        val (width, height) = getScreenSize(deviceId)
        val startX = width / 2
        val startY: Int
        val endY: Int
        if (direction.lowercase() == "down") {
            startY = (height * 0.75).toInt()
            endY = (height * 0.25).toInt()
        } else {
            startY = (height * 0.25).toInt()
            endY = (height * 0.75).toInt()
        }
        return swipe(startX, startY, startX, endY, 300, deviceId)
    }

    private fun computeResolvedAccessibleName(node: UiNode): String {
        if (node.contentDesc.isNotBlank()) {
            return node.contentDesc.trim()
        }

        val isInteractive = node.clickable || node.longClickable || node.focusable
        if (isInteractive) {
            val names = mutableListOf<String>()
            fun collectNames(current: UiNode, isRoot: Boolean) {
                if (!isRoot && (current.clickable || current.longClickable || current.focusable)) {
                    return
                }
                if (current.contentDesc.isNotBlank()) {
                    names.add(current.contentDesc.trim())
                } else if (current.text.isNotBlank()) {
                    names.add(current.text.trim())
                }
                for (child in current.children) {
                    collectNames(child, isRoot = false)
                }
            }
            collectNames(node, isRoot = true)
            return names.distinct().joinToString(" ")
        } else {
            if (node.text.isNotBlank()) return node.text.trim()
            val childNames = node.children.map { it.resolvedAccessibleName }.filter { it.isNotBlank() }
            return childNames.distinct().joinToString(" ")
        }
    }

    private fun parseBounds(boundsStr: String): BoundsPx {
        val regex = Regex("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]")
        val match = regex.find(boundsStr)
        return if (match != null) {
            val (left, top, right, bottom) = match.destructured
            BoundsPx(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
        } else {
            BoundsPx(0, 0, 0, 0)
        }
    }
}
