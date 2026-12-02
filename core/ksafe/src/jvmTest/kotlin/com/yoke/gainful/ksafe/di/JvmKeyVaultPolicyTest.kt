package com.yoke.gainful.ksafe.di

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JvmKeyVaultPolicyTest {
    @Test
    fun defaultsToSoftwareOnlyOnMac() {
        assertTrue(shouldDefaultToSoftwareVault("Mac OS X", null, null))
        assertTrue(shouldDefaultToSoftwareVault("Darwin", null, null))
        assertFalse(shouldDefaultToSoftwareVault("Windows 11", null, null))
        assertFalse(shouldDefaultToSoftwareVault("Linux", null, null))
        assertFalse(shouldDefaultToSoftwareVault("", null, null))
    }

    @Test
    fun honorsExplicitPropertyAndEnvironment() {
        assertFalse(shouldDefaultToSoftwareVault("Mac OS X", "os", null))
        assertFalse(shouldDefaultToSoftwareVault("Mac OS X", null, "os"))
        assertFalse(shouldDefaultToSoftwareVault("Mac OS X", "software", null))
        assertFalse(shouldDefaultToSoftwareVault("Mac OS X", null, "software"))
    }
}
