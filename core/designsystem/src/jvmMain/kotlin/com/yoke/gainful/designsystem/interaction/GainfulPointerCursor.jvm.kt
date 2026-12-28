// JNA interface methods must use the exact Objective-C runtime symbol names.
@file:Suppress("ktlint:standard:function-naming")

package com.yoke.gainful.designsystem.interaction

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.awt.Cursor
import java.awt.Graphics2D
import java.awt.GraphicsEnvironment
import java.awt.Image
import java.awt.Point
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.image.BaseMultiResolutionImage
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

internal fun GainfulPointerCursor.awtCursorType(): Int =
    when (this) {
        GainfulPointerCursor.Default -> Cursor.DEFAULT_CURSOR
        GainfulPointerCursor.DragIdle -> Cursor.HAND_CURSOR
        GainfulPointerCursor.DragActive -> Cursor.MOVE_CURSOR
        GainfulPointerCursor.HorizontalResize -> Cursor.E_RESIZE_CURSOR
        GainfulPointerCursor.Hand -> Cursor.HAND_CURSOR
        GainfulPointerCursor.Crosshair -> Cursor.CROSSHAIR_CURSOR
    }

private val isMacOs = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)

/**
 * AWT's MOVE_CURSOR is visually identical to the default arrow on macOS. Use the system
 * open/closed hand cursors there; other platforms use AWT's system Hand/Move cursors.
 */
private val openHandIcon by lazy {
    macOsSystemHandIcon(open = true) ?: PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR))
}
private val closedHandIcon by lazy {
    macOsSystemHandIcon(open = false) ?: PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR))
}

private interface ObjC : Library {
    fun objc_getClass(name: String): Pointer?

    fun sel_registerName(name: String): Pointer

    fun objc_msgSend(receiver: Pointer, selector: Pointer): Pointer?
}

private interface ObjCLong : Library {
    fun objc_msgSend(receiver: Pointer, selector: Pointer): Long
}

private val objc: ObjC by lazy { Native.load("objc", ObjC::class.java) }
private val objcLong: ObjCLong by lazy { Native.load("objc", ObjCLong::class.java) }

internal fun GainfulPointerCursor.pointerIcon(): PointerIcon =
    when {
        isMacOs && this == GainfulPointerCursor.DragIdle -> openHandIcon
        isMacOs && this == GainfulPointerCursor.DragActive -> closedHandIcon
        else -> PointerIcon(Cursor.getPredefinedCursor(awtCursorType()))
    }

private fun macOsSystemHandIcon(open: Boolean): PointerIcon? {
    if (!isMacOs || GraphicsEnvironment.isHeadless()) return null
    return runCatching {
        val toolkit = Toolkit.getDefaultToolkit()
        val cursorClass = objc.objc_getClass("NSCursor") ?: return@runCatching null
        val selectorName = if (open) "openHandCursor" else "closedHandCursor"
        val cursor =
            objc.objc_msgSend(cursorClass, objc.sel_registerName(selectorName))
                ?: return@runCatching null
        val image =
            objc.objc_msgSend(cursor, objc.sel_registerName("image"))
                ?: return@runCatching null
        val tiff =
            objc.objc_msgSend(image, objc.sel_registerName("TIFFRepresentation"))
                ?: return@runCatching null
        val length = objcLong.objc_msgSend(tiff, objc.sel_registerName("length"))
        if (length <= 0L) return@runCatching null
        val bytes =
            objc.objc_msgSend(tiff, objc.sel_registerName("bytes"))
                ?: return@runCatching null
        val bitmap =
            ImageIO.read(ByteArrayInputStream(bytes.getByteArray(0, length.toInt())))
                ?: return@runCatching null
        val hotspot = Point(MAC_OS_CURSOR_HOTSPOT_X, MAC_OS_CURSOR_HOTSPOT_Y)
        PointerIcon(toolkit.createCustomCursor(bitmap.toCursorImage(), hotspot, selectorName))
    }.getOrNull()
}

/**
 * AWT treats the cursor image size as points. The system cursor image is a 2x bitmap, so use a
 * 32px base image with the original as a retina variant; otherwise the cursor renders twice as big.
 */
internal fun BufferedImage.toCursorImage(): Image {
    if (width <= MAC_OS_CURSOR_SIZE && height <= MAC_OS_CURSOR_SIZE) return this
    val base = BufferedImage(MAC_OS_CURSOR_SIZE, MAC_OS_CURSOR_SIZE, BufferedImage.TYPE_INT_ARGB)
    val graphics: Graphics2D = base.createGraphics()
    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
    graphics.drawImage(this, 0, 0, MAC_OS_CURSOR_SIZE, MAC_OS_CURSOR_SIZE, null)
    graphics.dispose()
    return BaseMultiResolutionImage(base, this)
}

actual fun Modifier.gainfulPointerCursor(
    cursor: GainfulPointerCursor,
    overrideDescendants: Boolean,
): Modifier =
    pointerHoverIcon(
        icon = cursor.pointerIcon(),
        overrideDescendants = overrideDescendants,
    )

private const val MAC_OS_CURSOR_SIZE = 32
private const val MAC_OS_CURSOR_HOTSPOT_X = 16
private const val MAC_OS_CURSOR_HOTSPOT_Y = 17
