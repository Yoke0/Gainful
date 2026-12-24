package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import gainful.core.file.generated.resources.Res
import gainful.core.file.generated.resources.image_picker_filter
import gainful.core.file.generated.resources.image_picker_title
import org.jetbrains.compose.resources.stringResource
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
actual fun rememberImagePickerLauncher(onResult: (ImagePickResult) -> Unit): ImagePickerLauncher {
    val title = stringResource(Res.string.image_picker_title)
    val filter = stringResource(Res.string.image_picker_filter)
    val currentOnResult = rememberUpdatedState(onResult)
    return remember(title, filter) {
        object : ImagePickerLauncher {
            override fun launch() {
                val chooser =
                    JFileChooser().apply {
                        dialogTitle = title
                        fileSelectionMode = JFileChooser.FILES_ONLY
                        isMultiSelectionEnabled = false
                        fileFilter =
                            FileNameExtensionFilter(
                                filter,
                                "jpg",
                                "jpeg",
                                "png",
                                "webp",
                            )
                    }
                if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) {
                    currentOnResult.value(ImagePickResult.Cancelled)
                    return
                }
                val file = chooser.selectedFile ?: File("")
                if (!file.isFile) {
                    currentOnResult.value(ImagePickResult.Failed)
                    return
                }
                currentOnResult.value(
                    if (file.length() > MAX_IMAGE_PICK_BYTES) {
                        ImagePickResult.TooLarge
                    } else {
                        try {
                            ImagePickResult.Success(file.readBytes(), file.name)
                        } catch (_: Exception) {
                            ImagePickResult.Failed
                        }
                    },
                )
            }
        }
    }
}

@Composable
actual fun rememberCameraLauncher(
    onResult: (ImagePickResult) -> Unit,
    accountId: String?,
): ImagePickerLauncher {
    val currentOnResult = rememberUpdatedState(onResult)
    return remember {
        object : ImagePickerLauncher {
            override fun launch() {
                currentOnResult.value(ImagePickResult.Failed)
            }
        }
    }
}

@Composable
actual fun isCameraAvailable(): Boolean = false
