
@file:Suppress("ktlint:standard:function-naming")

package com.yoke.gainful

import androidx.compose.ui.window.ComposeUIViewController
import com.yoke.gainful.di.initKoin
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    initKoin()
    return ComposeUIViewController { App() }
}
