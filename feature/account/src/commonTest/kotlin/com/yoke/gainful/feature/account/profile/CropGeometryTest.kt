package com.yoke.gainful.feature.account.profile

import com.yoke.gainful.file.ImageCrop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CropGeometryTest {
    @Test
    fun `wide image covers viewport and crops centered horizontal band`() {
        val geometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertEquals(200f, geometry.displayWidth, TOLERANCE)
        assertEquals(100f, geometry.displayHeight, TOLERANCE)
        assertEquals(50f, geometry.maxOffsetX, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetY, TOLERANCE)
        assertEquals(-50f, geometry.imageLeft, TOLERANCE)
        assertEquals(0f, geometry.imageTop, TOLERANCE)
        assertCrop(geometry.crop, left = 0.25f, top = 0f, width = 0.5f, height = 1f)
    }

    @Test
    fun `tall image covers viewport and crops centered vertical band`() {
        val geometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 100,
                imageHeight = 200,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertEquals(100f, geometry.displayWidth, TOLERANCE)
        assertEquals(200f, geometry.displayHeight, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetX, TOLERANCE)
        assertEquals(50f, geometry.maxOffsetY, TOLERANCE)
        assertEquals(0f, geometry.imageLeft, TOLERANCE)
        assertEquals(-50f, geometry.imageTop, TOLERANCE)
        assertCrop(geometry.crop, left = 0f, top = 0.25f, width = 1f, height = 0.5f)
    }

    @Test
    fun `cover scale uses the larger dimension ratio`() {
        val geometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 400,
                imageHeight = 200,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertEquals(200f, geometry.displayWidth, TOLERANCE)
        assertEquals(100f, geometry.displayHeight, TOLERANCE)
        assertEquals(-50f, geometry.imageLeft, TOLERANCE)
        assertEquals(0f, geometry.imageTop, TOLERANCE)
        assertCrop(geometry.crop, left = 0.25f, top = 0f, width = 0.5f, height = 1f)
    }

    @Test
    fun `small square image scales up to cover viewport`() {
        val geometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 50,
                imageHeight = 50,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertEquals(100f, geometry.displayWidth, TOLERANCE)
        assertEquals(100f, geometry.displayHeight, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetX, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetY, TOLERANCE)
        assertEquals(0f, geometry.imageLeft, TOLERANCE)
        assertEquals(0f, geometry.imageTop, TOLERANCE)
        assertCrop(geometry.crop, left = 0f, top = 0f, width = 1f, height = 1f)
    }

    @Test
    fun `offset moves crop window within image bounds`() {
        val geometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 1f,
                offsetX = 25f,
                offsetY = 10f,
            )

        assertEquals(50f, geometry.maxOffsetX, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetY, TOLERANCE)
        assertEquals(-25f, geometry.imageLeft, TOLERANCE)
        assertEquals(0f, geometry.imageTop, TOLERANCE)
        assertCrop(geometry.crop, left = 0.125f, top = 0f, width = 0.5f, height = 1f)
    }

    @Test
    fun `offset is clamped at both image edges`() {
        val rightmost =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 1f,
                offsetX = 1000f,
                offsetY = 1000f,
            )
        val leftmost =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 1f,
                offsetX = -1000f,
                offsetY = -1000f,
            )

        assertEquals(50f, rightmost.maxOffsetX, TOLERANCE)
        assertEquals(0f, rightmost.maxOffsetY, TOLERANCE)
        assertEquals(0f, rightmost.imageLeft, TOLERANCE)
        assertEquals(0f, rightmost.imageTop, TOLERANCE)
        assertCrop(rightmost.crop, left = 0f, top = 0f, width = 0.5f, height = 1f)

        assertEquals(50f, leftmost.maxOffsetX, TOLERANCE)
        assertEquals(0f, leftmost.maxOffsetY, TOLERANCE)
        assertEquals(-100f, leftmost.imageLeft, TOLERANCE)
        assertEquals(0f, leftmost.imageTop, TOLERANCE)
        assertCrop(leftmost.crop, left = 0.5f, top = 0f, width = 0.5f, height = 1f)
    }

    @Test
    fun `zoom scales display size and tightens crop rect`() {
        val geometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 2f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertEquals(400f, geometry.displayWidth, TOLERANCE)
        assertEquals(200f, geometry.displayHeight, TOLERANCE)
        assertEquals(150f, geometry.maxOffsetX, TOLERANCE)
        assertEquals(50f, geometry.maxOffsetY, TOLERANCE)
        assertEquals(-150f, geometry.imageLeft, TOLERANCE)
        assertEquals(-50f, geometry.imageTop, TOLERANCE)
        assertCrop(geometry.crop, left = 0.375f, top = 0.25f, width = 0.25f, height = 0.5f)
    }

    @Test
    fun `zoom below one is treated as one`() {
        val geometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 0.5f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertEquals(200f, geometry.displayWidth, TOLERANCE)
        assertEquals(100f, geometry.displayHeight, TOLERANCE)
        assertEquals(50f, geometry.maxOffsetX, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetY, TOLERANCE)
        assertCrop(geometry.crop, left = 0.25f, top = 0f, width = 0.5f, height = 1f)
    }

    @Test
    fun `zoom combines with offset and clamps to image edges`() {
        val offsetGeometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 2f,
                offsetX = 50f,
                offsetY = 20f,
            )
        val clampedGeometry =
            cropGeometry(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 2f,
                offsetX = 1000f,
                offsetY = -1000f,
            )

        assertEquals(150f, offsetGeometry.maxOffsetX, TOLERANCE)
        assertEquals(50f, offsetGeometry.maxOffsetY, TOLERANCE)
        assertEquals(-100f, offsetGeometry.imageLeft, TOLERANCE)
        assertEquals(-30f, offsetGeometry.imageTop, TOLERANCE)
        assertCrop(offsetGeometry.crop, left = 0.25f, top = 0.15f, width = 0.25f, height = 0.5f)

        assertEquals(150f, clampedGeometry.maxOffsetX, TOLERANCE)
        assertEquals(50f, clampedGeometry.maxOffsetY, TOLERANCE)
        assertEquals(0f, clampedGeometry.imageLeft, TOLERANCE)
        assertEquals(-100f, clampedGeometry.imageTop, TOLERANCE)
        assertCrop(clampedGeometry.crop, left = 0f, top = 0.5f, width = 0.25f, height = 0.5f)
    }

    @Test
    fun `non-positive inputs fall back to safe minimums`() {
        val geometry =
            cropGeometry(
                viewportPx = 0f,
                imageWidth = 0,
                imageHeight = -10,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertEquals(1f, geometry.displayWidth, TOLERANCE)
        assertEquals(1f, geometry.displayHeight, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetX, TOLERANCE)
        assertEquals(0f, geometry.maxOffsetY, TOLERANCE)
        assertEquals(0f, geometry.imageLeft, TOLERANCE)
        assertEquals(0f, geometry.imageTop, TOLERANCE)
        assertCrop(geometry.crop, left = 0f, top = 0f, width = 1f, height = 1f)
    }

    @Test
    fun `rounding near cover scale does not produce negative offset bounds`() {
        val landscape =
            cropGeometry(
                viewportPx = 825f,
                imageWidth = 2048,
                imageHeight = 1366,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )
        val portrait =
            cropGeometry(
                viewportPx = 450f,
                imageWidth = 2048,
                imageHeight = 1367,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )

        assertTrue(landscape.maxOffsetX >= 0f)
        assertTrue(landscape.maxOffsetY >= 0f)
        assertTrue(portrait.maxOffsetX >= 0f)
        assertTrue(portrait.maxOffsetY >= 0f)
    }

    @Test
    fun `non-finite geometry inputs fall back to safe values`() {
        val geometry =
            cropGeometry(
                viewportPx = Float.NaN,
                imageWidth = 2048,
                imageHeight = 1366,
                zoom = Float.NaN,
                offsetX = Float.NaN,
                offsetY = Float.NaN,
            )

        assertTrue(geometry.displayWidth.isFinite())
        assertTrue(geometry.displayHeight.isFinite())
        assertTrue(geometry.imageLeft.isFinite())
        assertTrue(geometry.imageTop.isFinite())
        assertTrue(geometry.maxOffsetX >= 0f)
        assertTrue(geometry.maxOffsetY >= 0f)
    }

    @Test
    fun `pinch zoom around viewport center keeps offset centered`() {
        val result =
            applyCropGesture(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
                centroidX = 50f,
                centroidY = 50f,
                panX = 0f,
                panY = 0f,
                zoomChange = 2f,
                minZoom = 1f,
                maxZoom = 3f,
            )

        assertEquals(2f, result.zoom, TOLERANCE)
        assertEquals(0f, result.offsetX, TOLERANCE)
        assertEquals(0f, result.offsetY, TOLERANCE)
    }

    @Test
    fun `pinch zoom around off-center point adjusts offset`() {
        val result =
            applyCropGesture(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
                centroidX = 75f,
                centroidY = 50f,
                panX = 0f,
                panY = 0f,
                zoomChange = 2f,
                minZoom = 1f,
                maxZoom = 3f,
            )

        assertEquals(2f, result.zoom, TOLERANCE)
        assertEquals(-25f, result.offsetX, TOLERANCE)
        assertEquals(0f, result.offsetY, TOLERANCE)
    }

    @Test
    fun `pan moves offset and clamps to zoomed image bounds`() {
        val result =
            applyCropGesture(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 2f,
                offsetX = 0f,
                offsetY = 0f,
                centroidX = 50f,
                centroidY = 50f,
                panX = 1000f,
                panY = 1000f,
                zoomChange = 1f,
                minZoom = 1f,
                maxZoom = 3f,
            )

        assertEquals(2f, result.zoom, TOLERANCE)
        assertEquals(150f, result.offsetX, TOLERANCE)
        assertEquals(50f, result.offsetY, TOLERANCE)
    }

    @Test
    fun `pinch zoom is clamped to maximum`() {
        val result =
            applyCropGesture(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = 2.5f,
                offsetX = 0f,
                offsetY = 0f,
                centroidX = 50f,
                centroidY = 50f,
                panX = 0f,
                panY = 0f,
                zoomChange = 10f,
                minZoom = 1f,
                maxZoom = 3f,
            )

        assertEquals(3f, result.zoom, TOLERANCE)
        assertEquals(0f, result.offsetX, TOLERANCE)
        assertEquals(0f, result.offsetY, TOLERANCE)
    }

    @Test
    fun `non-finite gesture values fall back to safe defaults`() {
        val result =
            applyCropGesture(
                viewportPx = 100f,
                imageWidth = 200,
                imageHeight = 100,
                zoom = Float.NaN,
                offsetX = Float.NaN,
                offsetY = Float.NaN,
                centroidX = Float.NaN,
                centroidY = Float.NaN,
                panX = Float.NaN,
                panY = Float.NaN,
                zoomChange = Float.NaN,
                minZoom = 1f,
                maxZoom = 3f,
            )

        assertEquals(1f, result.zoom, TOLERANCE)
        assertEquals(0f, result.offsetX, TOLERANCE)
        assertEquals(0f, result.offsetY, TOLERANCE)
        assertTrue(result.zoom.isFinite())
        assertTrue(result.offsetX.isFinite())
        assertTrue(result.offsetY.isFinite())
    }

    @Test
    fun `pan gesture at minimum zoom does not fail for rounded cover dimensions`() {
        val result =
            applyCropGesture(
                viewportPx = 825f,
                imageWidth = 2048,
                imageHeight = 1366,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
                centroidX = 400f,
                centroidY = 400f,
                panX = 10f,
                panY = 0f,
                zoomChange = 1f,
                minZoom = 1f,
                maxZoom = 3f,
            )

        assertTrue(result.zoom.isFinite())
        assertTrue(result.offsetX.isFinite())
        assertTrue(result.offsetY.isFinite())
    }

    private fun assertCrop(
        crop: ImageCrop,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
    ) {
        assertEquals(left, crop.left, TOLERANCE)
        assertEquals(top, crop.top, TOLERANCE)
        assertEquals(width, crop.width, TOLERANCE)
        assertEquals(height, crop.height, TOLERANCE)
        assertTrue(crop.left >= 0f)
        assertTrue(crop.top >= 0f)
        assertTrue(crop.left + crop.width <= 1f + TOLERANCE)
        assertTrue(crop.top + crop.height <= 1f + TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
