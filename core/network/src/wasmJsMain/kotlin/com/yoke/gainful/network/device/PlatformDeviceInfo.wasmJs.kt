package com.yoke.gainful.network.device

import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.common.BuildConfig
import com.yoke.gainful.network.platformUserAgent
import kotlin.js.ExperimentalWasmJsInterop

internal actual fun platformDeviceInfo(): DeviceInfo =
    browserDeviceInfo(
        BrowserEnvironment(
            userAgent = platformUserAgent(),
            brands = runCatching { browserBrands() }.getOrDefault(emptyList()),
            platformHint = runCatching { browserPlatformHint() }.getOrNull(),
        ),
        appVersion = BuildConfig.APP_VERSION,
    )

@OptIn(ExperimentalWasmJsInterop::class)
private fun browserBrandsRaw(): String =
    js(
        """(() => {
            const data = navigator.userAgentData;
            if (!data || !Array.isArray(data.brands)) return '';
            return data.brands.map((item) => item.brand).join('|');
        })()""",
    )

private fun browserBrands(): List<String> =
    browserBrandsRaw()
        .split('|')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

@OptIn(ExperimentalWasmJsInterop::class)
private fun browserPlatformHintRaw(): String =
    js(
        """(() => {
            const data = navigator.userAgentData;
            return data && typeof data.platform === 'string' ? data.platform : '';
        })()""",
    )

private fun browserPlatformHint(): String? =
    browserPlatformHintRaw()
        .trim()
        .takeIf { it.isNotEmpty() }
