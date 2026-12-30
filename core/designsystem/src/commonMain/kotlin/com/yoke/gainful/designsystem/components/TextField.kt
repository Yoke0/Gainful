package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.theme.GainfulTheme
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_eye_closed
import gainful.core.designsystem.generated.resources.ic_eye_open
import gainful.core.designsystem.generated.resources.password_hide
import gainful.core.designsystem.generated.resources.password_show
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Gap kept between a focused field and the keyboard when scrolling it into view. */
private val KeyboardFieldMargin = 12.dp

/**
 * Creates saveable editing state and reports text changes using the official conforming approach.
 * [initialText] only seeds the state; later external values never overwrite local edits.
 * Programmatic changes must edit the returned state directly.
 */
@Composable
fun rememberTextFieldStateWithCallback(
    initialText: String,
    onTextChanged: (String) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(initialText)
    ReportTextFieldChanges(state, onTextChanged)
    return state
}

@Composable
private fun ReportTextFieldChanges(
    state: TextFieldState,
    onTextChanged: (String) -> Unit,
    reportInitialValue: Boolean = true,
) {
    val currentOnTextChanged by rememberUpdatedState(onTextChanged)
    LaunchedEffect(state, reportInitialValue) {
        var skipInitialValue = !reportInitialValue
        snapshotFlow { state.text.toString() }.collectLatest { value ->
            if (skipInitialValue) {
                skipInitialValue = false
            } else {
                currentOnTextChanged(value)
            }
        }
    }
}

/**
 * State-based input with shared decoration; callers own its shape, size and focus modifiers.
 *
 * [onKeyboardAction] replaces the default IME behavior for the configured action. Call
 * `performDefaultAction()` inside the handler when the default focus or keyboard dismissal is
 * still wanted.
 */
@Composable
fun GainfulTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    textStyle: TextStyle =
        MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
    readOnly: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    BasicTextField(
        state = state,
        modifier = Modifier.bringIntoViewAboveIme(bringIntoViewRequester).then(modifier),
        textStyle = textStyle,
        readOnly = readOnly,
        enabled = enabled,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        inputTransformation = inputTransformation,
        outputTransformation = outputTransformation,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorator =
            TextFieldDecorator { innerTextField ->
                TextFieldDecoration(
                    state = state,
                    placeholder = placeholder,
                    textStyle = textStyle,
                    leadingIcon = leadingIcon,
                    trailingIcon = trailingIcon,
                    innerTextField = innerTextField,
                )
            },
    )
}

/**
 * Keeps the whole decorated field above the keyboard.
 *
 * [BasicTextField] only asks for the cursor rectangle to stay visible, so a field sitting near the
 * bottom edge ends up with its text visible while the box around it is still clipped by the IME.
 * Re-requesting the full field bounds on every keyboard height change scrolls the box into view as
 * the viewport shrinks.
 */
@Composable
private fun Modifier.bringIntoViewAboveIme(requester: BringIntoViewRequester): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    // Plain holder: the size is only read inside the effect, so it must not invalidate
    // composition while the field is being laid out.
    val fieldSize = remember { arrayOf(IntSize.Zero) }
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val marginPx = with(density) { KeyboardFieldMargin.roundToPx() }
    LaunchedEffect(isFocused, imeInsets) {
        if (!isFocused) return@LaunchedEffect
        // Track the keyboard outside composition; reading the inset during composition would
        // recompose the field on every frame of the IME animation.
        snapshotFlow { imeInsets.getBottom(density) }
            .collectLatest {
                // Let the frame that applies the new inset lay out before measuring the field.
                withFrameNanos { }
                val size = fieldSize[0]
                if (size.height > 0) {
                    requester.bringIntoView(
                        Rect(
                            left = 0f,
                            top = 0f,
                            right = size.width.toFloat(),
                            // Leave a little breathing room instead of resting on the keyboard edge.
                            bottom = size.height.toFloat() + marginPx,
                        ),
                    )
                }
            }
    }
    return this
        .bringIntoViewRequester(requester)
        .onSizeChanged { fieldSize[0] = it }
        .onFocusChanged { isFocused = it.isFocused }
}

@Composable
private fun TextFieldDecoration(
    state: TextFieldState,
    placeholder: String,
    textStyle: TextStyle,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    innerTextField: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        leadingIcon?.invoke()
        Box(modifier = Modifier.weight(1f)) {
            if (state.text.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    text = placeholder,
                    style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            }
            innerTextField()
        }
        trailingIcon?.invoke()
    }
}

@Composable
fun LabeledTextField(
    initialText: String,
    onTextChanged: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focusedBorderColor: Color = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    imeAction: ImeAction = ImeAction.Next,
    onKeyboardAction: KeyboardActionHandler? = null,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    state: TextFieldState? = null,
    reportInitialValue: Boolean = true,
    shape: Shape = MaterialTheme.shapes.small,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    trailingIcon: (@Composable () -> Unit)? = null,
    labelTrailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    inputTransformation: InputTransformation? = null,
    onFocusLost: () -> Unit = {},
) {
    var isFocused by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    val textFieldState = state ?: rememberTextFieldState(initialText)
    ReportTextFieldChanges(textFieldState, onTextChanged, reportInitialValue)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            labelTrailing?.invoke()
        }
        GainfulTextField(
            state = textFieldState,
            placeholder = placeholder,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(shape)
                    .background(containerColor)
                    .border(
                        1.dp,
                        if (isFocused) focusedBorderColor else unfocusedBorderColor,
                        shape,
                    )
                    .onFocusChanged { focusState ->
                        isFocused = focusState.isFocused
                        if (focusState.isFocused) {
                            wasFocused = true
                        } else if (wasFocused) {
                            wasFocused = false
                            onFocusLost()
                        }
                    }
                    .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                    .padding(horizontal = 16.dp),
            textStyle =
                MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            keyboardOptions = keyboardOptions.copy(imeAction = imeAction),
            onKeyboardAction = onKeyboardAction,
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = inputTransformation,
            enabled = enabled,
            readOnly = readOnly,
            trailingIcon = trailingIcon,
        )
    }
}

@Composable
fun LabeledPasswordField(
    initialText: String,
    onTextChanged: (String) -> Unit,
    label: String,
    isPasswordVisible: Boolean,
    onToggleVisibility: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focusedBorderColor: Color = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    imeAction: ImeAction = ImeAction.Done,
    onKeyboardAction: KeyboardActionHandler? = null,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    state: TextFieldState? = null,
    shape: Shape = MaterialTheme.shapes.small,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    labelTrailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    inputTransformation: InputTransformation? = null,
    onFocusLost: () -> Unit = {},
) {
    var isFocused by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    val textFieldState = state ?: rememberTextFieldState(initialText)
    ReportTextFieldChanges(textFieldState, onTextChanged)
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val visibilityLabel = stringResource(if (isPasswordVisible) Res.string.password_hide else Res.string.password_show)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            labelTrailing?.invoke()
        }
        BasicSecureTextField(
            state = textFieldState,
            modifier =
                Modifier
                    .bringIntoViewAboveIme(bringIntoViewRequester)
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(shape)
                    .background(containerColor)
                    .border(
                        1.dp,
                        if (isFocused) focusedBorderColor else unfocusedBorderColor,
                        shape,
                    )
                    .onFocusChanged { focusState ->
                        isFocused = focusState.isFocused
                        if (focusState.isFocused) {
                            wasFocused = true
                        } else if (wasFocused) {
                            wasFocused = false
                            onFocusLost()
                        }
                    }
                    .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier),
            textStyle =
                MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = keyboardOptions.copy(imeAction = imeAction),
            onKeyboardAction = onKeyboardAction,
            inputTransformation = inputTransformation,
            enabled = enabled,
            textObfuscationMode =
                if (isPasswordVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.Hidden
                },
            decorator =
                TextFieldDecorator { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        TextFieldDecoration(
                            state = textFieldState,
                            placeholder = placeholder,
                            textStyle =
                                MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            trailingIcon = {
                                GainfulPlainTooltip(text = visibilityLabel) {
                                    Icon(
                                        painter =
                                            painterResource(
                                                if (isPasswordVisible) Res.drawable.ic_eye_closed else Res.drawable.ic_eye_open,
                                            ),
                                        contentDescription = visibilityLabel,
                                        modifier =
                                            Modifier
                                                .size(24.dp)
                                                .gainfulClickable(shape = CircleShape, enabled = enabled) { onToggleVisibility() },
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            innerTextField = innerTextField,
                        )
                    }
                },
        )
    }
}

@Preview
@Composable
private fun TextFieldPreview() {
    var text1 by remember { mutableStateOf("") }
    var text2 by remember { mutableStateOf("password123") }
    var passwordVisible by remember { mutableStateOf(false) }

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(
                text = "LabeledTextField",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LabeledTextField(
                initialText = text1,
                onTextChanged = { text1 = it },
                label = "Username",
                placeholder = "Enter username",
            )

            Text(
                text = "LabeledPasswordField",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LabeledPasswordField(
                initialText = text2,
                onTextChanged = { text2 = it },
                label = "Password",
                placeholder = "Enter password",
                isPasswordVisible = passwordVisible,
                onToggleVisibility = { passwordVisible = !passwordVisible },
            )

            Text(
                text = "Error state",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LabeledTextField(
                initialText = "",
                onTextChanged = {},
                label = "Confirm password",
                placeholder = "Re-enter password",
                focusedBorderColor = MaterialTheme.colorScheme.error,
                unfocusedBorderColor = MaterialTheme.colorScheme.error,
            )
        }
    }
}
