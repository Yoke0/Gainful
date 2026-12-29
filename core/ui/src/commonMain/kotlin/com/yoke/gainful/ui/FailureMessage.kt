package com.yoke.gainful.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.yoke.gainful.api.rest.Failure
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.failure_bad_request
import gainful.core.ui.generated.resources.failure_conflict
import gainful.core.ui.generated.resources.failure_forbidden
import gainful.core.ui.generated.resources.failure_method_not_allowed
import gainful.core.ui.generated.resources.failure_network
import gainful.core.ui.generated.resources.failure_not_found
import gainful.core.ui.generated.resources.failure_payload_too_large
import gainful.core.ui.generated.resources.failure_rate_limited
import gainful.core.ui.generated.resources.failure_serialization
import gainful.core.ui.generated.resources.failure_server
import gainful.core.ui.generated.resources.failure_timeout
import gainful.core.ui.generated.resources.failure_unauthorized
import gainful.core.ui.generated.resources.failure_unknown
import gainful.core.ui.generated.resources.failure_unsupported_media_type
import io.ktor.http.HttpStatusCode
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun FailureMessage(
    failure: Failure,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    Text(
        text = failureMessageText(failure),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier,
        textAlign = textAlign,
    )
}

/**
 * Localized text for a shared API [Failure], reusable outside [FailureMessage] (for example in
 * a Snackbar). A null failure maps to the generic failure copy.
 */
@Composable
fun failureMessageText(failure: Failure?): String =
    stringResource(failureMessageResource(failure))

/** Suspending variant for event collectors that cannot call composables. */
suspend fun failureMessage(failure: Failure?): String =
    getString(failureMessageResource(failure))

private fun failureMessageResource(failure: Failure?): StringResource =
    when (failure) {
        null -> {
            Res.string.failure_unknown
        }

        is Failure.Http -> {
            when (failure.status) {
                HttpStatusCode.BadRequest -> {
                    Res.string.failure_bad_request
                }

                HttpStatusCode.Unauthorized -> {
                    Res.string.failure_unauthorized
                }

                HttpStatusCode.Forbidden -> {
                    Res.string.failure_forbidden
                }

                HttpStatusCode.NotFound -> {
                    Res.string.failure_not_found
                }

                HttpStatusCode.MethodNotAllowed -> {
                    Res.string.failure_method_not_allowed
                }

                HttpStatusCode.Conflict -> {
                    Res.string.failure_conflict
                }

                HttpStatusCode.PayloadTooLarge -> {
                    Res.string.failure_payload_too_large
                }

                HttpStatusCode.UnsupportedMediaType -> {
                    Res.string.failure_unsupported_media_type
                }

                HttpStatusCode.TooManyRequests -> {
                    Res.string.failure_rate_limited
                }

                HttpStatusCode.InternalServerError -> {
                    Res.string.failure_server
                }

                else -> {
                    if (failure.status.value >= 500) {
                        Res.string.failure_server
                    } else {
                        Res.string.failure_unknown
                    }
                }
            }
        }

        is Failure.Transport.Network -> {
            Res.string.failure_network
        }

        is Failure.Transport.Timeout -> {
            Res.string.failure_timeout
        }

        is Failure.Transport.Serialization -> {
            Res.string.failure_serialization
        }

        is Failure.Transport.Unknown -> {
            Res.string.failure_unknown
        }
    }
