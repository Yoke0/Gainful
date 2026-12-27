package com.yoke.gainful.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Data
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import java.awt.Font
import java.io.File
import java.util.concurrent.TimeUnit
import org.jetbrains.skia.Color as SkiaColor
import org.jetbrains.skia.Image as SkiaImage

private val osName = System.getProperty("os.name").orEmpty()
private val isWindows = osName.startsWith("Windows", ignoreCase = true)
private val isLinux = osName.contains("Linux", ignoreCase = true)

@Composable
internal actual fun SystemWindowControlIcon(
    icon: WindowControlIcon,
    tint: Color,
): Boolean =
    when {
        isWindows -> WindowsWindowControlIcon(icon, tint)
        isLinux -> LinuxWindowControlIcon(icon, tint)
        else -> false
    }

@OptIn(ExperimentalTextApi::class)
private val windowsIconFontFamily: FontFamily? by lazy {
    listOf("Segoe Fluent Icons", "Segoe MDL2 Assets")
        .firstOrNull(::hasFontFamily)
        ?.let { FontFamily(it) }
}

private fun hasFontFamily(name: String): Boolean =
    Font(name, Font.PLAIN, 12).family.equals(name, ignoreCase = true)

@Composable
private fun WindowsWindowControlIcon(
    icon: WindowControlIcon,
    tint: Color,
): Boolean {
    val fontFamily = windowsIconFontFamily ?: return false
    Box(
        modifier = Modifier.size(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = windowsGlyph(icon),
            color = tint,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = fontFamily),
            maxLines = 1,
        )
    }
    return true
}

private fun windowsGlyph(icon: WindowControlIcon): String =
    when (icon) {
        WindowControlIcon.Minimize -> "\uE921"
        WindowControlIcon.Maximize -> "\uE922"
        WindowControlIcon.Restore -> "\uE923"
        WindowControlIcon.Close -> "\uE8BB"
    }

@Composable
private fun LinuxWindowControlIcon(
    icon: WindowControlIcon,
    tint: Color,
): Boolean {
    val bitmap by
        produceState<ImageBitmap?>(initialValue = null, icon) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching { LinuxWindowControlIcons.load(icon) }.getOrNull()
                }
        }
    val loadedBitmap = bitmap ?: return false
    Image(
        bitmap = loadedBitmap,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
    )
    return true
}

private object LinuxWindowControlIcons {
    private val iconNames =
        mapOf(
            WindowControlIcon.Minimize to
                listOf("window-minimize-symbolic", "window-minimize", "minimize-symbolic"),
            WindowControlIcon.Maximize to
                listOf("window-maximize-symbolic", "window-maximize", "maximize-symbolic"),
            WindowControlIcon.Restore to
                listOf("window-restore-symbolic", "window-restore", "restore-symbolic"),
            WindowControlIcon.Close to
                listOf("window-close-symbolic", "window-close", "close-symbolic"),
        )
    private val cache = mutableMapOf<WindowControlIcon, ImageBitmap?>()
    private val themeIndexes = mutableMapOf<String, Map<String, List<File>>>()

    private val baseDirs: List<File> by lazy {
        val home = System.getProperty("user.home").orEmpty()
        val dataHome =
            System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                ?: File(home, ".local/share").path
        listOf(
            File(dataHome, "icons"),
            File(home, ".icons"),
            File("/usr/local/share/icons"),
            File("/usr/share/icons"),
        ).filter { it.isDirectory }
    }

    private val themes: List<String> by lazy {
        val initial = linkedSetOf<String>()
        System.getenv("GTK_THEME")
            ?.substringBefore(':')
            ?.trim()
            ?.trim('"', '\'')
            ?.takeIf { it.isNotEmpty() }
            ?.let { initial += it }
        System.getenv("ICON_THEME")
            ?.trim()
            ?.trim('"', '\'')
            ?.takeIf { it.isNotEmpty() }
            ?.let { initial += it }
        gsettingsIconTheme()?.let { initial += it }
        gtkSettingsIconTheme()?.let { initial += it }
        kdeIconTheme()?.let { initial += it }
        desktopIconThemes().forEach { initial += it }
        initial += listOf("Adwaita", "Yaru", "breeze", "Papirus", "Papirus-Dark", "elementary", "hicolor")

        val expanded = linkedSetOf<String>()

        fun addWithInheritance(theme: String) {
            if (!expanded.add(theme)) return
            inheritedThemes(theme).forEach(::addWithInheritance)
        }
        initial.forEach(::addWithInheritance)
        expanded.toList()
    }

    fun load(icon: WindowControlIcon): ImageBitmap? {
        synchronized(cache) {
            if (cache.containsKey(icon)) return cache[icon]
        }
        val bitmap = loadFromThemes(icon)
        synchronized(cache) {
            cache[icon] = bitmap
        }
        return bitmap
    }

    private fun loadFromThemes(icon: WindowControlIcon): ImageBitmap? {
        val names = iconNames[icon] ?: return null
        for (theme in themes) {
            val index = themeIndex(theme)
            for (name in names) {
                val files = index[name] ?: continue
                for (file in files) {
                    decodeIcon(file)?.let { return it }
                }
            }
        }
        return null
    }

    private fun themeIndex(theme: String): Map<String, List<File>> {
        synchronized(themeIndexes) {
            themeIndexes[theme]?.let { return it }
        }
        val themeDir = themeDirectory(theme)
        val index = if (themeDir == null) emptyMap() else buildThemeIndex(themeDir)
        synchronized(themeIndexes) {
            themeIndexes[theme] = index
        }
        return index
    }

    private fun themeDirectory(theme: String): File? =
        baseDirs.asSequence().map { File(it, theme) }.firstOrNull { it.isDirectory }

    private fun inheritedThemes(theme: String): List<String> {
        val directory = themeDirectory(theme) ?: return emptyList()
        val file = File(directory, "index.theme")
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines()
                .map { it.trim() }
                .firstOrNull { it.startsWith("Inherits=") }
                ?.substringAfter("=")
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun buildThemeIndex(themeDir: File): Map<String, List<File>> {
        val index = mutableMapOf<String, MutableList<File>>()
        val _ =
            runCatching {
                themeDir.walkTopDown().maxDepth(4).forEach { file ->
                    if (!file.isFile) return@forEach
                    val extension = file.extension.lowercase()
                    if (extension != "svg" && extension != "png") return@forEach
                    val files = index.getOrPut(file.nameWithoutExtension) { mutableListOf() }
                    if (extension == "svg") {
                        files.add(0, file)
                    } else {
                        files.add(file)
                    }
                }
            }
        return index
    }

    private fun decodeIcon(file: File): ImageBitmap? =
        runCatching {
            val bytes = file.readBytes()
            if (file.extension.equals("svg", ignoreCase = true)) {
                renderSvg(bytes)
            } else {
                val image = SkiaImage.makeFromEncoded(bytes)
                if (image.hasVisiblePixels()) {
                    image.toComposeImageBitmap()
                } else {
                    image.close()
                    null
                }
            }
        }.getOrNull()

    private fun renderSvg(bytes: ByteArray): ImageBitmap? {
        val data = Data.makeFromBytes(bytes)
        val dom = SVGDOM(data)
        val surface = Surface.makeRasterN32Premul(64, 64)
        return try {
            surface.canvas.clear(SkiaColor.TRANSPARENT)
            dom.setContainerSize(64f, 64f)
            dom.render(surface.canvas)
            val image = surface.makeImageSnapshot()
            if (image.hasVisiblePixels()) {
                image.toComposeImageBitmap()
            } else {
                image.close()
                null
            }
        } finally {
            surface.close()
            dom.close()
            data.close()
        }
    }

    private fun SkiaImage.hasVisiblePixels(): Boolean {
        val bitmap = Bitmap.makeFromImage(this)
        return try {
            bitmap.readPixels()?.any { it.toInt() != 0 } == true
        } finally {
            bitmap.close()
        }
    }

    private fun gtkSettingsIconTheme(): String? =
        runCatching {
            listOf("gtk-3.0", "gtk-4.0")
                .asSequence()
                .map { File(System.getProperty("user.home").orEmpty(), ".config/$it/settings.ini") }
                .filter { it.isFile }
                .flatMap { it.readLines().asSequence() }
                .map { it.trim() }
                .firstOrNull { it.startsWith("gtk-icon-theme-name=") }
                ?.substringAfter("=")
                ?.trim()
                ?.trim('"', '\'')
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()

    private fun gsettingsIconTheme(): String? =
        runCatching {
            val process =
                ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "icon-theme")
                    .redirectErrorStream(true)
                    .start()
            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return@runCatching null
            }
            if (process.exitValue() != 0) return@runCatching null
            process.inputStream
                .bufferedReader()
                .use { it.readText() }
                .trim()
                .trim('\'', '"')
                .takeIf { it.isNotEmpty() }
        }.getOrNull()

    private fun kdeIconTheme(): String? {
        val file = File(System.getProperty("user.home").orEmpty(), ".config/kdeglobals")
        if (!file.isFile) return null
        var inIconsSection = false
        return runCatching {
            file.readLines().firstNotNullOfOrNull { line ->
                val trimmed = line.trim()
                when {
                    trimmed.startsWith("[") -> {
                        inIconsSection = trimmed == "[Icons]"
                        null
                    }

                    inIconsSection && trimmed.startsWith("Theme=") -> {
                        trimmed.substringAfter("=").trim().trim('"', '\'').takeIf { it.isNotEmpty() }
                    }

                    else -> {
                        null
                    }
                }
            }
        }.getOrNull()
    }

    private fun desktopIconThemes(): List<String> {
        val desktopTokens =
            buildList {
                addAll(System.getenv("XDG_CURRENT_DESKTOP").orEmpty().split(':'))
                add(System.getenv("DESKTOP_SESSION").orEmpty())
            }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return desktopTokens.mapNotNull { token ->
            when (token) {
                "gnome", "budgie" -> "Adwaita"
                "ubuntu", "unity" -> "Yaru"
                "kde", "plasma" -> "breeze"
                "xfce" -> "elementary"
                "cinnamon" -> "Mint-Y"
                "mate" -> "menta"
                "lxqt" -> "breeze"
                "pantheon" -> "elementary"
                "deepin" -> "deepin"
                else -> null
            }
        }
    }
}
