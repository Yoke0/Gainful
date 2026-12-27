package com.yoke.gainful.feature.legal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.FormContentMaxWidth
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import gainful.feature.legal.generated.resources.Res
import gainful.feature.legal.generated.resources.legal_privacy_content
import gainful.feature.legal.generated.resources.legal_privacy_title
import gainful.feature.legal.generated.resources.legal_terms_content
import gainful.feature.legal.generated.resources.legal_terms_title
import org.jetbrains.compose.resources.StringArrayResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun LegalDocumentScreen(
    document: LegalDocument,
    onBack: () -> Unit,
) {
    val content = stringArrayResource(document.contentResource())
    val blocks = remember(content) { parseLegalBlocks(content) }
    GainfulScaffold(
        contentMaxWidth = FormContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(document.titleResource()),
                navigationIcon = { BackNavigationIcon(onClick = onBack) },
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            blocks.forEach { block -> LegalBlockContent(block) }
        }
    }
}

internal sealed interface LegalBlock {
    data class Heading(val text: String) : LegalBlock

    data class Paragraph(val text: String) : LegalBlock

    data class Bullet(val text: String) : LegalBlock

    data class Meta(val text: String) : LegalBlock
}

internal fun parseLegalBlocks(lines: List<String>): List<LegalBlock> =
    lines.mapNotNull { raw ->
        val line = raw.trim()
        when {
            line.isEmpty() -> null
            line.startsWith("## ") -> LegalBlock.Heading(line.removePrefix("## "))
            line.startsWith("- ") -> LegalBlock.Bullet(line.removePrefix("- "))
            line.startsWith("> ") -> LegalBlock.Meta(line.removePrefix("> "))
            else -> LegalBlock.Paragraph(line)
        }
    }

@Composable
private fun LegalBlockContent(block: LegalBlock) {
    when (block) {
        is LegalBlock.Heading -> {
            Text(
                text = block.text,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        is LegalBlock.Paragraph -> {
            Text(
                text = block.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        is LegalBlock.Bullet -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        is LegalBlock.Meta -> {
            Text(
                text = block.text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun LegalDocument.titleResource(): StringResource =
    when (this) {
        LegalDocument.TERMS_OF_SERVICE -> Res.string.legal_terms_title
        LegalDocument.PRIVACY_POLICY -> Res.string.legal_privacy_title
    }

private fun LegalDocument.contentResource(): StringArrayResource =
    when (this) {
        LegalDocument.TERMS_OF_SERVICE -> Res.array.legal_terms_content
        LegalDocument.PRIVACY_POLICY -> Res.array.legal_privacy_content
    }
