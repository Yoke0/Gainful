package com.yoke.gainful.feature.account.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.designsystem.theme.Green
import com.yoke.gainful.feature.account.register.PasswordStrength
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.strength_fair
import gainful.feature.account.generated.resources.strength_label
import gainful.feature.account.generated.resources.strength_medium
import gainful.feature.account.generated.resources.strength_strong
import gainful.feature.account.generated.resources.strength_weak
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PasswordStrengthMeter(strength: PasswordStrength) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(4) { index ->
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(
                                if (index < strength.level) {
                                    when (strength) {
                                        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
                                        PasswordStrength.FAIR -> MaterialTheme.colorScheme.error
                                        PasswordStrength.MEDIUM -> MaterialTheme.colorScheme.primary
                                        PasswordStrength.STRONG -> Green
                                    }
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text =
                stringResource(Res.string.strength_label) +
                    stringResource(
                        when (strength) {
                            PasswordStrength.WEAK -> Res.string.strength_weak
                            PasswordStrength.FAIR -> Res.string.strength_fair
                            PasswordStrength.MEDIUM -> Res.string.strength_medium
                            PasswordStrength.STRONG -> Res.string.strength_strong
                        },
                    ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun calculatePasswordStrength(password: String): PasswordStrength {
    var score = 0
    if (password.length >= AccountRules.PASSWORD_MIN_LENGTH) score++
    if (password.length >= 10) score++
    if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    return when {
        score <= 1 -> PasswordStrength.WEAK
        score <= 2 -> PasswordStrength.FAIR
        score <= 3 -> PasswordStrength.MEDIUM
        else -> PasswordStrength.STRONG
    }
}
