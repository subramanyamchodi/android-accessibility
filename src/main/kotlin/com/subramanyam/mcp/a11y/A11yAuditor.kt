package com.subramanyam.mcp.a11y

import java.awt.image.BufferedImage
import kotlin.math.sqrt

object A11yAuditor {

    fun audit(
        rootNodes: List<UiNode>,
        screenshot: BufferedImage? = null,
        orientationLock: String = "UNLOCKED",
        strictMaterial3: Boolean = true,
    ): List<A11yViolation> {
        val violations = mutableListOf<A11yViolation>()
        var badgeIndex = 1

        val allNodesWithAncestors = flattenTree(rootNodes)
        val allNodes = allNodesWithAncestors.map { it.first }

        // Helper to format node ID/resourceId
        fun nodeLabel(node: UiNode): String =
            node.resourceId.ifBlank { "node #${node.id}" }

        // Rule 16: ScreenOrientation (Screen-level rule)
        if ((orientationLock != "UNLOCKED") && orientationLock.isNotBlank()) {
            val rootNode = rootNodes.firstOrNull() ?: UiNode(
                id = 0, text = "", contentDesc = "", resourceId = "window", className = "android.view.Window",
                packageName = "", clickable = false, longClickable = false, focusable = false, checkable = false,
                checked = false, enabled = true, password = false, selected = false, heading = false,
                boundsPx = BoundsPx(0, 0, 0, 0), widthDp = 0, heightDp = 0, resolvedAccessibleName = "",
            )
            violations.add(
                A11yViolation(
                    index = badgeIndex++,
                    axeRuleId = "ScreenOrientation",
                    wcagCriterion = "WCAG 1.3.4 AA",
                    impact = "Serious",
                    message = "Foreground window locks screen orientation to '$orientationLock'.",
                    composeFixHint = "Remove android:screenOrientation from AndroidManifest.xml unless essential.",
                    node = rootNode.copy(children = emptyList()),
                )
            )
        }

        // Rule 15: ScreenTitle (Screen-level rule)
        val hasTitle = allNodes.any {
            it.heading || it.className.contains("TopAppBar", ignoreCase = true) || it.className.contains("Toolbar", ignoreCase = true)
        }
        if (!hasTitle && rootNodes.isNotEmpty()) {
            val rootNode = rootNodes.first()
            violations.add(
                A11yViolation(
                    index = badgeIndex++,
                    axeRuleId = "ScreenTitle",
                    wcagCriterion = "WCAG 2.4.2 A",
                    impact = "Moderate",
                    message = "Screen lacks a heading or top app bar title component.",
                    composeFixHint = "Add Modifier.semantics { heading() } to screen header or use TopAppBar.",
                    node = rootNode.copy(children = emptyList()),
                )
            )
        }

        // Per-node rule evaluations
        for ((node, ancestors) in allNodesWithAncestors) {
            // Ignore zero-size nodes
            if ((node.widthDp <= 0) || (node.heightDp <= 0)) continue

            val nodeNoChildren = node.copy(children = emptyList())

            // Rule 1: ActiveViewName (WCAG 4.1.2 A, Critical)
            if ((node.clickable || node.longClickable) && node.resolvedAccessibleName.isBlank()) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "ActiveViewName",
                        wcagCriterion = "WCAG 4.1.2 A",
                        impact = "Critical",
                        message = "Interactive element (${nodeLabel(node)}) has no accessible name or visible text.",
                        composeFixHint = "Modifier.semantics { contentDescription = \"Description\" } or onClickLabel = \"...\"",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 2: ImageViewName (WCAG 1.1.1 A, Critical)
            val isImageView = node.className.endsWith("ImageView", ignoreCase = true) || node.className.contains("Image", ignoreCase = true)
            if (isImageView && node.focusable && node.contentDesc.isBlank() && node.resolvedAccessibleName.isBlank()) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "ImageViewName",
                        wcagCriterion = "WCAG 1.1.1 A",
                        impact = "Critical",
                        message = "Focusable image (${nodeLabel(node)}) lacks contentDescription or accessible name.",
                        composeFixHint = "Image(..., contentDescription = \"Description\") or clearAndSetSemantics {} if decorative.",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 3: EditTextName (WCAG 4.1.2 A, Serious)
            val isEditText = node.className.endsWith("EditText", ignoreCase = true) || node.className.endsWith("TextField", ignoreCase = true)
            if (isEditText && node.contentDesc.isBlank() && node.resolvedAccessibleName.isBlank()) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "EditTextName",
                        wcagCriterion = "WCAG 4.1.2 A",
                        impact = "Serious",
                        message = "Editable text field (${nodeLabel(node)}) lacks an accessible label or hint.",
                        composeFixHint = "TextField(value = ..., onValueChange = ..., label = { Text(\"Label\") })",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 4: EditTextValue (WCAG 4.1.2 A, Critical)
            if (isEditText && node.text.isNotBlank() && node.contentDesc.isBlank() && node.resolvedAccessibleName.isBlank()) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "EditTextValue",
                        wcagCriterion = "WCAG 4.1.2 A",
                        impact = "Critical",
                        message = "Editable text field (${nodeLabel(node)}) contains text '${node.text}' but exposes no label semantics.",
                        composeFixHint = "TextField(value = ..., label = { Text(\"Label\") })",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 5: CheckBoxName (WCAG 4.1.2 A, Serious)
            val isCheckBox = node.checkable && !node.className.contains("Switch", ignoreCase = true)
            if (isCheckBox && node.resolvedAccessibleName.isBlank()) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "CheckBoxName",
                        wcagCriterion = "WCAG 4.1.2 A",
                        impact = "Serious",
                        message = "Checkable component (${nodeLabel(node)}) lacks an accessible label.",
                        composeFixHint = "Row(Modifier.toggleable(...)) { Checkbox(...); Text(\"Label\") }",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 6: SwitchName (WCAG 4.1.2 A, Critical)
            val isSwitch = node.className.contains("Switch", ignoreCase = true)
            if (isSwitch && node.resolvedAccessibleName.isBlank()) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "SwitchName",
                        wcagCriterion = "WCAG 4.1.2 A",
                        impact = "Critical",
                        message = "Switch component (${nodeLabel(node)}) lacks an accessible label.",
                        composeFixHint = "Row(Modifier.toggleable(...)) { Switch(...); Text(\"Setting\") }",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 7: ColorContrast (WCAG 1.4.3 AA, Serious)
            if (screenshot != null && node.text.isNotBlank()) {
                val contrastResult = ContrastAnalyzer.analyze(screenshot, node)
                if (contrastResult != null && contrastResult.isViolation) {
                    violations.add(
                        A11yViolation(
                            index = badgeIndex++,
                            axeRuleId = "ColorContrast",
                            wcagCriterion = "WCAG 1.4.3 AA",
                            impact = "Serious",
                            message = "Text '${node.text}' has low contrast ratio of ${contrastResult.ratio}:1 (minimum required: ${contrastResult.requiredRatio}:1).",
                            composeFixHint = "Increase contrast between text color and background color to at least ${contrastResult.requiredRatio}:1.",
                            node = nodeNoChildren,
                        )
                    )
                }
            }

            // Rule 8: TouchTargetSize (WCAG 2.5.5 AAA / Material 3, Moderate)
            val minTargetDp = if (strictMaterial3) 48 else 44
            val isInteractive = node.clickable || node.longClickable || node.checkable
            if (isInteractive && (node.widthDp < minTargetDp || node.heightDp < minTargetDp)) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "TouchTargetSize",
                        wcagCriterion = if (strictMaterial3) "Material 3 / WCAG 2.5.5 AAA" else "WCAG 2.5.5 AAA",
                        impact = "Moderate",
                        message = "Interactive target size (${nodeLabel(node)}) is ${node.widthDp}x${node.heightDp} dp, smaller than required ${minTargetDp}x${minTargetDp} dp.",
                        composeFixHint = "Modifier.sizeIn(minWidth = $minTargetDp.dp, minHeight = $minTargetDp.dp)",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 9: TouchTargetSpacing (WCAG 2.5.8 AA, Serious)
            if (isInteractive && (node.widthDp < 24 || node.heightDp < 24)) {
                val centerAX = (node.boundsPx.left + node.boundsPx.right) / 2.0
                val centerAY = (node.boundsPx.top + node.boundsPx.bottom) / 2.0

                val closeOther = allNodes.firstOrNull { other ->
                    other.id != node.id && (other.clickable || other.longClickable || other.checkable) && run {
                        val centerBX = (other.boundsPx.left + other.boundsPx.right) / 2.0
                        val centerBY = (other.boundsPx.top + other.boundsPx.bottom) / 2.0
                        val distPx = sqrt((centerAX - centerBX) * (centerAX - centerBX) + (centerAY - centerBY) * (centerAY - centerBY))
                        val scale = node.boundsPx.width / node.widthDp.toDouble()
                        val distDp = distPx / scale
                        distDp < 24.0
                    }
                }

                if (closeOther != null) {
                    violations.add(
                        A11yViolation(
                            index = badgeIndex++,
                            axeRuleId = "TouchTargetSpacing",
                            wcagCriterion = "WCAG 2.5.8 AA",
                            impact = "Serious",
                            message = "Interactive target (${nodeLabel(node)}) is smaller than 24dp and is closer than 24dp to adjacent target (${nodeLabel(closeOther)}).",
                            composeFixHint = "Increase padding or spacing between adjacent touch targets to at least 24dp (recommended 48dp).",
                            node = nodeNoChildren,
                        )
                    )
                }
            }

            // Rule 10: NestedFocusableElement (WCAG 4.1.2 A, Critical)
            val parentClickable = ancestors.any { it.clickable || it.longClickable }
            if (isInteractive && parentClickable) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "NestedFocusableElement",
                        wcagCriterion = "WCAG 4.1.2 A",
                        impact = "Critical",
                        message = "Interactive element (${nodeLabel(node)}) is nested inside another clickable parent layout.",
                        composeFixHint = "Remove Modifier.clickable from parent layout or use Modifier.clearAndSetSemantics {} on parent.",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 11: LabelInName (WCAG 2.5.3 A, Serious)
            if (node.text.isNotBlank() && node.contentDesc.isNotBlank()) {
                val visibleTextLower = node.text.trim().lowercase()
                val contentDescLower = node.contentDesc.trim().lowercase()
                if (!contentDescLower.contains(visibleTextLower)) {
                    violations.add(
                        A11yViolation(
                            index = badgeIndex++,
                            axeRuleId = "LabelInName",
                            wcagCriterion = "WCAG 2.5.3 A",
                            impact = "Serious",
                            message = "Content description '${node.contentDesc}' does not contain visible text '${node.text}'.",
                            composeFixHint = "Ensure contentDescription includes visible text '${node.text}'.",
                            node = nodeNoChildren,
                        )
                    )
                } else if (!contentDescLower.startsWith(visibleTextLower)) {
                    // Rule 12: LabelAtFront (Best Practice, Minor)
                    violations.add(
                        A11yViolation(
                            index = badgeIndex++,
                            axeRuleId = "LabelAtFront",
                            wcagCriterion = "Best Practice",
                            impact = "Minor",
                            message = "Content description '${node.contentDesc}' contains visible text '${node.text}' but does not start with it.",
                            composeFixHint = "Position visible text '${node.text}' at the start of contentDescription.",
                            node = nodeNoChildren,
                        )
                    )
                }
            }

            // Rule 13: FocusableText (WCAG 1.3.2 A, Critical)
            val isLeafNode = node.children.isEmpty()
            val anyAncestorFocusable = ancestors.any { it.focusable || it.clickable || it.longClickable }
            if (isLeafNode && node.text.isNotBlank() && !node.focusable && !anyAncestorFocusable) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "FocusableText",
                        wcagCriterion = "WCAG 1.3.2 A",
                        impact = "Critical",
                        message = "Visible text '${node.text}' is not focusable by screen readers and not in a focusable parent.",
                        composeFixHint = "Add Modifier.focusable() or enclose inside a focusable layout.",
                        node = nodeNoChildren,
                    )
                )
            }

            // Rule 14: InaccessibleAction (WCAG 2.1.1 A, Critical)
            val anyAncestorFocusableOnly = ancestors.any { it.focusable }
            if ((node.clickable || node.longClickable) && !node.focusable && !anyAncestorFocusableOnly) {
                violations.add(
                    A11yViolation(
                        index = badgeIndex++,
                        axeRuleId = "InaccessibleAction",
                        wcagCriterion = "WCAG 2.1.1 A",
                        impact = "Critical",
                        message = "Clickable element (${nodeLabel(node)}) has focusable == false and cannot be reached by screen reader focus.",
                        composeFixHint = "Set focusable = true or apply Modifier.focusable() so screen readers can navigate to it.",
                        node = nodeNoChildren,
                    )
                )
            }
        }

        return violations
    }

    private fun flattenTree(nodes: List<UiNode>): List<Pair<UiNode, List<UiNode>>> {
        val result = mutableListOf<Pair<UiNode, List<UiNode>>>()
        fun walk(node: UiNode, ancestors: List<UiNode>) {
            result.add(Pair(node, ancestors))
            for (child in node.children) {
                walk(child, ancestors + node)
            }
        }
        for (root in nodes) {
            walk(root, emptyList())
        }
        return result
    }
}
