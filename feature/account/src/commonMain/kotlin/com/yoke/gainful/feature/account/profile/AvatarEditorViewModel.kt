package com.yoke.gainful.feature.account.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.file.ImageCrop
import com.yoke.gainful.file.ImagePickResult
import com.yoke.gainful.file.MAX_IMAGE_PICK_BYTES
import com.yoke.gainful.file.cropImage
import com.yoke.gainful.file.prepareImage
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SOURCE_DIMENSION = 2048
private const val AVATAR_OUTPUT_SIZE = 512
private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 3f

class AvatarEditorViewModel(
    private val authRepository: AuthRepository,
    private val prepare: (ByteArray, Int) -> ByteArray = ::prepareImage,
    private val crop: (ByteArray, ImageCrop, Int) -> ByteArray = ::cropImage,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AvatarEditorUiState())
    val uiState: StateFlow<AvatarEditorUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AvatarEditorEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun onIntent(intent: AvatarEditorIntent) {
        when (intent) {
            AvatarEditorIntent.OpenSourceSheet -> openSourceSheet()
            AvatarEditorIntent.DismissSourceSheet -> dismissSourceSheet()
            AvatarEditorIntent.CameraFailed -> cameraFailed()
            is AvatarEditorIntent.ImagePicked -> imagePicked(intent.result, intent.source)
            AvatarEditorIntent.DismissCrop -> dismissCrop()
            is AvatarEditorIntent.SetZoom -> setZoom(intent.zoom)
            is AvatarEditorIntent.SetOffset -> setOffset(intent.x, intent.y)
            AvatarEditorIntent.ResetCrop -> resetCrop()
            is AvatarEditorIntent.Confirm -> confirm(intent.crop)
            AvatarEditorIntent.ClearError -> clearError()
            AvatarEditorIntent.ImageLoadFailed -> setError(AvatarError.ImageLoad)
        }
    }

    private fun openSourceSheet() {
        val state = _uiState.value
        if (!state.canPickAvatar) return
        _uiState.update { it.copy(sourceSheetVisible = true, error = null) }
    }

    private fun dismissSourceSheet() {
        if (_uiState.value.isPreparing) return
        _uiState.update { it.copy(sourceSheetVisible = false) }
    }

    private fun cameraFailed() {
        _uiState.update {
            it.copy(
                sourceSheetVisible = false,
                imageSource = null,
                error = AvatarError.Camera,
            )
        }
    }

    private fun imagePicked(
        result: ImagePickResult,
        source: AvatarImageSource,
    ) {
        when (result) {
            ImagePickResult.Cancelled -> {
                _uiState.update {
                    it.copy(
                        sourceSheetVisible = false,
                        imageSource = null,
                    )
                }
            }

            ImagePickResult.TooLarge -> {
                _uiState.update {
                    it.copy(
                        sourceSheetVisible = false,
                        imageSource = null,
                        error = AvatarError.SourceTooLarge,
                    )
                }
            }

            ImagePickResult.Failed -> {
                _uiState.update {
                    it.copy(
                        sourceSheetVisible = false,
                        imageSource = null,
                        error = AvatarError.ImageProcess,
                    )
                }
            }

            is ImagePickResult.Success -> {
                if (result.bytes.size > MAX_IMAGE_PICK_BYTES) {
                    _uiState.update {
                        it.copy(
                            sourceSheetVisible = false,
                            imageSource = null,
                            error = AvatarError.SourceTooLarge,
                        )
                    }
                    return
                }
                _uiState.update {
                    it.copy(
                        sourceSheetVisible = false,
                        isPreparing = true,
                        error = null,
                    )
                }
                viewModelScope.launch {
                    try {
                        val prepared =
                            withContext(dispatcher) {
                                prepare(result.bytes, MAX_SOURCE_DIMENSION)
                            }
                        _uiState.update {
                            it.copy(
                                isPreparing = false,
                                sourceBytes = prepared,
                                cropOpen = true,
                                imageSource = source,
                                zoom = MIN_ZOOM,
                                offsetX = 0f,
                                offsetY = 0f,
                                error = null,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        _uiState.update {
                            it.copy(
                                isPreparing = false,
                                imageSource = null,
                                error = AvatarError.ImageProcess,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun dismissCrop() {
        val state = _uiState.value
        if (state.isUploading || state.isPreparing) return
        _uiState.update {
            it.copy(
                sourceBytes = null,
                cropOpen = false,
                imageSource = null,
                zoom = MIN_ZOOM,
                offsetX = 0f,
                offsetY = 0f,
                error = null,
            )
        }
    }

    private fun setZoom(zoom: Float) {
        val state = _uiState.value
        if (state.isUploading || state.isPreparing || !zoom.isFinite()) return
        _uiState.update { it.copy(zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM), error = null) }
    }

    private fun setOffset(x: Float, y: Float) {
        val state = _uiState.value
        if (state.isUploading || state.isPreparing || !x.isFinite() || !y.isFinite()) return
        _uiState.update { it.copy(offsetX = x, offsetY = y, error = null) }
    }

    private fun resetCrop() {
        val state = _uiState.value
        if (state.isUploading || state.isPreparing) return
        _uiState.update {
            it.copy(
                zoom = MIN_ZOOM,
                offsetX = 0f,
                offsetY = 0f,
                error = null,
            )
        }
    }

    private fun confirm(cropRect: ImageCrop) {
        val state = _uiState.value
        val sourceBytes = state.sourceBytes ?: return
        if (state.isUploading || state.isPreparing) return
        _uiState.update { it.copy(isUploading = true, error = null) }
        viewModelScope.launch {
            try {
                val cropped =
                    withContext(dispatcher) {
                        crop(sourceBytes, cropRect, AVATAR_OUTPUT_SIZE)
                    }
                val result = authRepository.uploadAvatar(cropped, "avatar.jpg")
                val _ =
                    result.fold(
                        onSuccess = {
                            _uiState.update {
                                it.copy(
                                    isUploading = false,
                                    sourceBytes = null,
                                    cropOpen = false,
                                    imageSource = null,
                                    zoom = MIN_ZOOM,
                                    offsetX = 0f,
                                    offsetY = 0f,
                                    error = null,
                                )
                            }
                            _events.tryEmit(AvatarEditorEvent.Updated)
                        },
                        onFailure = { failure ->
                            _uiState.update {
                                it.copy(
                                    isUploading = false,
                                    error =
                                        (failure as? Failure)?.toAvatarError()
                                            ?: AvatarError.Failed(Failure.Transport.Unknown(failure)),
                                )
                            }
                        },
                    )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isUploading = false,
                        error = AvatarError.ImageProcess,
                    )
                }
            }
        }
    }

    private fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun setError(error: AvatarError) {
        _uiState.update { it.copy(error = error) }
    }
}

sealed interface AvatarEditorIntent {
    data object OpenSourceSheet : AvatarEditorIntent

    data object DismissSourceSheet : AvatarEditorIntent

    data object CameraFailed : AvatarEditorIntent

    data class ImagePicked(
        val result: ImagePickResult,
        val source: AvatarImageSource = AvatarImageSource.Gallery,
    ) : AvatarEditorIntent

    data object DismissCrop : AvatarEditorIntent

    data class SetZoom(val zoom: Float) : AvatarEditorIntent

    data class SetOffset(val x: Float, val y: Float) : AvatarEditorIntent

    data object ResetCrop : AvatarEditorIntent

    data class Confirm(val crop: ImageCrop) : AvatarEditorIntent

    data object ClearError : AvatarEditorIntent

    data object ImageLoadFailed : AvatarEditorIntent
}

sealed interface AvatarEditorEvent {
    data object Updated : AvatarEditorEvent
}

data class AvatarEditorUiState(
    val sourceSheetVisible: Boolean = false,
    val sourceBytes: ByteArray? = null,
    val isPreparing: Boolean = false,
    val cropOpen: Boolean = false,
    val imageSource: AvatarImageSource? = null,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val isUploading: Boolean = false,
    val error: AvatarError? = null,
) {
    val canPickAvatar: Boolean
        get() = !cropOpen && !isPreparing && !isUploading
}

enum class AvatarImageSource {
    Camera,
    Gallery,
}

sealed interface AvatarError {
    data object Camera : AvatarError

    data object ImageProcess : AvatarError

    data object Save : AvatarError

    data object TooLarge : AvatarError

    data object SourceTooLarge : AvatarError

    data object UnsupportedType : AvatarError

    data object ImageLoad : AvatarError

    data class Failed(val failure: Failure) : AvatarError
}

internal fun Failure.toAvatarError(): AvatarError =
    when {
        this is Failure.Http && status == HttpStatusCode.PayloadTooLarge -> AvatarError.TooLarge
        this is Failure.Http && status == HttpStatusCode.UnsupportedMediaType -> AvatarError.UnsupportedType
        else -> AvatarError.Failed(this)
    }
