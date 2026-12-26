package com.yoke.gainful

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yoke.gainful.di.initKoin
import com.yoke.gainful.widget.WidgetContextHolder
import com.yoke.gainful.widget.WidgetRefreshWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            // The app is dark-only; keep the gesture bar transparent instead of letting the
            // system light mode add a light navigation bar scrim behind it.
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        initKoin(applicationContext)
        WidgetContextHolder.init(applicationContext)
        WidgetRefreshWorker.enqueue(applicationContext)

        setContent {
            App()
        }
    }
}
