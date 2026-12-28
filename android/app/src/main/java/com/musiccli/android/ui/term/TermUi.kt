package com.musiccli.android.ui.term

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

data class TermTab(val label: String, val short: String)

@Composable
private fun Modifier.termClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    if (!enabled) return this
    val source = remember { MutableInteractionSource() }
    return clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
}

private fun termStyle(
    color: Color,
    fontSize: Int = 13,
    bold: Boolean = false,
    underline: Boolean = false,
) = TextStyle(
    color = color,
    fontFamily = TermMono,
    fontSize = fontSize.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    textDecoration = if (underline) TextDecoration.Underline else null,
)

@Composable
fun TermTabsRow(
    items: List<TermTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fullWidth = items.sumOf { it.label.length } * 8 + items.size * 20
        val compact = maxWidth.value < fullWidth
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, tab ->
                val active = index == selected
                val text = if (compact) tab.short else tab.label
                Box(
                    Modifier
                        .termClick { onSelect(index) }
                        .defaultMinSize(minHeight = 36.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = text,
                        style = termStyle(
                            color = if (active) Color.White else Term.muted,
                            bold = active,
                            underline = active,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
fun TermSubTabs(
    items: List<String>,
    selected: Int,
    activeColor: Color = Term.cyan,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                Modifier
                    .termClick { onSelect(index) }
                    .defaultMinSize(minHeight = 36.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = label,
                    style = termStyle(
                        color = if (active) activeColor else Term.muted,
                        bold = active,
                        underline = active,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun TermSearchLine(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSubmit: () -> Unit,
    leading: String = " / ",
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = leading,
            style = termStyle(Term.cyan, fontSize = 14, bold = true),
            maxLines = 1,
            softWrap = false,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).heightIn(min = 36.dp),
            singleLine = true,
            textStyle = termStyle(Term.text, fontSize = 14),
            cursorBrush = SolidColor(Term.cyan),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        BasicText(
                            text = placeholder,
                            style = termStyle(Term.auxDim, fontSize = 14),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
fun TermRow(
    prefix: String = "  ",
    label: String,
    right: String? = null,
    selected: Boolean = false,
    playing: Boolean = false,
    disabled: Boolean = false,
    accent: Color = Term.cyan,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val labelColor = when {
        disabled -> Term.far
        playing -> accent
        selected -> Color.White
        else -> Term.text
    }
    val prefixColor = when {
        disabled -> Term.far
        playing -> accent
        selected -> accent
        else -> Term.dim
    }
    val rightColor = when {
        disabled -> Term.far
        selected -> Term.rowRightSelected
        else -> Term.rowRight
    }
    Row(
        modifier
            .fillMaxWidth()
            .background(if (selected) Term.bgSelected else Color.Transparent)
            .then(if (onClick != null) Modifier.termClick(onClick = onClick) else Modifier)
            .defaultMinSize(minHeight = 36.dp)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = prefix,
            style = termStyle(prefixColor, bold = playing),
            maxLines = 1,
            softWrap = false,
        )
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = termStyle(
                color = labelColor,
                bold = selected || playing,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (right != null) {
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = right,
                style = termStyle(rightColor, fontSize = 12),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun TermFooter(
    hints: List<Pair<String, String>>,
    onHint: (String) -> Unit,
    status: String? = null,
    onStatusDismiss: (() -> Unit)? = null,
    info: String? = null,
    modifier: Modifier = Modifier,
) {
    if (status != null) {
        Row(
            modifier
                .fillMaxWidth()
                .termClick(enabled = onStatusDismiss != null) { onStatusDismiss?.invoke() }
                .defaultMinSize(minHeight = 32.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "  ! $status",
                modifier = Modifier.weight(1f),
                style = termStyle(Term.yellow, bold = true),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onStatusDismiss != null) {
                BasicText(
                    text = "×",
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                    style = termStyle(Term.yellow, fontSize = 14, bold = true),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        return
    }
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .defaultMinSize(minHeight = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { (key, label) ->
            Row(
                Modifier
                    .termClick { onHint(key) }
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = key,
                    style = termStyle(Term.key, fontSize = 12, bold = true),
                    maxLines = 1,
                    softWrap = false,
                )
                BasicText(
                    text = " $label",
                    style = termStyle(Term.keyDim, fontSize = 12),
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(8.dp))
            }
        }
        if (info != null) {
            BasicText(
                text = info,
                modifier = Modifier.padding(start = 4.dp, end = 8.dp),
                style = termStyle(Term.keyDim, fontSize = 12),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun TermDialog(
    title: String,
    onDismiss: () -> Unit,
    border: Color = Term.border,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .background(Term.bg)
                .border(1.dp, border)
                .padding(12.dp),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = termStyle(Color.White, fontSize = 14, bold = true),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        Modifier
                            .termClick(onClick = onDismiss)
                            .defaultMinSize(minHeight = 32.dp)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = "[×]",
                            style = termStyle(Term.muted, fontSize = 13),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(border))
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}

@Composable
fun TermButton(
    label: String,
    onClick: () -> Unit,
    color: Color = Term.cyan,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .termClick(enabled = enabled, onClick = onClick)
            .defaultMinSize(minHeight = 36.dp)
            .border(1.dp, if (enabled) color else Term.far)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = termStyle(if (enabled) color else Term.far, bold = enabled),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun TermProgressText(
    ratio: Float,
    barWidth: Int = 20,
    modifier: Modifier = Modifier,
) {
    val width = barWidth.coerceAtLeast(1)
    val r = ratio.coerceIn(0f, 1f)
    val knob = kotlin.math.round((width - 1) * r).toInt().coerceIn(0, width - 1)
    val filled = "━".repeat(knob)
    val rest = "─".repeat(width - knob - 1)
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = Term.progressFill)) { append(filled) }
        withStyle(SpanStyle(color = Term.progressKnob, fontWeight = FontWeight.Bold)) { append("●") }
        withStyle(SpanStyle(color = Term.progressRest)) { append(rest) }
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(fontFamily = TermMono, fontSize = 13.sp),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
fun TermLabel(
    text: String,
    color: Color = Term.muted,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = termStyle(color, fontSize = 12),
    )
}

@Composable
fun TermInfo(
    text: String,
    color: Color = Term.dim,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = termStyle(color, fontSize = 12),
    )
}
