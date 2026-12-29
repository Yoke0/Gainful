package com.yoke.gainful.feature.account.profile

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.file.ImageCrop
import com.yoke.gainful.file.ImagePickResult
import com.yoke.gainful.file.MAX_IMAGE_PICK_BYTES
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AvatarEditorViewModelTest {
    @Test
    fun `picker source too large and failed map to errors without preparing`() {
        var prepareCalls = 0
        withAvatarEditor(
            prepare = { bytes, _ ->
                prepareCalls++
                bytes
            },
        ) { _, viewModel ->
            viewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
            assertTrue(viewModel.uiState.value.sourceSheetVisible)

            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.TooLarge))
            var state = viewModel.uiState.value
            assertFalse(state.sourceSheetVisible)
            assertEquals(AvatarError.SourceTooLarge, state.error)
            assertFalse(state.cropOpen)
            assertEquals(0, prepareCalls)

            viewModel.onIntent(AvatarEditorIntent.ClearError)
            viewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Failed))
            runCurrent()

            state = viewModel.uiState.value
            assertFalse(state.sourceSheetVisible)
            assertEquals(AvatarError.ImageProcess, state.error)
            assertFalse(state.cropOpen)
            assertFalse(state.isPreparing)
            assertEquals(0, prepareCalls)
        }
    }

    @Test
    fun `camera failure closes source sheet and reports camera error`() {
        var prepareCalls = 0
        withAvatarEditor(
            prepare = { bytes, _ ->
                prepareCalls++
                bytes
            },
        ) { _, viewModel ->
            viewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
            assertTrue(viewModel.uiState.value.sourceSheetVisible)

            viewModel.onIntent(AvatarEditorIntent.CameraFailed)

            val state = viewModel.uiState.value
            assertFalse(state.sourceSheetVisible)
            assertEquals(AvatarError.Camera, state.error)
            assertFalse(state.cropOpen)
            assertFalse(state.isPreparing)
            assertNull(state.imageSource)
            assertEquals(0, prepareCalls)
        }
    }

    @Test
    fun `oversized source bytes are rejected without preparing`() {
        var prepareCalls = 0
        val oversized = ByteArray(MAX_IMAGE_PICK_BYTES + 1)
        withAvatarEditor(
            prepare = { bytes, _ ->
                prepareCalls++
                bytes
            },
        ) { _, viewModel ->
            viewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(oversized, "big.jpg")))
            runCurrent()

            val state = viewModel.uiState.value
            assertFalse(state.sourceSheetVisible)
            assertEquals(AvatarError.SourceTooLarge, state.error)
            assertFalse(state.isPreparing)
            assertFalse(state.cropOpen)
            assertNull(state.sourceBytes)
            assertEquals(0, prepareCalls)
        }
    }

    @Test
    fun `prepare success opens crop with prepared bytes`() {
        val sourceBytes = byteArrayOf(1, 2, 3, 4)
        val preparedBytes = byteArrayOf(9, 8, 7)
        val prepareInputs = mutableListOf<ByteArray>()
        val preparedDimensions = mutableListOf<Int>()
        withAvatarEditor(
            prepare = { bytes, maxDimension ->
                prepareInputs += bytes
                preparedDimensions += maxDimension
                preparedBytes
            },
        ) { _, viewModel ->
            viewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(sourceBytes, "photo.png")))

            var state = viewModel.uiState.value
            assertFalse(state.sourceSheetVisible)
            assertTrue(state.isPreparing)
            assertFalse(state.cropOpen)
            assertTrue(prepareInputs.isEmpty())

            runCurrent()

            state = viewModel.uiState.value
            assertFalse(state.isPreparing)
            assertFalse(state.sourceSheetVisible)
            assertTrue(state.cropOpen)
            assertEquals(AvatarImageSource.Gallery, state.imageSource)
            assertContentEquals(preparedBytes, requireNotNull(state.sourceBytes))
            assertEquals(1f, state.zoom)
            assertEquals(0f, state.offsetX)
            assertEquals(0f, state.offsetY)
            assertNull(state.error)
            assertEquals(1, prepareInputs.size)
            assertContentEquals(sourceBytes, prepareInputs.single())
            assertEquals(listOf(2048), preparedDimensions)
        }
    }

    @Test
    fun `camera image opens crop with camera source and dismiss clears it`() {
        withAvatarEditor(
            prepare = { bytes, _ -> bytes },
        ) { _, viewModel ->
            viewModel.onIntent(
                AvatarEditorIntent.ImagePicked(
                    ImagePickResult.Success(byteArrayOf(1, 2, 3), "avatar_camera.jpg"),
                    AvatarImageSource.Camera,
                ),
            )
            runCurrent()

            var state = viewModel.uiState.value
            assertTrue(state.cropOpen)
            assertEquals(AvatarImageSource.Camera, state.imageSource)

            viewModel.onIntent(AvatarEditorIntent.DismissCrop)

            state = viewModel.uiState.value
            assertFalse(state.cropOpen)
            assertNull(state.imageSource)
        }
    }

    @Test
    fun `prepare failure reports image process error`() {
        var prepareCalls = 0
        withAvatarEditor(
            prepare = { _, _ ->
                prepareCalls++
                error("decode failed")
            },
        ) { _, viewModel ->
            viewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(byteArrayOf(1, 2, 3), "bad.png")))
            runCurrent()

            val state = viewModel.uiState.value
            assertFalse(state.isPreparing)
            assertFalse(state.cropOpen)
            assertNull(state.sourceBytes)
            assertEquals(AvatarError.ImageProcess, state.error)
            assertEquals(1, prepareCalls)
        }
    }

    @Test
    fun `cancel discards crop and resets transform`() {
        val preparedBytes = byteArrayOf(5, 6, 7)
        var cropCalls = 0
        val repository = TestAuthRepository()
        withAvatarEditor(
            repository = repository,
            prepare = { _, _ -> preparedBytes },
            crop = { bytes, _, _ ->
                cropCalls++
                bytes
            },
        ) { _, viewModel ->
            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(byteArrayOf(1, 2, 3), "photo.png")))
            runCurrent()

            viewModel.onIntent(AvatarEditorIntent.SetZoom(5f))
            assertEquals(3f, viewModel.uiState.value.zoom)
            viewModel.onIntent(AvatarEditorIntent.SetZoom(0.5f))
            assertEquals(1f, viewModel.uiState.value.zoom)
            viewModel.onIntent(AvatarEditorIntent.SetZoom(2f))
            viewModel.onIntent(AvatarEditorIntent.SetOffset(12f, -8f))
            assertEquals(2f, viewModel.uiState.value.zoom)
            assertEquals(12f, viewModel.uiState.value.offsetX)
            assertEquals(-8f, viewModel.uiState.value.offsetY)

            viewModel.onIntent(AvatarEditorIntent.ResetCrop)
            var state = viewModel.uiState.value
            assertEquals(1f, state.zoom)
            assertEquals(0f, state.offsetX)
            assertEquals(0f, state.offsetY)

            viewModel.onIntent(AvatarEditorIntent.SetZoom(2f))
            viewModel.onIntent(AvatarEditorIntent.SetOffset(10f, 20f))
            viewModel.onIntent(AvatarEditorIntent.DismissCrop)

            state = viewModel.uiState.value
            assertFalse(state.cropOpen)
            assertNull(state.sourceBytes)
            assertEquals(1f, state.zoom)
            assertEquals(0f, state.offsetX)
            assertEquals(0f, state.offsetY)
            assertNull(state.imageSource)
            assertNull(state.error)
            assertEquals(0, cropCalls)
            assertEquals(0, repository.uploadCalls)
        }
    }

    @Test
    fun `confirm crops and uploads prepared image`() {
        val sourceBytes = byteArrayOf(1, 2, 3)
        val preparedBytes = byteArrayOf(4, 5, 6)
        val croppedBytes = byteArrayOf(7, 8, 9)
        val cropRect = ImageCrop(left = 0.1f, top = 0.2f, width = 0.5f, height = 0.6f)
        val cropInputs = mutableListOf<ByteArray>()
        val cropRects = mutableListOf<ImageCrop>()
        val cropTargetSizes = mutableListOf<Int>()
        val repository = TestAuthRepository()
        withAvatarEditor(
            repository = repository,
            prepare = { _, _ -> preparedBytes },
            crop = { bytes, crop, targetSize ->
                cropInputs += bytes
                cropRects += crop
                cropTargetSizes += targetSize
                croppedBytes
            },
        ) { _, viewModel ->
            val events = mutableListOf<AvatarEditorEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(sourceBytes, "photo.png")))
            runCurrent()
            viewModel.onIntent(AvatarEditorIntent.Confirm(cropRect))
            assertTrue(viewModel.uiState.value.isUploading)

            runCurrent()

            val state = viewModel.uiState.value
            assertFalse(state.isUploading)
            assertFalse(state.cropOpen)
            assertNull(state.sourceBytes)
            assertNull(state.imageSource)
            assertEquals(1f, state.zoom)
            assertEquals(0f, state.offsetX)
            assertEquals(0f, state.offsetY)
            assertNull(state.error)
            assertEquals(1, cropInputs.size)
            assertContentEquals(preparedBytes, cropInputs.single())
            assertEquals(listOf(cropRect), cropRects)
            assertEquals(listOf(512), cropTargetSizes)
            assertEquals(1, repository.uploadCalls)
            assertContentEquals(croppedBytes, requireNotNull(repository.lastUploadedBytes))
            assertEquals("avatar.jpg", repository.lastUploadedFileName)
            assertEquals(listOf<AvatarEditorEvent>(AvatarEditorEvent.Updated), events)
        }
    }

    @Test
    fun `upload failures keep crop and map to avatar errors`() {
        val failureTooLarge = Failure.Http(HttpStatusCode.PayloadTooLarge, "Too large")
        val failureUnsupported = Failure.Http(HttpStatusCode.UnsupportedMediaType, "Unsupported")
        val failureUnauthorized = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")
        val failureServer = Failure.Http(HttpStatusCode.InternalServerError, "Server error")
        val failureTimeout = Failure.Transport.Timeout()
        val failureNetwork = Failure.Transport.Network()
        val cases =
            listOf(
                failureTooLarge to AvatarError.TooLarge,
                failureUnsupported to AvatarError.UnsupportedType,
                failureUnauthorized to AvatarError.Failed(failureUnauthorized),
                failureServer to AvatarError.Failed(failureServer),
                failureTimeout to AvatarError.Failed(failureTimeout),
                failureNetwork to AvatarError.Failed(failureNetwork),
            )
        val sourceBytes = byteArrayOf(1, 2, 3)
        val preparedBytes = byteArrayOf(4, 5, 6)
        val croppedBytes = byteArrayOf(7, 8, 9)
        runWithMain { dispatcher ->
            for ((failure, expected) in cases) {
                val repository =
                    TestAuthRepository().apply {
                        uploadResult = Result.failure(failure)
                    }
                val viewModel =
                    AvatarEditorViewModel(
                        authRepository = repository,
                        prepare = { _, _ -> preparedBytes },
                        crop = { _, _, _ -> croppedBytes },
                        dispatcher = dispatcher,
                    )
                viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(sourceBytes, "photo.png")))
                runCurrent()
                viewModel.onIntent(AvatarEditorIntent.Confirm(ImageCrop(0f, 0f, 1f, 1f)))
                runCurrent()

                val state = viewModel.uiState.value
                assertEquals(expected, state.error)
                assertTrue(state.cropOpen)
                assertFalse(state.isUploading)
                assertContentEquals(preparedBytes, requireNotNull(state.sourceBytes))
                assertEquals(1, repository.uploadCalls)
                assertContentEquals(croppedBytes, requireNotNull(repository.lastUploadedBytes))
            }
        }
    }

    @Test
    fun `non-Failure upload error maps to unknown failure and keeps crop`() {
        val error = IllegalStateException("boom")
        val repository =
            TestAuthRepository().apply {
                uploadResult = Result.failure(error)
            }
        withAvatarEditor(
            repository = repository,
            prepare = { _, _ -> byteArrayOf(4, 5, 6) },
            crop = { _, _, _ -> byteArrayOf(7, 8, 9) },
        ) { _, viewModel ->
            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(byteArrayOf(1, 2, 3), "photo.png")))
            runCurrent()
            viewModel.onIntent(AvatarEditorIntent.Confirm(ImageCrop(0f, 0f, 1f, 1f)))
            runCurrent()

            val state = viewModel.uiState.value
            val avatarError = state.error as AvatarError.Failed
            val failure = avatarError.failure as Failure.Transport.Unknown
            assertEquals(error, failure.cause)
            assertTrue(state.cropOpen)
            assertFalse(state.isUploading)
        }
    }

    @Test
    fun `failed upload can be retried from kept crop`() {
        val failure = Failure.Http(HttpStatusCode.InternalServerError, "Server error")
        val repository =
            TestAuthRepository().apply {
                uploadResult = Result.failure(failure)
            }
        withAvatarEditor(
            repository = repository,
            prepare = { _, _ -> byteArrayOf(4, 5, 6) },
            crop = { _, _, _ -> byteArrayOf(7, 8, 9) },
        ) { _, viewModel ->
            val events = mutableListOf<AvatarEditorEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(byteArrayOf(1, 2, 3), "photo.png")))
            runCurrent()
            viewModel.onIntent(AvatarEditorIntent.Confirm(ImageCrop(0f, 0f, 1f, 1f)))
            runCurrent()

            var state = viewModel.uiState.value
            assertEquals(AvatarError.Failed(failure), state.error)
            assertTrue(state.cropOpen)
            assertTrue(events.isEmpty())

            repository.uploadResult = Result.success(Unit)
            viewModel.onIntent(AvatarEditorIntent.Confirm(ImageCrop(0f, 0f, 1f, 1f)))
            runCurrent()

            state = viewModel.uiState.value
            assertNull(state.error)
            assertFalse(state.cropOpen)
            assertNull(state.sourceBytes)
            assertEquals(2, repository.uploadCalls)
            assertEquals(listOf<AvatarEditorEvent>(AvatarEditorEvent.Updated), events)
        }
    }

    @Test
    fun `double submit is ignored while upload is in progress`() {
        val gate = CompletableDeferred<Unit>()
        val repository =
            TestAuthRepository().apply {
                uploadGate = gate
            }
        val preparedBytes = byteArrayOf(4, 5, 6)
        val croppedBytes = byteArrayOf(7, 8, 9)
        var prepareCalls = 0
        var cropCalls = 0
        withAvatarEditor(
            repository = repository,
            prepare = { _, _ ->
                prepareCalls++
                preparedBytes
            },
            crop = { _, _, _ ->
                cropCalls++
                croppedBytes
            },
        ) { _, viewModel ->
            val events = mutableListOf<AvatarEditorEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(AvatarEditorIntent.ImagePicked(ImagePickResult.Success(byteArrayOf(1, 2, 3), "photo.png")))
            runCurrent()
            viewModel.onIntent(AvatarEditorIntent.SetZoom(2f))
            viewModel.onIntent(AvatarEditorIntent.SetOffset(5f, 6f))

            viewModel.onIntent(AvatarEditorIntent.Confirm(ImageCrop(0f, 0f, 1f, 1f)))
            viewModel.onIntent(AvatarEditorIntent.Confirm(ImageCrop(0f, 0f, 1f, 1f)))
            viewModel.onIntent(AvatarEditorIntent.DismissCrop)
            viewModel.onIntent(AvatarEditorIntent.SetZoom(1f))
            viewModel.onIntent(AvatarEditorIntent.SetOffset(0f, 0f))
            viewModel.onIntent(AvatarEditorIntent.ResetCrop)
            viewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
            runCurrent()

            var state = viewModel.uiState.value
            assertTrue(state.isUploading)
            assertTrue(state.cropOpen)
            assertContentEquals(preparedBytes, requireNotNull(state.sourceBytes))
            assertEquals(2f, state.zoom)
            assertEquals(5f, state.offsetX)
            assertEquals(6f, state.offsetY)
            assertFalse(state.sourceSheetVisible)
            assertEquals(1, prepareCalls)
            assertEquals(1, cropCalls)
            assertEquals(1, repository.uploadCalls)
            assertTrue(events.isEmpty())

            gate.complete(Unit)
            runCurrent()

            state = viewModel.uiState.value
            assertFalse(state.isUploading)
            assertFalse(state.cropOpen)
            assertNull(state.sourceBytes)
            assertEquals(1f, state.zoom)
            assertEquals(0f, state.offsetX)
            assertEquals(0f, state.offsetY)
            assertEquals(1, repository.uploadCalls)
            assertEquals(listOf<AvatarEditorEvent>(AvatarEditorEvent.Updated), events)
        }
    }

    private fun runWithMain(block: suspend TestScope.(CoroutineDispatcher) -> Unit) =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            try {
                block(dispatcher)
            } finally {
                Dispatchers.resetMain()
            }
        }

    private fun withAvatarEditor(
        repository: TestAuthRepository = TestAuthRepository(),
        prepare: (ByteArray, Int) -> ByteArray = { bytes, _ -> bytes },
        crop: (ByteArray, ImageCrop, Int) -> ByteArray = { bytes, _, _ -> bytes },
        block: suspend TestScope.(TestAuthRepository, AvatarEditorViewModel) -> Unit,
    ) = runWithMain { dispatcher ->
        val viewModel =
            AvatarEditorViewModel(
                authRepository = repository,
                prepare = prepare,
                crop = crop,
                dispatcher = dispatcher,
            )
        block(repository, viewModel)
    }
}
