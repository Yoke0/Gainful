package com.yoke.gainful.feature.legal

import kotlin.test.Test
import kotlin.test.assertEquals

class LegalDocumentScreenTest {
    @Test
    fun parsesLegalMarkup() {
        val blocks =
            parseLegalBlocks(
                listOf(
                    "> Updated",
                    "## Section",
                    "- Item",
                    "Paragraph",
                    " ",
                ),
            )

        assertEquals(
            listOf(
                LegalBlock.Meta("Updated"),
                LegalBlock.Heading("Section"),
                LegalBlock.Bullet("Item"),
                LegalBlock.Paragraph("Paragraph"),
            ),
            blocks,
        )
    }
}
