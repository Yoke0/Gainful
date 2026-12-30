package com.yoke.gainful.feature.account.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.feature.account.validation.AccountFormValidation
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun VerificationCodeField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    contentDescription: String? = null,
) {
    val state = rememberTextFieldState(value.filter(Char::isDigit).take(AccountFormValidation.OTP_CODE_LENGTH))
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .collectLatest { text ->
                if (text != currentValue) currentOnValueChange(text)
            }
    }
    LaunchedEffect(value) {
        val filtered = value.filter(Char::isDigit).take(AccountFormValidation.OTP_CODE_LENGTH)
        if (state.text.toString() != filtered) {
            state.edit {
                replace(0, length, filtered)
                selection = TextRange(filtered.length)
            }
        }
    }

    val activeIndex = state.text.length.coerceIn(0, 5)

    BasicTextField(
        state = state,
        modifier =
            modifier
                .fillMaxWidth()
                .height(52.dp)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription?.let { this.contentDescription = it } },
        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation =
            InputTransformation {
                val raw = asCharSequence().toString()
                val filtered = raw.filter(Char::isDigit).take(AccountFormValidation.OTP_CODE_LENGTH)
                if (filtered != raw) {
                    replace(0, length, filtered)
                }
            },
        cursorBrush = SolidColor(Color.Transparent),
        enabled = enabled,
        decorator =
            TextFieldDecorator { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(6) { index ->
                            val digit = if (index < state.text.length) state.text[index].toString() else ""
                            val boxShape = MaterialTheme.shapes.medium
                            val borderColor =
                                when {
                                    isError -> MaterialTheme.colorScheme.error
                                    focused && index == activeIndex -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            Box(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .clip(boxShape)
                                        .background(
                                            if (digit.isNotEmpty()) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                        )
                                        .border(1.dp, borderColor, boxShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = digit,
                                    style =
                                        MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.matchParentSize().alpha(0f)) {
                        innerTextField()
                    }
                }
            },
    )
}
