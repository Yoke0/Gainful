package com.yoke.gainful.ksafe.di

import com.yoke.gainful.common.DesktopOs
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JvmKeyVaultPolicyTest {
    @Test
    fun defaultsToSoftwareOnlyOnMac() {
        assertTrue(shouldDefaultToSoftwareVault(DesktopOs.MACOS, null, null))
        assertFalse(shouldDefaultToSoftwareVault(DesktopOs.WINDOWS, null, null))
        assertFalse(shouldDefaultToSoftwareVault(DesktopOs.LINUX, null, null))
        assertFalse(shouldDefaultToSoftwareVault(DesktopOs.OTHER, null, null))
    }

    @Test
    fun honorsExplicitPropertyAndEnvironment() {
        assertFalse(shouldDefaultToSoftwareVault(DesktopOs.MACOS, "os", null))
        assertFalse(shouldDefaultToSoftwareVault(DesktopOs.MACOS, null, "os"))
        assertFalse(shouldDefaultToSoftwareVault(DesktopOs.MACOS, "software", null))
        assertFalse(shouldDefaultToSoftwareVault(DesktopOs.MACOS, null, "software"))
    }
}
