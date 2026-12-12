# ♿ Android & Jetpack Compose Accessibility MCP Server

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-blue.svg)](https://kotlinlang.org)
[![MCP](https://img.shields.io/badge/MCP-SDK--0.16.0-green.svg)](https://modelcontextprotocol.io)
[![WCAG](https://img.shields.io/badge/WCAG-2.1%2F2.2%20AA-orange.svg)](https://www.w3.org/TR/WCAG21/)
[![Axe](https://img.shields.io/badge/Deque%20Axe-16%20Rules-red.svg)](https://www.deque.com/axe/devtools/android/)

An enterprise-grade **Model Context Protocol (MCP) Server** built in Kotlin JVM that inspects live Android and Jetpack Compose screens for accessibility violations over ADB.

It executes deterministic checks across all **16 Deque Axe DevTools Android & WCAG 2.1/2.2 AA rules**, performs WCAG relative luminance contrast calculations on cropped screenshot text, resolves Compose semantics tree names with zero false positives, generates visual HTML/PNG reports, and acts as a CI/CD quality gate.

---

## 🎥 Live Demo Video

<video src="https://raw.githubusercontent.com/subramanyamchodi/android-accessibility/main/demo.mp4" controls="controls" width="100%">
</video>

> **Watch in Action:** Automated real-time accessibility auditing, screenshot annotation with issue badges, and instant Jetpack Compose remediation generation powered by AI over MCP.

---

## 🌟 Key Features

- **🌲 Hierarchical Semantics Tree Parser:** Parses XML hierarchy recursively, filters system chrome (`com.android.systemui`), and computes bottom-up accessible names (`mergeDescendants = true`).
- **🎯 All 16 Deque Axe Rules:** Evaluates `ActiveViewName`, `ImageViewName`, `EditTextName`, `EditTextValue`, `CheckBoxName`, `SwitchName`, `ColorContrast`, `TouchTargetSize`, `TouchTargetSpacing`, `NestedFocusableElement`, `LabelInName`, `LabelAtFront`, `FocusableText`, `InaccessibleAction`, `ScreenTitle`, and `ScreenOrientation`.
- **🎨 WCAG 2.1 Luminance Contrast Analyzer:** Linearizes sRGB values, clusters crop luminances into mode/extremal buckets, and calculates contrast ratios ($\ge 4.5:1$ normal text, $\ge 3.0:1$ large text $\ge 24\text{dp}$).
- **📊 Visual HTML & PNG Reports:** Generates standalone HTML dashboards (`a11y_report.html`) and annotated screenshots (`annotated_screen.png`) with color-coded bounding boxes and badge numbers (`#1 RULE_ID`).
- **🛡️ CI/CD Gate (`--ci-audit`):** Runs headless audits in pipelines and exits with code `1` on `Critical`/`Serious` violations.
- **📚 Embedded MCP Resource:** Exposes `a11y://wcag-compose-guide` providing Jetpack Compose remediation snippets.

---

## 🏗️ Architecture Diagram

```
+-------------------------------------------------------------------+
|               AI Client (Claude Desktop / Cursor / Studio)        |
+-------------------------------------------------------------------+
                                  |
                                  | JSON-RPC (stdio)
                                  v
+-------------------------------------------------------------------+
|               Android Accessibility MCP Server (JVM)              |
|                                                                   |
|   +-------------------+    +-----------------+    +-----------+   |
|   |  Stdio Transport  | -> |  16-Rule Audit  | -> |  Contrast |   |
|   |   (Server 0.16)   |    |    Engine       |    |  Analyzer |   |
|   +-------------------+    +-----------------+    +-----------+   |
+-------------------------------------------------------------------+
                                  |
                                  | ADB (uiautomator / screencap / input)
                                  v
+-------------------------------------------------------------------+
|                Android Device / Emulator (ADB Target)             |
+-------------------------------------------------------------------+
```

---

## 💻 Zero-Installation Office Demo (No Source Code Needed!)

To give a live demo on an office machine **without loading or cloning the project source code**:

### 1. Build Portable Package (On your dev machine)
```bash
./gradlew distZip
```
This produces a single self-contained zip file:
`build/distributions/android-compose-a11y-mcp.zip` (11.5 MB).

### 2. Run on Office Machine
Transfer `android-compose-a11y-mcp.zip` to your office machine and unzip it:
```bash
unzip android-compose-a11y-mcp.zip
cd android-compose-a11y-mcp
```
*(Prerequisite: JDK 17+ and ADB on target machine)*

### 3. Register with MCP Client

#### **Claude Desktop Config (`~/.config/Claude/claude_desktop_config.json`):**
```json
{
  "mcpServers": {
    "android-a11y-mcp": {
      "command": "/path/to/android-compose-a11y-mcp/bin/android-compose-a11y-mcp"
    }
  }
}
```

#### **Cursor Config (`Settings > MCP`):**
- **Type:** `command`
- **Command:** `/path/to/android-compose-a11y-mcp/bin/android-compose-a11y-mcp`

#### **Android Studio (Continue Plugin `~/.continue/config.json`):**
```json
{
  "mcpServers": [
    {
      "name": "android-a11y-mcp",
      "command": "/path/to/android-compose-a11y-mcp/bin/android-compose-a11y-mcp"
    }
  ]
}
```

---

## 🛠️ MCP Tools & Resource Reference

### MCP Resource
- **`a11y://wcag-compose-guide`**: Markdown reference guide containing Jetpack Compose code remediation patterns for all 16 rules.

### MCP Tools
| Tool Name | Description | Arguments |
| :--- | :--- | :--- |
| `dump_compose_semantics` | Dumps full UI node hierarchy tree parsed over ADB. | `deviceId` (optional) |
| `audit_a11y_rules` | Audits UI hierarchy against all 16 Axe / WCAG rules. | `deviceId` (optional), `strictMaterial3` (boolean) |
| `capture_annotated_screen` | Captures screenshot with color-coded violation overlays & badges, saving HTML + PNG reports. | `deviceId` (optional), `strictMaterial3` (boolean) |
| `tap_screen` | Taps at specified `x, y` pixel coordinates over ADB. | `x` (int), `y` (int), `deviceId` (optional) |
| `scroll_screen` | Scrolls screen `up` or `down` over ADB. | `direction` ("up" \| "down"), `deviceId` (optional) |

---

## 🚀 CI/CD Pipeline Gate Integration

Run headless accessibility regression checks in GitHub Actions, Jenkins, or Bitbucket Pipelines:

```bash
# Executed in CI pipeline step:
./bin/android-compose-a11y-mcp --ci-audit
```

- **Output:** Outputs JSON violation report to `stdout`.
- **Exit Code 0:** Pass (no Critical or Serious violations).
- **Exit Code 1:** Fail (breaks build pipeline on Critical/Serious accessibility regressions).

---

## 📄 License
Engineering Internal Tooling — All Rights Reserved.
