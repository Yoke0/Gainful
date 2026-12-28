package com.yoke.gainful.ksafe.di

import com.yoke.gainful.common.DesktopOs

internal const val DESKTOP_APP_NAMESPACE = "com.yoke.gainful"

/**
 * Ad-hoc macOS builds can trigger Keychain access prompts after rebuilding. Default to
 * KSafe's software vault until signed distribution is configured, but honor explicit
 * property/environment choices so signed builds can opt back into the OS vault.
 * Software keys are readable by processes running as the same user, not OS-vault protected.
 */
internal fun configureJvmKeyVault() {
    if (
        shouldDefaultToSoftwareVault(
            os = DesktopOs.current(),
            configuredProperty = System.getProperty("ksafe.jvm.keyVault"),
            configuredEnvironment = System.getenv("KSAFE_JVM_KEY_VAULT"),
        )
    ) {
        System.setProperty("ksafe.jvm.keyVault", "software")
    }
}

internal fun shouldDefaultToSoftwareVault(
    os: DesktopOs,
    configuredProperty: String?,
    configuredEnvironment: String?,
): Boolean =
    os.isMacOs && configuredProperty == null && configuredEnvironment == null
