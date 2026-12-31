package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.browser.document
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.events.Event
import org.w3c.files.File
import org.w3c.files.FileReader
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop

@Composable
actual fun rememberImagePickerLauncher(onResult: (ImagePickResult) -> Unit): ImagePickerLauncher {
    val currentOnResult = rememberUpdatedState(onResult)
    return remember { WebImagePickerLauncher { currentOnResult.value(it) } }
}

@Composable
actual fun rememberCameraLauncher(
    onResult: (ImagePickResult) -> Unit,
    accountId: String?,
): ImagePickerLauncher {
    val currentOnResult = rememberUpdatedState(onResult)
    return remember { WebImagePickerLauncher(capture = true) { currentOnResult.value(it) } }
}

@Composable
actual fun isCameraAvailable(): Boolean = false

private class WebImagePickerLauncher(
    private val capture: Boolean = false,
    private val onResult: (ImagePickResult) -> Unit,
) : ImagePickerLauncher {
    override fun launch() {
        val input =
            (document.createElement("input") as HTMLInputElement).apply {
                type = "file"
                accept = "image/*"
                style.display = "none"
                if (capture) setAttribute("capture", "environment")
            }
        var settled = false

        fun settle(result: ImagePickResult) {
            if (settled) return
            settled = true
            input.remove()
            onResult(result)
        }
        input.onchange = {
            val file = input.files?.item(0)
            input.remove()
            if (file == null) {
                settle(ImagePickResult.Cancelled)
            } else {
                settled = true
                readFile(file.name, file.size.toDouble(), file)
            }
            Unit
        }
        input.addEventListener(
            "cancel",
            { _: Event -> settle(ImagePickResult.Cancelled) },
        )
        document.body?.appendChild(input)
        input.click()
    }

    private fun readFile(name: String, size: Double, file: File) {
        when {
            size > MAX_IMAGE_PICK_BYTES -> {
                onResult(ImagePickResult.TooLarge)
            }

            !name.hasImageExtension() -> {
                onResult(ImagePickResult.Failed)
            }

            else -> {
                val reader = FileReader()
                reader.onload = {
                    val dataUrl = readDataUrlResult(reader)
                    val encoded = dataUrl.substringAfter(',', missingDelimiterValue = "")
                    val bytes = decodeBase64(encoded)
                    if (bytes == null) {
                        onResult(ImagePickResult.Failed)
                    } else {
                        onResult(ImagePickResult.Success(bytes, name))
                    }
                    Unit
                }
                reader.onerror = {
                    onResult(ImagePickResult.Failed)
                    Unit
                }
                reader.readAsDataURL(file)
            }
        }
    }
}

@OptIn(ExperimentalEncodingApi::class)
private fun decodeBase64(value: String): ByteArray? =
    runCatching { Base64.Default.decode(value) }.getOrNull()

private fun String.hasImageExtension(): Boolean {
    val lower = lowercase()
    return listOf(".jpg", ".jpeg", ".png", ".webp", ".heic").any(lower::endsWith)
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun readDataUrlResult(reader: FileReader): String = js("reader.result")
