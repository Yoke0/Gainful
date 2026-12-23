package com.yoke.gainful.feature.settings.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.LabeledTextField
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.ui.FailureMessage
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.cancel
import gainful.feature.settings.generated.resources.nickname_edit_hint
import gainful.feature.settings.generated.resources.nickname_edit_title
import gainful.feature.settings.generated.resources.nickname_error_empty
import gainful.feature.settings.generated.resources.nickname_error_invalid
import gainful.feature.settings.generated.resources.nickname_error_too_long
import gainful.feature.settings.generated.resources.nickname_label
import gainful.feature.settings.generated.resources.nickname_saving
import gainful.feature.settings.generated.resources.save
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NicknameEditDialog(
    nickname: String,
    saving: Boolean,
    error: NicknameEditError?,
    onNicknameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    GainfulDialog(
        onDismiss = { if (!saving) onDismiss() },
        title = stringResource(Res.string.nickname_edit_title),
        content = {
            LabeledTextField(
                initialText = nickname,
                onTextChanged = onNicknameChange,
                label = stringResource(Res.string.nickname_label),
                placeholder = stringResource(Res.string.nickname_edit_hint),
                modifier = Modifier.fillMaxWidth(),
                imeAction = ImeAction.Done,
                enabled = !saving,
            )
            if (error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                when (error) {
                    NicknameEditError.Empty -> {
                        Text(
                            text = stringResource(Res.string.nickname_error_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    NicknameEditError.TooLong -> {
                        Text(
                            text = stringResource(Res.string.nickname_error_too_long),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    NicknameEditError.Invalid -> {
                        Text(
                            text = stringResource(Res.string.nickname_error_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    is NicknameEditError.Failed -> {
                        FailureMessage(
                            failure = error.failure,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.cancel),
                    modifier = Modifier.weight(1f).alpha(if (saving) 0.4f else 1f),
                    onClick = { if (!saving) onDismiss() },
                )
                PrimaryButton(
                    label = stringResource(if (saving) Res.string.nickname_saving else Res.string.save),
                    modifier = Modifier.weight(1f),
                    enabled = !saving,
                    onClick = onSave,
                )
            }
        },
    )
}
