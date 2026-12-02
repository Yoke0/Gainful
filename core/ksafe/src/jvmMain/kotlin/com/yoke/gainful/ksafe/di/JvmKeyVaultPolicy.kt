package com.yoke.gainful.ksafe.di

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
            osName = System.getProperty("os.name", ""),
            configuredProperty = System.getProperty("ksafe.jvm.keyVault"),
            configuredEnvironment = System.getenv("KSAFE_JVM_KEY_VAULT"),
        )
    ) {
        System.setProperty("ksafe.jvm.keyVault", "software")
    }
}

internal fun shouldDefaultToSoftwareVault(
    osName: String,
    configuredProperty: String?,
    configuredEnvironment: String?,
): Boolean =
    (osName.startsWith("Mac", ignoreCase = true) || osName.equals("Darwin", ignoreCase = true)) &&
        configuredProperty == null && configuredEnvironment == null
