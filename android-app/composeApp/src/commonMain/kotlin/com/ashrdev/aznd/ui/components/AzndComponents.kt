package com.ashrdev.aznd.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.ui.theme.AzndStyle
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.azndFill
import com.ashrdev.aznd.ui.theme.withOpacity
import com.ashrdev.aznd.ui.theme.drawTaperLine
import com.ashrdev.aznd.ui.theme.taperEdge
import androidx.compose.ui.draw.drawBehind
import com.ashrdev.aznd.ui.decor.DecorTypes
import com.ashrdev.aznd.ui.decor.decorated
import com.ashrdev.aznd.ui.decor.hasDecorBehind

// Drop-in replacements for the Material3 components of the same name. Every screen imports these
// (not androidx.compose.material3.Card etc.) so the Appearance settings apply everywhere: border widths,
// and the gradient / pattern fills of cards, buttons, the top bar, dialogs and text fields.

/** A border of [width] in [color], or none when the width is 0. */
private fun borderOf(width: Dp, color: Color): BorderStroke? = if (width > 0.dp) BorderStroke(width, color) else null

/** The border colour of [el]: its own override from the theme editor, else the theme's outline. */
private fun AzndStyle.borderColorOf(el: com.ashrdev.aznd.ui.theme.ShapeElement): Color = shapes[el]?.borderColor?.let { Color(it) } ?: outline

private fun AzndStyle.edge(width: Dp, line: Boolean, el: com.ashrdev.aznd.ui.theme.ShapeElement): BorderStroke? = if (line) null else borderOf(width, borderColorOf(el))

private fun AzndStyle.underline(width: Dp, line: Boolean, inset: Dp, el: com.ashrdev.aznd.ui.theme.ShapeElement): Modifier =
    if (line && width > 0.dp) Modifier.taperEdge(borderTaper, borderColorOf(el), width, top = false, inset = inset) else Modifier

/**
 * A card. With no [colors] it takes the theme's Cards fill (or, with [highlight], the Highlight cards fill).
 * Passing [colors] opts out of the theme fill and uses exactly those colours (error cards, translucent
 * placeholders ...).
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    colors: CardColors? = null,
    highlight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val style = LocalAzndStyle.current
    val el = if (highlight) com.ashrdev.aznd.ui.theme.ShapeElement.HIGHLIGHT else com.ashrdev.aznd.ui.theme.ShapeElement.CARD
    val ov = style.shapes[el] ?: style.shapes[com.ashrdev.aznd.ui.theme.ShapeElement.CARD].takeIf { highlight }
    val borderWidth = ov?.border?.dp ?: style.cardBorder
    val borderLine = ov?.borderLine ?: style.cardBorderLine
    val border = style.edge(borderWidth, borderLine, el)
    val corner = ov?.corner ?: style.cardCorner
    val line = style.underline(borderWidth, borderLine, corner.dp, el)
    val fill = style.fill(if (highlight) ThemeColor.HIGHLIGHT else ThemeColor.CARD).withOpacity(ov?.opacity)
    // Strongly rounded corners cut into the content: give it the extra room they need (0 at ordinary radii).
    val extra = com.ashrdev.aznd.ui.theme.cornerExtraPad(corner.dp) + (ov?.padding?.dp ?: 0.dp)
    val textScale = ov?.textScale
    val body: @Composable ColumnScope.() -> Unit = {
        val inner: @Composable () -> Unit = {
            if (extra > 0.dp) Column(Modifier.padding(extra)) { content() } else content()
        }
        if (textScale != null && textScale != 1f) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * textScale)
            ) { inner() }
        } else inner()
    }
    val decorType = if (highlight) DecorTypes.HIGHLIGHT else DecorTypes.CARD
    // Decorations behind the content need the card's own fill painted under them, so the see-through path is used.
    val decorBehind = colors == null && hasDecorBehind(decorType)
    if (colors == null && (!fill.isPlain || ov?.opacity != null || decorBehind)) {
        // The card itself is see-through; the fill is painted behind it.
        val shape = if (ov?.corner != null) androidx.compose.foundation.shape.RoundedCornerShape(corner.dp) else CardDefaults.shape
        androidx.compose.material3.Card(
            modifier = modifier.decorated(decorType, corner.dp).azndFill(fill, shape).decorated(decorType, corner.dp, behind = true).then(line),
            shape = shape,
            colors = CardDefaults.cardColors(
                containerColor = Color.Transparent,
                contentColor = if (highlight) style.onHighlight else style.onCard
            ),
            border = border,
            content = body
        )
    } else {
        androidx.compose.material3.Card(
            modifier = modifier.decorated(decorType, corner.dp).then(line),
            shape = if (ov?.corner != null) androidx.compose.foundation.shape.RoundedCornerShape(corner.dp) else CardDefaults.shape,
            colors = colors ?: if (highlight) {
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            } else {
                CardDefaults.cardColors()
            },
            border = border,
            content = body
        )
    }
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalAzndStyle.current
    val fill = style.fill(ThemeColor.BUTTON)
    val custom = enabled && !fill.isPlain
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = (if (custom) modifier.azndFill(fill, style.buttonShape) else modifier)
            .then(style.underline(style.filledButtonBorder, style.filledButtonBorderLine, style.buttonCorner.dp, com.ashrdev.aznd.ui.theme.ShapeElement.BUTTON))
            .decorated(DecorTypes.BUTTON, style.buttonCorner.dp),
        enabled = enabled,
        shape = style.buttonShape,
        colors = if (custom) ButtonDefaults.buttonColors(containerColor = Color.Transparent) else ButtonDefaults.buttonColors(),
        border = style.edge(style.filledButtonBorder, style.filledButtonBorderLine, com.ashrdev.aznd.ui.theme.ShapeElement.BUTTON),
        content = content
    )
}

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalAzndStyle.current
    val fill = style.fill(ThemeColor.HIGHLIGHT)
    val custom = enabled && !fill.isPlain
    androidx.compose.material3.FilledTonalButton(
        onClick = onClick,
        modifier = (if (custom) modifier.azndFill(fill, style.buttonShape) else modifier)
            .then(style.underline(style.filledButtonBorder, style.filledButtonBorderLine, style.buttonCorner.dp, com.ashrdev.aznd.ui.theme.ShapeElement.BUTTON))
            .decorated(DecorTypes.BUTTON, style.buttonCorner.dp),
        enabled = enabled,
        shape = style.buttonShape,
        colors = if (custom) ButtonDefaults.filledTonalButtonColors(containerColor = Color.Transparent) else ButtonDefaults.filledTonalButtonColors(),
        border = style.edge(style.filledButtonBorder, style.filledButtonBorderLine, com.ashrdev.aznd.ui.theme.ShapeElement.BUTTON),
        content = content
    )
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalAzndStyle.current
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        modifier = modifier.then(style.underline(style.outlinedButtonBorder, style.outlinedButtonBorderLine, style.buttonCorner.dp, com.ashrdev.aznd.ui.theme.ShapeElement.BUTTON))
            .decorated(DecorTypes.BUTTON, style.buttonCorner.dp),
        enabled = enabled,
        shape = style.buttonShape,
        border = style.edge(style.outlinedButtonBorder, style.outlinedButtonBorderLine, com.ashrdev.aznd.ui.theme.ShapeElement.BUTTON),
        content = content
    )
}

/**
 * Outlined text field. With the border at its default 1 dp (or the plain-colour no-border look) this is
 * Material's own field. Any other border width, or a gradient / pattern Cards fill behind a borderless
 * field, needs the field assembled from Material's parts ([CustomOutlinedField]).
 */
@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    singleLine: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    textStyle: TextStyle = LocalTextStyle.current,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    /**
     * Greyed text shown inside the box while it is EMPTY (e.g. a projected value). With it, the
     * label always sits on the border, so label and display value are both visible. It is never
     * part of [value].
     */
    displayWhenEmpty: String? = null,
    /** A small control inside the box at its end (e.g. the running workout's weight suggestion). */
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val style = LocalAzndStyle.current
    val width = style.fieldBorder
    val cardFill = style.fill(ThemeColor.CARD)
    // Capped so the label and text (16 dp in) never meet a strongly rounded corner.
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(((style.shapes[com.ashrdev.aznd.ui.theme.ShapeElement.FIELD]?.corner ?: style.cardCorner) * 0.67f).coerceAtMost(20f).dp)

    val underline = style.fieldBorderLine && width > 0.dp
    // Material's own field hides the label inside an empty box, so a display value needs the hand-built one.
    val needsCustom = displayWhenEmpty != null || underline || if (width <= 0.dp) !cardFill.isPlain else width != 1.dp
    if (needsCustom) {
        CustomOutlinedField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.then(style.underline(width, underline, (style.cardCorner * 0.33f).dp, com.ashrdev.aznd.ui.theme.ShapeElement.FIELD)),
            label = label,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            textStyle = textStyle,
            fill = if (width <= 0.dp) cardFill else null,
            shape = shape,
            borderWidth = if (underline) 0.dp else width,
            keyboardActions = keyboardActions,
            displayWhenEmpty = displayWhenEmpty,
            trailingIcon = trailingIcon
        )
        return
    }

    val colors = if (width > 0.dp) {
        fieldColors(style)
    } else {
        fieldColors(style).copy(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            focusedContainerColor = style.card,
            unfocusedContainerColor = style.card
        )
    }
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        textStyle = textStyle,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = colors
    )
}

/** Material's field colours with the theme's own border colour and text colour for fields (Text fields in the theme editor) where it sets them. */
@Composable
private fun fieldColors(style: AzndStyle): TextFieldColors {
    val ov = style.shapes[com.ashrdev.aznd.ui.theme.ShapeElement.FIELD]
    val base = OutlinedTextFieldDefaults.colors()
    val border = ov?.borderColor?.let { Color(it) }
    val text = ov?.textColor?.let { Color(it) }
    return base.copy(
        focusedIndicatorColor = border ?: base.focusedIndicatorColor,
        unfocusedIndicatorColor = border ?: base.unfocusedIndicatorColor,
        focusedTextColor = text ?: base.focusedTextColor,
        unfocusedTextColor = text ?: base.unfocusedTextColor
    )
}

/**
 * The same field Material builds, put together by hand so the border thickness and the container's fill
 * can be chosen: a BasicTextField with Material's decoration box and container.
 */
@Composable
private fun CustomOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    label: @Composable (() -> Unit)?,
    singleLine: Boolean,
    keyboardOptions: KeyboardOptions,
    textStyle: TextStyle,
    fill: com.ashrdev.aznd.ui.theme.ResolvedFill?,
    shape: Shape,
    borderWidth: Dp,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    displayWhenEmpty: String? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val noBorder = borderWidth <= 0.dp
    val style = LocalAzndStyle.current
    val colors: TextFieldColors = if (noBorder) {
        fieldColors(style).copy(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent
        )
    } else {
        fieldColors(style)
    }
    val own = style.shapes[com.ashrdev.aznd.ui.theme.ShapeElement.FIELD]?.textColor?.let { Color(it) }
    val textColor = own ?: if (textStyle.color != Color.Unspecified) textStyle.color else scheme.onSurface
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            // Room above the box for the label when it floats up onto the border.
            .then(if (label != null) Modifier.padding(top = Space.sm) else Modifier)
            .defaultMinSize(minWidth = 280.dp, minHeight = 56.dp),
        textStyle = textStyle.merge(TextStyle(color = textColor)),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        interactionSource = interactionSource,
        decorationBox = { innerTextField ->
            val showDisplay = displayWhenEmpty != null && value.isEmpty()
            OutlinedTextFieldDefaults.DecorationBox(
                // A non-empty value here keeps the label up on the border while the display value shows.
                value = if (displayWhenEmpty != null && value.isEmpty()) " " else value,
                innerTextField = {
                    Box {
                        if (showDisplay) {
                            androidx.compose.material3.Text(
                                text = displayWhenEmpty.orEmpty(),
                                style = textStyle.merge(TextStyle(color = scheme.onSurfaceVariant.copy(alpha = 0.6f))),
                                maxLines = 1
                            )
                        }
                        innerTextField()
                    }
                },
                enabled = true,
                singleLine = singleLine,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                label = label,
                trailingIcon = trailingIcon,
                colors = colors,
                container = {
                    if (fill != null) Box(Modifier.fillMaxSize().azndFill(fill, shape))
                    OutlinedTextFieldDefaults.Container(
                        enabled = true,
                        isError = false,
                        interactionSource = interactionSource,
                        colors = colors,
                        shape = shape,
                        focusedBorderThickness = if (noBorder) 0.dp else borderWidth + 1.dp,
                        unfocusedBorderThickness = if (noBorder) 0.dp else borderWidth
                    )
                }
            )
        }
    )
}

/**
 * Drop-in for Material's AlertDialog: with a gradient / pattern Cards fill the dialog's surface is painted
 * with it. Otherwise it is Material's dialog, untouched.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    val azStyle = LocalAzndStyle.current
    val fill = azStyle.fill(ThemeColor.CARD)
    val dialogOv = azStyle.shapes[com.ashrdev.aznd.ui.theme.ShapeElement.DIALOG]
    // A border colour set for dialogs draws a frame at the cards' border width (1 dp when cards have none).
    val frame = dialogOv?.borderColor?.let { c ->
        Modifier.border(azStyle.cardBorder.coerceAtLeast(1.dp), Color(c), AlertDialogDefaults.shape)
    } ?: Modifier
    val ink = dialogOv?.textColor?.let { Color(it) }
    // Dialog corners are the large shape; its content gets the room a strong rounding needs.
    val extra = com.ashrdev.aznd.ui.theme.cornerExtraPad((LocalAzndStyle.current.cardCorner * 1.33f).dp, basePad = 16.dp)
    fun pad(c: @Composable (() -> Unit)?): @Composable (() -> Unit)? =
        if (c == null || extra <= 0.dp) c else ({ Box(Modifier.padding(horizontal = extra)) { c() } })
    val title = pad(title)
    val text = pad(text)
    val confirmButton: @Composable () -> Unit = pad(confirmButton)!!
    val dismissButton = pad(dismissButton)
    if (fill.isPlain) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier.then(frame),
            dismissButton = dismissButton,
            title = title,
            text = text,
            titleContentColor = ink ?: AlertDialogDefaults.titleContentColor,
            textContentColor = ink ?: AlertDialogDefaults.textContentColor,
            properties = properties
        )
    } else {
        val shape = AlertDialogDefaults.shape
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier.then(frame).azndFill(fill, shape),
            dismissButton = dismissButton,
            title = title,
            text = text,
            titleContentColor = ink ?: AlertDialogDefaults.titleContentColor,
            textContentColor = ink ?: AlertDialogDefaults.textContentColor,
            shape = shape,
            containerColor = Color.Transparent,
            properties = properties
        )
    }
}
