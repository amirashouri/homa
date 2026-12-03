package com.homa.sms.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.util.KeyboardLanguage
import kotlinx.coroutines.delay

/**
 * Borderless, pill-shaped composer matching the Google Messages send bar:
 * a filled rounded container with the send action sitting inside it.
 *
 * [trailingContent] sits in a row *above* the pill (counter, schedule, SIM on
 * the thread screen, where several controls would squeeze the input if they
 * were inside it). [inlineTrailingContent] goes *inside* the pill, just before
 * the send button, for a single compact control such as the new-message SIM
 * chip — a lone control in the row above reads as an empty full-width band.
 *
 * [containerColor] defaults to the opaque filled tone; a page that lets content
 * scroll behind the composer passes a translucent colour instead.
 */
@Composable
fun MessageComposerField(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    sendEnabled: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    maxLines: Int = 5,
    focusRequester: FocusRequester? = null,
    onFocusChange: (Boolean) -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    // Multiline drafting: the keyboard's return key breaks the line instead of
    // sending, so a half-written message is never sent by accident. The pill's
    // send button stays the only way to send.
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
    onImeAction: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    inlineTrailingContent: (@Composable () -> Unit)? = null,
) {
    val state = rememberControlledTextState(value, onValueChange)
    ComposerFieldContent(
        state = state,
        onSend = onSend,
        sendEnabled = sendEnabled,
        modifier = modifier,
        placeholder = placeholder,
        maxLines = maxLines,
        focusRequester = focusRequester,
        onFocusChange = onFocusChange,
        containerColor = containerColor,
        keyboardOptions = keyboardOptions,
        onImeAction = onImeAction,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        inlineTrailingContent = inlineTrailingContent,
    )
}

/**
 * Caller-owned [TextFieldState] variant.
 *
 * A screen that keeps its draft next to lots of other UI should pass a
 * `TextFieldState` rather than a `value`/`onValueChange` pair: the field reads
 * and writes that state itself, so a keystroke invalidates only the composer
 * instead of the whole screen scope. [sendEnabled] here means "sending is
 * possible at all"; the send button is additionally disabled while the text is
 * blank.
 */
@Composable
fun MessageComposerField(
    state: TextFieldState,
    onSend: () -> Unit,
    sendEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    maxLines: Int = 5,
    focusRequester: FocusRequester? = null,
    onFocusChange: (Boolean) -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
    onImeAction: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    inlineTrailingContent: (@Composable () -> Unit)? = null,
) {
    ComposerFieldContent(
        state = state,
        onSend = onSend,
        sendEnabled = sendEnabled && state.text.isNotBlank(),
        modifier = modifier,
        placeholder = placeholder,
        maxLines = maxLines,
        focusRequester = focusRequester,
        onFocusChange = onFocusChange,
        containerColor = containerColor,
        keyboardOptions = keyboardOptions,
        onImeAction = onImeAction,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        inlineTrailingContent = inlineTrailingContent,
    )
}

@Composable
private fun ComposerFieldContent(
    state: TextFieldState,
    onSend: () -> Unit,
    sendEnabled: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    maxLines: Int = 5,
    focusRequester: FocusRequester? = null,
    onFocusChange: (Boolean) -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    // Multiline drafting: the keyboard's return key breaks the line instead of
    // sending, so a half-written message is never sent by accident. The pill's
    // send button stays the only way to send.
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
    onImeAction: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    inlineTrailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    // A Persian keyboard opens the composer with the caret on the right even
    // though the app itself is in English; typed text decides on its own.
    val textDirection = rememberInputTextDirection(focused && state.text.isEmpty())
    Column(modifier) {
        // Counter, schedule and SIM controls sit above the pill so the text
        // field keeps the full width of the row; inside it they squeezed the
        // input down to a sliver on a normal phone.
        if (trailingContent != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                trailingContent()
            }
        }
        // The leading control (emoji) shares this row with the pill, so it
        // centres against the field instead of the counter row above it.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingContent != null) {
                leadingContent()
            }
            BasicTextField(
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (focusRequester != null) {
                            Modifier.focusRequester(focusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .onFocusChanged { onFocusChange(it.isFocused) },
                textStyle = LocalTextStyle.current.merge(MaterialTheme.typography.bodyLarge)
                    .copy(color = colors.onSurface, textDirection = textDirection),
                cursorBrush = SolidColor(colors.primary),
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = maxLines),
                keyboardOptions = keyboardOptions,
                interactionSource = interactionSource,
                onKeyboardAction = keyboardActionHandler(keyboardOptions, onImeAction),
                decorator = TextFieldDecorator { innerTextField ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(containerColor)
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 10.dp, end = 8.dp),
                            // The decoration box is measured with minWidth = 0, which
                            // shrink-wraps the paragraph to its own text. Filling the
                            // width keeps a short or empty right-to-left draft against
                            // the field's right edge instead of floating mid-pill. The
                            // trailing inset keeps a right-aligned draft off the send
                            // button; it follows the layout direction, so it stays on
                            // the button's side when the app is mirrored.
                            propagateMinConstraints = true,
                        ) {
                            if (state.text.isEmpty() && placeholder != null) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                        if (inlineTrailingContent != null) {
                            inlineTrailingContent()
                        }
                        FilledIconButton(
                            onClick = onSend,
                            enabled = sendEnabled,
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.send),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
            )
        }
    }
}

/**
 * Single-underline text field with no border box, in the style of the Android
 * Messages app's inline search fields.
 */
@Composable
fun UnderlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    focusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onImeAction: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val state = rememberControlledTextState(value, onValueChange)
    val textDirection = rememberInputTextDirection(focused && state.text.isEmpty())
    BasicTextField(
        state = state,
        modifier = if (focusRequester != null) {
            modifier.focusRequester(focusRequester)
        } else {
            modifier
        },
        textStyle = LocalTextStyle.current.merge(MaterialTheme.typography.bodyLarge)
            .copy(color = colors.onSurface, textDirection = textDirection),
        cursorBrush = SolidColor(colors.primary),
        lineLimits = if (singleLine) {
            TextFieldLineLimits.SingleLine
        } else {
            TextFieldLineLimits.MultiLine(maxHeightInLines = maxLines)
        },
        interactionSource = interactionSource,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = keyboardActionHandler(keyboardOptions, onImeAction),
        decorator = TextFieldDecorator { innerTextField ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (leadingIcon != null) {
                        CompositionLocalProvider(
                            LocalContentColor provides colors.onSurfaceVariant,
                            content = leadingIcon,
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        // See the composer above: the decoration box is measured with
                        // minWidth = 0, so without filling the width an empty
                        // right-to-left paragraph collapses and puts the caret in the
                        // middle of the field instead of against its right edge.
                        propagateMinConstraints = true,
                    ) {
                        if (state.text.isEmpty() && placeholder != null) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (focused) 2.dp else 1.dp)
                        .background(if (focused) colors.primary else colors.outlineVariant),
                )
            }
        },
    )
}

/**
 * Paragraph direction for an input whose text cannot decide on its own, such as
 * an empty composer.
 *
 * With text, [TextDirection.ContentOrRtl] and [TextDirection.ContentOrLtr] both
 * follow the first strong character, so a Persian paragraph reads right to left
 * and a pasted English one still reads left to right. The two only differ when
 * the text is empty: they then pick the keyboard's own language instead of the
 * app's layout direction, which is what puts the caret on the right edge for a
 * Persian keyboard (the app itself is often in English). When the IME cannot
 * report its language, [TextDirection.Content] keeps the app's direction.
 *
 * [polling] should be true while the field is focused and empty: the keyboard
 * language can change without any text or focus event, so the only way to
 * notice is to ask the IME. Nothing polls once typing starts.
 */
@Composable
private fun rememberInputTextDirection(polling: Boolean): TextDirection {
    val context = LocalContext.current
    var keyboardIsRtl by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(polling) {
        if (!polling) return@LaunchedEffect
        while (true) {
            keyboardIsRtl = KeyboardLanguage.currentIsRtl(context)
            delay(KEYBOARD_LANGUAGE_POLL_MS)
        }
    }
    return inputTextDirection(keyboardIsRtl)
}

/** How often an empty focused field re-reads the keyboard language. */
private const val KEYBOARD_LANGUAGE_POLL_MS = 400L

/**
 * Maps the keyboard's language to the input's paragraph direction: follow the
 * typed content, and fall back to the keyboard's own direction when the field
 * is empty. Without a keyboard answer, the app's layout direction wins.
 */
internal fun inputTextDirection(keyboardIsRtl: Boolean?): TextDirection = when (keyboardIsRtl) {
    true -> TextDirection.ContentOrRtl
    false -> TextDirection.ContentOrLtr
    null -> TextDirection.Content
}

/**
 * Runs [onImeAction] for the IME action the field is configured for, and keeps
 * the platform default (hide the keyboard, move focus) for everything else.
 */
private fun keyboardActionHandler(
    keyboardOptions: KeyboardOptions,
    onImeAction: (() -> Unit)?,
): KeyboardActionHandler? = onImeAction?.let { action ->
    KeyboardActionHandler { performDefaultAction ->
        if (keyboardOptions.imeAction == ImeAction.Default) {
            performDefaultAction()
        } else {
            action()
        }
    }
}

/**
 * Bridges the state-based [BasicTextField] to a plain `value`/`onValueChange`
 * pair so callers keep owning their text in a ViewModel or a `mutableStateOf`.
 *
 * The field state is the single source of truth while typing; the external
 * value only writes back when it differs (a restored draft, an appended emoji,
 * or a cleared composer), so ordinary typing never moves the cursor.
 */
@Composable
private fun rememberControlledTextState(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(value)
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != currentValue) currentOnValueChange(text)
        }
    }
    return state
}
