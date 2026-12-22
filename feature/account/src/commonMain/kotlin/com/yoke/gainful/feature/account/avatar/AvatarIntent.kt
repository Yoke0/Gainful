package com.yoke.gainful.feature.account.avatar

import com.yoke.gainful.api.Failure
import io.ktor.http.HttpStatusCode

sealed interface AvatarIntent {
    data class SelectPreset(val emoji: String) : AvatarIntent

    data object Confirm : AvatarIntent

    data class SelectImage(val imageBytes: ByteArray, val fileName: String) : AvatarIntent

    data object ClearError : AvatarIntent
}

sealed interface AvatarError {
    data object ImageProcess : AvatarError

    data object Save : AvatarError

    data object TooLarge : AvatarError

    data object UnsupportedType : AvatarError

    data class Failed(val failure: Failure) : AvatarError
}

internal fun Failure.toAvatarError(): AvatarError =
    when {
        this is Failure.Http && status == HttpStatusCode.PayloadTooLarge -> AvatarError.TooLarge
        this is Failure.Http && status == HttpStatusCode.UnsupportedMediaType -> AvatarError.UnsupportedType
        else -> AvatarError.Failed(this)
    }
