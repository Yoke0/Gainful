package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.AVFoundation.AVAuthorizationStatusDenied
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVAuthorizationStatusRestricted
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSData
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlin.time.Clock

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberImagePickerLauncher(onResult: (ImagePickResult) -> Unit): ImagePickerLauncher {
    val currentOnResult = rememberUpdatedState(onResult)
    val viewController = LocalUIViewController.current
    return remember(viewController) {
        object : ImagePickerLauncher {
            private var delegate: NSObject? = null

            override fun launch() {
                val config =
                    PHPickerConfiguration().apply {
                        filter = PHPickerFilter.imagesFilter
                        selectionLimit = 1
                    }
                val picker = PHPickerViewController(configuration = config)
                val pickerDelegate =
                    object : NSObject(), PHPickerViewControllerDelegateProtocol {
                        override fun picker(
                            picker: PHPickerViewController,
                            didFinishPicking: List<*>,
                        ) {
                            picker.dismissViewControllerAnimated(true, completion = null)
                            if (didFinishPicking.isEmpty()) {
                                currentOnResult.value(ImagePickResult.Cancelled)
                                return
                            }
                            val result = didFinishPicking.firstOrNull() as? PHPickerResult
                            val provider = result?.itemProvider
                            if (provider != null && provider.hasItemConformingToTypeIdentifier("public.image")) {
                                provider.loadDataRepresentationForTypeIdentifier(
                                    "public.image",
                                ) { data, _ ->
                                    if (data == null) {
                                        currentOnResult.value(ImagePickResult.Failed)
                                    } else if (data.length.toLong() > MAX_IMAGE_PICK_BYTES) {
                                        currentOnResult.value(ImagePickResult.TooLarge)
                                    } else {
                                        // Normalize HEIC/HEIF gallery assets to JPEG so the shared
                                        // Skia pipeline can decode them.
                                        val jpeg =
                                            UIImage.imageWithData(data)?.let { image ->
                                                UIImageJPEGRepresentation(image, 0.9)
                                            }
                                        if (jpeg == null) {
                                            currentOnResult.value(ImagePickResult.Failed)
                                        } else if (jpeg.length.toLong() > MAX_IMAGE_PICK_BYTES) {
                                            currentOnResult.value(ImagePickResult.TooLarge)
                                        } else {
                                            currentOnResult.value(
                                                ImagePickResult.Success(
                                                    jpeg.toByteArray(),
                                                    "avatar_${Clock.System.now().epochSeconds}.jpg",
                                                ),
                                            )
                                        }
                                    }
                                }
                            } else {
                                currentOnResult.value(ImagePickResult.Failed)
                            }
                        }
                    }
                delegate = pickerDelegate
                picker.delegate = pickerDelegate
                viewController.presentViewController(picker, animated = true, completion = null)
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberCameraLauncher(
    onResult: (ImagePickResult) -> Unit,
    accountId: String?,
): ImagePickerLauncher {
    val currentOnResult = rememberUpdatedState(onResult)
    val viewController = LocalUIViewController.current
    return remember(viewController) {
        object : ImagePickerLauncher {
            private var delegate: NSObject? = null

            override fun launch() {
                if (!cameraAvailable()) {
                    currentOnResult.value(ImagePickResult.Failed)
                    return
                }
                when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
                    AVAuthorizationStatusDenied,
                    AVAuthorizationStatusRestricted,
                    -> {
                        currentOnResult.value(ImagePickResult.Failed)
                    }

                    AVAuthorizationStatusNotDetermined -> {
                        AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                            dispatch_async(dispatch_get_main_queue()) {
                                if (granted) {
                                    presentCamera()
                                } else {
                                    currentOnResult.value(ImagePickResult.Failed)
                                }
                            }
                        }
                    }

                    else -> {
                        presentCamera()
                    }
                }
            }

            private fun presentCamera() {
                val picker = UIImagePickerController()
                picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
                val pickerDelegate =
                    object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
                        override fun imagePickerController(
                            picker: UIImagePickerController,
                            didFinishPickingMediaWithInfo: Map<Any?, *>,
                        ) {
                            picker.dismissViewControllerAnimated(true, completion = null)
                            val image =
                                didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
                            val data = image?.let { UIImageJPEGRepresentation(it, 0.9) }
                            if (data == null) {
                                currentOnResult.value(ImagePickResult.Failed)
                            } else if (data.length.toLong() > MAX_IMAGE_PICK_BYTES) {
                                currentOnResult.value(ImagePickResult.TooLarge)
                            } else {
                                currentOnResult.value(
                                    ImagePickResult.Success(data.toByteArray(), "avatar_camera.jpg"),
                                )
                            }
                        }

                        override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
                            picker.dismissViewControllerAnimated(true, completion = null)
                            currentOnResult.value(ImagePickResult.Cancelled)
                        }
                    }
                delegate = pickerDelegate
                picker.delegate = pickerDelegate
                viewController.presentViewController(picker, animated = true, completion = null)
            }
        }
    }
}

@Composable
actual fun isCameraAvailable(): Boolean = cameraAvailable()

private fun cameraAvailable(): Boolean =
    UIImagePickerController.isSourceTypeAvailable(
        UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera,
    )

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val length = length.toInt()
    val bytes = ByteArray(length)
    if (length > 0) {
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), this.bytes, this.length)
        }
    }
    return bytes
}
