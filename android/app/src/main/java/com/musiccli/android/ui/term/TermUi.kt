package com.musiccli.android.ui.term

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

data class TermTab(val label: String, val short: String)

data class TermAction(
    val label: String,
    val onClick: () -> Unit,
    val primary: Boolean = false,
)

/** Computes progress ratio [0..1] from a touch x coordinate and track width. */
fun seekRatio(x: Float, width: Float): Float =
    if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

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
    textDecoration = if (underline) androidx.compose.ui.text.style.TextDecoration.Underline else null,
)

private fun textOn(bg: Color): Color =
    if (bg.luminance() > 0.45f) Term.onAccent else Term.onPrimary

/** Splits "1 локальные" / "F1 треки" into "[1]" / "[F1]" and the caption. */
private fun splitNumbered(raw: String): Pair<String?, String> {
    val trimmed = raw.trim()
    val space = trimmed.indexOf(' ')
    if (space > 0) {
        val first = trimmed.substring(0, space)
        val hasDigit = first.any { it.isDigit() }
        if (hasDigit && first.all { it.isLetterOrDigit() }) {
            return "[$first]" to trimmed.substring(space + 1).trim()
        }
    }
    return null to trimmed
}

@Composable
fun TermTabsRow(
    items: List<TermTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fullWidth = items.sumOf { (it.label.length + 4) * 8.0 }
        val compact = maxWidth.value < fullWidth
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, tab ->
                val active = index == selected
                val (number, caption) = splitNumbered(if (compact) tab.short else tab.label)
                Box(
                    Modifier
                        .termClick { onSelect(index) }
                        .defaultMinSize(minHeight = 44.dp)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (number != null) {
                            BasicText(
                                text = number,
                                style = termStyle(if (active) Term.dim else Term.far, fontSize = 13),
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        BasicText(
                            text = caption,
                            style = termStyle(
                                color = if (active) Term.text else Term.dim,
                                fontSize = 13,
                                bold = active,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    if (active) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(Term.cyan),
                        )
                    }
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
            val (number, caption) = splitNumbered(label)
            Box(
                Modifier
                    .termClick { onSelect(index) }
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (number != null) {
                        BasicText(
                            text = number,
                            style = termStyle(if (active) activeColor else Term.dim, fontSize = 12),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    BasicText(
                        text = caption,
                        style = termStyle(
                            color = if (active) activeColor else Term.dim,
                            fontSize = 12,
                            bold = active,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (active) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(activeColor),
                    )
                }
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
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(TermRadius.md)
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .background(Term.surface, shape)
            .border(1.dp, if (focused) Term.cyan else Term.border, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = leading.trim().ifEmpty { "/" },
            style = termStyle(if (focused) Term.cyan else Term.dim, fontSize = 14, bold = true),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 28.dp)
                .onFocusChanged { focused = it.isFocused },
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
                            style = termStyle(Term.dim, fontSize = 14),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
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
        selected -> Term.text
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
            .background(if (selected) Term.surface else Color.Transparent)
            .then(if (onClick != null) Modifier.termClick(onClick = onClick) else Modifier)
            .drawBehind {
                val line = 1.dp.toPx()
                val inset = 12.dp.toPx()
                drawRect(
                    color = Term.divider,
                    topLeft = Offset(inset, size.height - line),
                    size = Size((size.width - inset * 2f).coerceAtLeast(0f), line),
                )
                if (selected) {
                    drawRect(color = accent, size = Size(2.dp.toPx(), size.height))
                }
            }
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                fontSize = 14,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TermActions(
    actions: List<TermAction>,
    status: String? = null,
    onStatusDismiss: (() -> Unit)? = null,
    info: String? = null,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(TermRadius.md)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (status != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .then(if (onStatusDismiss != null) Modifier.termClick { onStatusDismiss() } else Modifier)
                    .background(Term.surface, shape)
                    .border(1.dp, Term.yellow, shape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "! $status",
                    modifier = Modifier.weight(1f),
                    style = termStyle(Term.yellow, fontSize = 13, bold = true),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onStatusDismiss != null) {
                    BasicText(
                        text = "×",
                        modifier = Modifier.padding(start = 8.dp),
                        style = termStyle(Term.yellow, fontSize = 16, bold = true),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        if (actions.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                actions.forEach { action -> TermActionButton(action) }
            }
        }
        if (info != null) {
            BasicText(
                text = info,
                modifier = Modifier.padding(horizontal = 4.dp),
                style = termStyle(Term.dim, fontSize = 11),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TermActionButton(action: TermAction) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(TermRadius.md)
    val bg = when {
        action.primary -> Term.cyan
        pressed -> Term.bgSelected
        else -> Color.Transparent
    }
    val borderColor = if (action.primary) Term.cyan else if (pressed) Term.borderStrong else Term.border
    val textColor = if (action.primary) textOn(Term.cyan) else Term.text
    Box(
        Modifier
            .defaultMinSize(minHeight = 44.dp)
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = action.onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = action.label,
            style = termStyle(textColor, fontSize = 14, bold = true),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun TermDialog(
    title: String,
    onDismiss: () -> Unit,
    border: Color = Term.border,
    buttons: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(TermRadius.lg)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .background(Term.surface, shape)
                .border(1.dp, border, shape)
                .padding(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = termStyle(Term.text, fontSize = 16, bold = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier
                        .termClick(onClick = onDismiss)
                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "×",
                        style = termStyle(Term.muted, fontSize = 18, bold = true),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Term.divider))
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
            if (buttons != null) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Term.divider))
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = buttons,
                )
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
    primary: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(TermRadius.md)
    val bg = when {
        primary && enabled -> color
        !enabled -> Color.Transparent
        pressed -> Term.bgSelected
        else -> Color.Transparent
    }
    val borderColor = when {
        !enabled -> Term.far
        primary -> color
        pressed -> Term.borderStrong
        else -> Term.border
    }
    val textColor = when {
        !enabled -> Term.far
        primary -> textOn(color)
        pressed -> Term.text
        else -> color
    }
    Box(
        modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = termStyle(textColor, fontSize = 14, bold = true),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TermChipButton(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    color: Color = Term.cyan,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    minHeight: Dp = 44.dp,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(TermRadius.md)
    val bg = when {
        !enabled -> Color.Transparent
        selected -> color.copy(alpha = 0.14f)
        pressed -> Term.bgSelected
        else -> Color.Transparent
    }
    val borderColor = when {
        !enabled -> Term.far
        selected -> color
        pressed -> Term.borderStrong
        else -> Term.border
    }
    val textColor = when {
        !enabled -> Term.far
        selected -> color
        else -> Term.text
    }
    Box(
        modifier
            .defaultMinSize(minHeight = minHeight)
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = termStyle(textColor, fontSize = 14, bold = selected),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun TermBadge(
    text: String,
    color: Color = Term.cyan,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .background(color.copy(alpha = 0.18f), RoundedCornerShape(TermRadius.sm))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text.uppercase(),
            style = termStyle(color, fontSize = 10, bold = true),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun TermCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(TermRadius.md)
    Column(
        modifier
            .background(Term.surface, shape)
            .border(1.dp, Term.border, shape)
            .then(if (onClick != null) Modifier.termClick(onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content,
    )
}

@Composable
fun TermSeekBar(
    ratio: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val r = ratio.coerceIn(0f, 1f)
    Box(
        modifier
            .height(44.dp)
            .pointerInput(enabled, onSeek) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (size.width > 0) onSeek(seekRatio(down.position.x, size.width.toFloat()))
                    drag(down.id) { change ->
                        change.consume()
                        if (size.width > 0) onSeek(seekRatio(change.position.x, size.width.toFloat()))
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackH = 6.dp.toPx()
            val knobR = 7.dp.toPx()
            val cy = size.height / 2f
            val left = knobR
            val right = size.width - knobR
            val usable = (right - left).coerceAtLeast(0f)
            val knobX = left + usable * r
            val alpha = if (enabled) 1f else 0.45f
            drawRoundRect(
                color = Term.progressRest.copy(alpha = alpha),
                topLeft = Offset(left, cy - trackH / 2f),
                size = Size(usable, trackH),
                cornerRadius = CornerRadius(trackH / 2f),
            )
            drawRoundRect(
                color = Term.cyan.copy(alpha = alpha),
                topLeft = Offset(left, cy - trackH / 2f),
                size = Size((knobX - left).coerceAtLeast(0f), trackH),
                cornerRadius = CornerRadius(trackH / 2f),
            )
            drawCircle(
                color = Term.progressFill.copy(alpha = alpha),
                radius = knobR,
                center = Offset(knobX, cy),
            )
        }
    }
}

@Composable
fun TermField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    password: Boolean = false,
    placeholder: String = "",
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(TermRadius.md)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotEmpty()) {
            BasicText(
                text = label,
                style = termStyle(Term.muted, fontSize = 11),
                maxLines = 1,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
                .background(Term.surface, shape)
                .border(1.dp, if (!enabled) Term.far else if (focused) Term.cyan else Term.border, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .onFocusChanged { focused = it.isFocused },
            enabled = enabled,
            singleLine = true,
            textStyle = termStyle(if (enabled) Term.text else Term.far, fontSize = 14),
            cursorBrush = SolidColor(Term.cyan),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        BasicText(
                            text = placeholder,
                            style = termStyle(Term.dim, fontSize = 14),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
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
