package com.yoke.gainful.ksafe.di

import com.yoke.gainful.ksafe.SecureTokenStorage
import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.KSafeConfig
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopTokenStorageTest {
    @Test
    fun softwareTokensPersistAndAreIsolatedFromOtherApps() =
        withSoftwareVault { baseDir ->
            val config = KSafeConfig(appNamespace = DESKTOP_APP_NAMESPACE)
            val store = KSafe(baseDir = baseDir, config = config)
            try {
                runBlocking { SecureTokenStorage(store).saveTokens("gainful-access", "gainful-refresh") }
            } finally {
                store.close()
            }

            val otherStore = KSafe(baseDir = baseDir, config = KSafeConfig(appNamespace = "com.example.other"))
            try {
                assertNull(SecureTokenStorage(otherStore).accessToken)
                runBlocking { SecureTokenStorage(otherStore).saveTokens("other-access", "other-refresh") }
            } finally {
                otherStore.close()
            }

            val reopened = KSafe(baseDir = baseDir, config = config)
            try {
                val tokens = SecureTokenStorage(reopened)
                assertEquals("gainful-access", tokens.accessToken)
                assertEquals("gainful-refresh", tokens.refreshToken)
                runBlocking { tokens.clearTokens() }
                assertNull(tokens.accessToken)
                assertNull(tokens.refreshToken)
            } finally {
                reopened.close()
            }
        }

    @Test
    fun importsLegacySoftwareTokensIntoAppNamespace() =
        withSoftwareVault { baseDir ->
            val legacy = KSafe(baseDir = baseDir)
            try {
                runBlocking { SecureTokenStorage(legacy).saveTokens("legacy-access", "legacy-refresh") }
            } finally {
                legacy.close()
            }

            val namespaced = KSafe(baseDir = baseDir, config = KSafeConfig(appNamespace = DESKTOP_APP_NAMESPACE))
            try {
                val tokens = SecureTokenStorage(namespaced)
                assertEquals("legacy-access", tokens.accessToken)
                assertEquals("legacy-refresh", tokens.refreshToken)
            } finally {
                namespaced.close()
            }
        }

    private fun withSoftwareVault(block: (File) -> Unit) {
        val previous = System.getProperty("ksafe.jvm.keyVault")
        val baseDir = Files.createTempDirectory("gainful-ksafe-test-").toFile()
        System.setProperty("ksafe.jvm.keyVault", "software")
        try {
            block(baseDir)
        } finally {
            if (previous == null) {
                System.clearProperty("ksafe.jvm.keyVault")
            } else {
                System.setProperty("ksafe.jvm.keyVault", previous)
            }
            baseDir.deleteRecursively()
        }
    }
}
