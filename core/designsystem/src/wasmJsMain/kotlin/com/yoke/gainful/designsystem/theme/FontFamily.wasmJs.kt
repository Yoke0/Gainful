package com.yoke.gainful.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.noto_sans_sc_bold
import gainful.core.designsystem.generated.resources.noto_sans_sc_regular
import org.jetbrains.compose.resources.Font

@Composable
internal actual fun gainfulFontFamily(): FontFamily {
    val regular = Font(Res.font.noto_sans_sc_regular, FontWeight.Normal)
    val bold = Font(Res.font.noto_sans_sc_bold, FontWeight.Bold)
    return remember(regular, bold) {
        FontFamily(regular, bold)
    }
}
