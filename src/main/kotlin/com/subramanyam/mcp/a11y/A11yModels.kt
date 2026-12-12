package com.subramanyam.mcp.a11y

import kotlinx.serialization.Serializable

@Serializable
data class BoundsPx(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    override fun toString(): String = "[$left,$top][$right,$bottom]"
}

@Serializable
data class UiNode(
    val id: Int,
    val text: String,
    val contentDesc: String,
    val resourceId: String,
    val className: String,
    val packageName: String,
    val clickable: Boolean,
    val longClickable: Boolean,
    val focusable: Boolean,
    val checkable: Boolean,
    val checked: Boolean,
    val enabled: Boolean,
    val password: Boolean,
    val selected: Boolean,
    val heading: Boolean,
    val boundsPx: BoundsPx,
    val widthDp: Int,
    val heightDp: Int,
    val resolvedAccessibleName: String,
    val children: List<UiNode> = emptyList(),
)

@Serializable
data class A11yViolation(
    val index: Int,
    val axeRuleId: String,
    val wcagCriterion: String,
    val impact: String, // "Critical", "Serious", "Moderate", "Minor"
    val message: String,
    val composeFixHint: String,
    val node: UiNode,
)
