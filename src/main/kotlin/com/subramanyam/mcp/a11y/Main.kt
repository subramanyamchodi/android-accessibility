package com.subramanyam.mcp.a11y

import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.StdioServerTransport
import io.modelcontextprotocol.kotlin.sdk.types.*
import kotlinx.coroutines.runBlocking
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import kotlin.system.exitProcess

private val jsonFormat = Json { prettyPrint = true }

private const val WCAG_GUIDE_MARKDOWN = """
# Jetpack Compose Accessibility Remediation Guide

This guide provides Jetpack Compose code patterns for fixing all 16 Deque Axe Android and WCAG 2.1/2.2 AA accessibility violations.

## 1. ActiveViewName (WCAG 4.1.2 A)
Ensure every clickable component has an accessible name:
```kotlin
Icon(
    imageVector = Icons.Default.ArrowBack,
    contentDescription = "Navigate back"
)
```

## 2. ImageViewName (WCAG 1.1.1 A)
Focusable images must provide contentDescription, or be cleared if decorative:
```kotlin
Image(
    painter = painterResource(R.drawable.banner),
    contentDescription = "Promotional banner for summer sale"
)
```

## 3. EditTextName & 4. EditTextValue (WCAG 4.1.2 A)
Provide explicit labels for input fields:
```kotlin
TextField(
    value = text,
    onValueChange = { text = it },
    label = { Text("Email address") }
)
```

## 5. CheckBoxName & 6. SwitchName (WCAG 4.1.2 A)
Combine toggle controls with labels using `toggleable`:
```kotlin
Row(
    modifier = Modifier.toggleable(
        value = checked,
        onValueChange = { checked = it },
        role = Role.Checkbox
    ),
    verticalAlignment = Alignment.CenterVertically
) {
    Checkbox(checked = checked, onCheckedChange = null)
    Text("Enable notifications")
}
```

## 7. ColorContrast (WCAG 1.4.3 AA)
Ensure text color contrast ratio is at least 4.5:1 (3.0:1 for large text >= 18sp):
```kotlin
Text(
    text = "Important text",
    color = MaterialTheme.colorScheme.onBackground
)
```

## 8. TouchTargetSize (WCAG 2.5.5 AAA / Material 3)
Interactive elements must be at least 48dp x 48dp:
```kotlin
IconButton(
    onClick = { },
    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
) {
    Icon(Icons.Default.Add, contentDescription = "Add item")
}
```

## 9. TouchTargetSpacing (WCAG 2.5.8 AA)
Ensure interactive controls are separated by at least 24dp (recommended 48dp):
```kotlin
Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { ... }
```

## 10. NestedFocusableElement (WCAG 4.1.2 A)
Avoid nesting clickable items inside clickable parent layouts. Use `clearAndSetSemantics` if combining:
```kotlin
Card(
    modifier = Modifier.clearAndSetSemantics {
        contentDescription = "Card title. Click to view details."
        onClick { showDetails(); true }
    }
) { ... }
```

## 11. LabelInName & 12. LabelAtFront (WCAG 2.5.3 A)
Ensure `contentDescription` contains visible text at the beginning:
```kotlin
Button(onClick = { }) {
    Text("Submit")
}
```

## 13. FocusableText & 14. InaccessibleAction (WCAG 1.3.2 A / 2.1.1 A)
Ensure screen readers can focus important elements:
```kotlin
Text(
    text = "Important announcement",
    modifier = Modifier.focusable()
)
```

## 15. ScreenTitle (WCAG 2.4.2 A)
Designate screen header text with heading semantics:
```kotlin
Text(
    text = "Account Settings",
    modifier = Modifier.semantics { heading() },
    style = MaterialTheme.typography.headlineMedium
)
```

## 16. ScreenOrientation (WCAG 1.3.4 AA)
Support flexible orientation across portrait and landscape modes in AndroidManifest.xml:
```xml
<activity android:name=".MainActivity" />
```
"""

fun main(args: Array<String>) {
    // Handle CI audit mode
    if (args.contains("--ci-audit")) {
        val deviceId = args.getOrNull(args.indexOf("--ci-audit") + 1)?.takeIf { !it.startsWith("--") }
        val nodes = AdbBridge.dumpHierarchy(deviceId)
        val screenshot = try { AdbBridge.captureRawScreenshot(deviceId) } catch (_: Exception) { null }
        val orientation = AdbBridge.getForegroundWindowOrientation(deviceId)
        val violations = A11yAuditor.audit(
            rootNodes = nodes,
            screenshot = screenshot,
            orientationLock = orientation,
            strictMaterial3 = true,
        )

        val base64Png = try { AdbBridge.captureAnnotatedScreenshotBase64(violations, deviceId) } catch (_: Exception) { "" }
        if (base64Png.isNotBlank()) {
            AdbBridge.saveReportFiles(violations, base64Png)
        }

        val jsonOutput = jsonFormat.encodeToString(violations)
        println(jsonOutput)

        val hasCriticalOrSerious = violations.any { it.impact == "Critical" || it.impact == "Serious" }
        if (hasCriticalOrSerious) {
            exitProcess(1)
        } else {
            exitProcess(0)
        }
    }

    runBlocking {
        val transport = StdioServerTransport(
            input = System.`in`.asSource().buffered(),
            output = System.out.asSink().buffered()
        )

        val server = Server(
            serverInfo = Implementation(
                name = "android-compose-a11y-mcp",
                version = "1.0.0"
            ),
            options = ServerOptions(
                capabilities = ServerCapabilities(
                    tools = ServerCapabilities.Tools(listChanged = true),
                    resources = ServerCapabilities.Resources(subscribe = false, listChanged = true)
                )
            )
        )

        // Register Resource: a11y://wcag-compose-guide
        server.addResource(
            uri = "a11y://wcag-compose-guide",
            name = "Jetpack Compose Accessibility Guide",
            description = "Remediation patterns for all 16 WCAG/Axe rules",
            mimeType = "text/markdown"
        ) { _ ->
            ReadResourceResult(
                contents = listOf(
                    TextResourceContents(
                        uri = "a11y://wcag-compose-guide",
                        text = WCAG_GUIDE_MARKDOWN,
                        mimeType = "text/markdown"
                    )
                )
            )
        }

        // Tool 1: dump_compose_semantics
        server.addTool(
            tool = Tool(
                name = "dump_compose_semantics",
                description = "Dump Android / Jetpack Compose UI semantics hierarchy tree from device via ADB",
                inputSchema = ToolSchema(
                    properties = buildJsonObject {
                        putJsonObject("deviceId") {
                            put("type", "string")
                            put("description", "Optional ADB device ID / serial number")
                        }
                    }
                )
            )
        ) { request ->
            val deviceId = request.arguments?.get("deviceId")?.jsonPrimitive?.contentOrNull
            val nodes = AdbBridge.dumpHierarchy(deviceId)
            val jsonOutput = jsonFormat.encodeToString(nodes)
            CallToolResult(content = listOf(TextContent(text = jsonOutput)))
        }

        // Tool 2: audit_a11y_rules
        server.addTool(
            tool = Tool(
                name = "audit_a11y_rules",
                description = "Audit Android UI hierarchy against all 16 Deque Axe / WCAG 2.1 AA rules over ADB",
                inputSchema = ToolSchema(
                    properties = buildJsonObject {
                        putJsonObject("deviceId") {
                            put("type", "string")
                            put("description", "Optional ADB device ID / serial number")
                        }
                        putJsonObject("strictMaterial3") {
                            put("type", "boolean")
                            put("description", "Whether to enforce Material 3 48dp touch target threshold (default true)")
                        }
                    }
                )
            )
        ) { request ->
            val deviceId = request.arguments?.get("deviceId")?.jsonPrimitive?.contentOrNull
            val strictMaterial3 = request.arguments?.get("strictMaterial3")?.jsonPrimitive?.booleanOrNull ?: true

            val nodes = AdbBridge.dumpHierarchy(deviceId)
            val screenshot = try { AdbBridge.captureRawScreenshot(deviceId) } catch (_: Exception) { null }
            val orientation = AdbBridge.getForegroundWindowOrientation(deviceId)
            val violations = A11yAuditor.audit(
                rootNodes = nodes,
                screenshot = screenshot,
                orientationLock = orientation,
                strictMaterial3 = strictMaterial3,
            )
            val jsonOutput = jsonFormat.encodeToString(violations)
            CallToolResult(content = listOf(TextContent(text = jsonOutput)))
        }

        // Tool 3: capture_annotated_screen
        server.addTool(
            tool = Tool(
                name = "capture_annotated_screen",
                description = "Capture screenshot with color-coded accessibility violation overlays and numbered badges across all 16 Axe rules",
                inputSchema = ToolSchema(
                    properties = buildJsonObject {
                        putJsonObject("deviceId") {
                            put("type", "string")
                            put("description", "Optional ADB device ID / serial number")
                        }
                        putJsonObject("strictMaterial3") {
                            put("type", "boolean")
                            put("description", "Whether to enforce Material 3 48dp touch target threshold (default true)")
                        }
                    }
                )
            )
        ) { request ->
            val deviceId = request.arguments?.get("deviceId")?.jsonPrimitive?.contentOrNull
            val strictMaterial3 = request.arguments?.get("strictMaterial3")?.jsonPrimitive?.booleanOrNull ?: true

            val nodes = AdbBridge.dumpHierarchy(deviceId)
            val screenshot = try { AdbBridge.captureRawScreenshot(deviceId) } catch (_: Exception) { null }
            val orientation = AdbBridge.getForegroundWindowOrientation(deviceId)
            val violations = A11yAuditor.audit(
                rootNodes = nodes,
                screenshot = screenshot,
                orientationLock = orientation,
                strictMaterial3 = strictMaterial3,
            )

            val base64Png = AdbBridge.captureAnnotatedScreenshotBase64(violations, deviceId)
            val (pngFile, htmlFile) = AdbBridge.saveReportFiles(violations, base64Png)

            val criticalCount = violations.count { it.impact == "Critical" }
            val seriousCount = violations.count { it.impact == "Serious" }
            val moderateCount = violations.count { it.impact == "Moderate" }
            val minorCount = violations.count { it.impact == "Minor" }

            val summary = """
                Captured annotated screen with ${violations.size} accessibility violation(s):
                - Critical: $criticalCount
                - Serious:  $seriousCount
                - Moderate: $moderateCount
                - Minor:    $minorCount

                Saved report files:
                - HTML Report: ${htmlFile.absolutePath}
                - PNG Image:   ${pngFile.absolutePath}
            """.trimIndent()

            CallToolResult(
                content = listOf(
                    TextContent(text = summary),
                    ImageContent(data = base64Png, mimeType = "image/png")
                )
            )
        }

        // Tool 4: tap_screen
        server.addTool(
            tool = Tool(
                name = "tap_screen",
                description = "Tap at specified (x, y) pixel coordinates on Android screen over ADB",
                inputSchema = ToolSchema(
                    properties = buildJsonObject {
                        putJsonObject("x") {
                            put("type", "integer")
                            put("description", "X coordinate in pixels")
                        }
                        putJsonObject("y") {
                            put("type", "integer")
                            put("description", "Y coordinate in pixels")
                        }
                        putJsonObject("deviceId") {
                            put("type", "string")
                            put("description", "Optional ADB device ID / serial number")
                        }
                    },
                    required = listOf("x", "y")
                )
            )
        ) { request ->
            val args = request.arguments
            val x = args?.get("x")?.jsonPrimitive?.intOrNull
            val y = args?.get("y")?.jsonPrimitive?.intOrNull
            val deviceId = args?.get("deviceId")?.jsonPrimitive?.contentOrNull

            if ((x == null) || (y == null)) {
                CallToolResult(
                    content = listOf(TextContent(text = "Error: Both 'x' and 'y' integer arguments are required.")),
                    isError = true
                )
            } else {
                val result = AdbBridge.tap(x, y, deviceId)
                val msg = if (result.isNotBlank()) "Tapped screen at ($x, $y). Output: $result" else "Tapped screen at ($x, $y)."
                CallToolResult(content = listOf(TextContent(text = msg)))
            }
        }

        // Tool 5: scroll_screen
        server.addTool(
            tool = Tool(
                name = "scroll_screen",
                description = "Scroll screen up or down on Android device over ADB",
                inputSchema = ToolSchema(
                    properties = buildJsonObject {
                        putJsonObject("direction") {
                            put("type", "string")
                            put("description", "Scroll direction: 'up' or 'down'")
                        }
                        putJsonObject("deviceId") {
                            put("type", "string")
                            put("description", "Optional ADB device ID / serial number")
                        }
                    },
                    required = listOf("direction")
                )
            )
        ) { request ->
            val args = request.arguments
            val direction = args?.get("direction")?.jsonPrimitive?.contentOrNull
            val deviceId = args?.get("deviceId")?.jsonPrimitive?.contentOrNull

            if (direction == null || direction.lowercase() !in listOf("up", "down")) {
                CallToolResult(
                    content = listOf(TextContent(text = "Error: 'direction' argument must be either 'up' or 'down'.")),
                    isError = true
                )
            } else {
                val result = AdbBridge.scroll(direction, deviceId)
                val msg = if (result.isNotBlank()) "Scrolled screen $direction. Output: $result" else "Scrolled screen $direction."
                CallToolResult(content = listOf(TextContent(text = msg)))
            }
        }

        server.createSession(transport)
    }
}
