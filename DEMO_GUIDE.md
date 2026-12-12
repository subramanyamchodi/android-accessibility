# 🎯 5-Minute Executive Demo Script

Use this step-by-step guide to deliver a flawless demo of the **Android & Jetpack Compose Accessibility MCP Server** to your engineering team, QA leads, and management.

---

## 📦 Demo Setup Checklist (Before Presenting)

1. **Copy the Portable Binary:**
   Copy `build/distributions/android-compose-a11y-mcp.zip` (11.5 MB) to your presentation machine or USB drive.
2. **Unzip & Verify:**
   ```bash
   unzip android-compose-a11y-mcp.zip
   ./android-compose-a11y-mcp/bin/android-compose-a11y-mcp
   ```
3. **Connect Android Device / Emulator:**
   Ensure `adb devices` shows an active target.
4. **Configure MCP Client:**
   Register the unzipped launcher script path in Claude Desktop, Cursor, or Android Studio (Continue plugin).

---

## 🎬 Step-by-Step Presentation Script

### 1. Introduction (30 Seconds)
> *"Today I'm presenting our automated **Android & Jetpack Compose Accessibility MCP Engine**. It connects AI assistants like Claude Desktop, Cursor, or Android Studio directly to live Android devices over ADB to automatically audit screens against all 16 Deque Axe DevTools rules and WCAG 2.1 AA standards in real-time."*

---

### 2. Live AI Audit Prompt (1.5 Minutes)
Ask the AI assistant:
> **Prompt:** *"Audit the current screen on my device for accessibility violations."*

**Highlight during execution:**
- Show how the MCP server dumps the live UI tree over ADB, filters out system UI noise, and runs 16 deterministic WCAG rules including WCAG 2.1 relative luminance text contrast analysis.
- Note how nested Compose components (e.g. Buttons with icons and text) are parsed bottom-up to eliminate false positives.

---

### 3. Visual Report & Annotations (1.5 Minutes)
Ask the AI assistant:
> **Prompt:** *"Capture an annotated screenshot of the app."*

**Show the generated artifacts:**
1. Point to the annotated screenshot returned in the AI chat with color-coded bounding boxes (`RED` for Critical/Serious, `ORANGE` for Moderate/Minor) and numbered badges (`#1 FocusableText`, etc.).
2. Open the generated HTML dashboard in your browser:
   ```bash
   open build/reports/a11y/a11y_report.html
   ```
   Show the interactive table containing exact WCAG criteria, DP sizes, and **Jetpack Compose code remediation hints**!

---

### 4. Automated CI/CD Quality Gate (1 Minute)
Demonstrate the command line CI pipeline mode:
```bash
./bin/android-compose-a11y-mcp --ci-audit
```
> *"In our CI/CD build pipelines (GitHub Actions, Jenkins, Bitbucket), this runs automatically on pull requests. If any Critical or Serious accessibility issue is introduced, it outputs JSON and returns exit code 1 to block non-compliant PRs before merge."*

---

### 5. Wrap-Up & Q&A (30 Seconds)
- Recap the key benefits: **Zero False Positives**, **All 16 Axe Rules**, **Instant Jetpack Compose Fix Code**, **Visual HTML Reports**, and **CI Pipeline Enforcement**.
- Open for questions!
