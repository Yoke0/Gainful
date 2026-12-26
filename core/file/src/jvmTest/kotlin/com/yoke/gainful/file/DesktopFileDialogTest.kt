package com.yoke.gainful.file

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopFileDialogTest {
    @Test
    fun csvFileName_addsExtensionOnlyWhenMissing() {
        assertEquals("trades.csv", csvFileName("trades"))
        assertEquals("trades.csv", csvFileName("trades.csv"))
        assertEquals("trades.CSV", csvFileName("trades.CSV"))
    }

    @Test
    fun extensionCheck_isCaseInsensitive() {
        assertTrue("avatar.JPG".hasExtension(IMAGE_EXTENSIONS))
        assertTrue("avatar.webp".hasExtension(IMAGE_EXTENSIONS))
        assertTrue("trades.CsV".hasExtension(CSV_EXTENSIONS))
        assertFalse("avatar.heic".hasExtension(IMAGE_EXTENSIONS))
        assertFalse("avatar".hasExtension(IMAGE_EXTENSIONS))
        assertFalse("avatar.".hasExtension(IMAGE_EXTENSIONS))
        assertTrue("trades".hasExtension(CSV_SAVE_EXTENSIONS))
        assertFalse("trades.txt".hasExtension(CSV_SAVE_EXTENSIONS))
    }
}
