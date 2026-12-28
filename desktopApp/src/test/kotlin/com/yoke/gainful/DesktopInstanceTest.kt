package com.yoke.gainful

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopInstanceTest {
    @Test
    fun firstInstanceAcquiresAndSecondInstanceActivatesIt() {
        withTempDir { directory ->
            val activation = CountDownLatch(1)
            val first =
                DesktopInstance(
                    lockFile = File(directory, "instance.lock"),
                    portFile = File(directory, "instance.port"),
                    onActivate = { activation.countDown() },
                )
            val second =
                DesktopInstance(
                    lockFile = File(directory, "instance.lock"),
                    portFile = File(directory, "instance.port"),
                    onActivate = {},
                )
            try {
                assertTrue(first.tryAcquire())
                assertFalse(second.tryAcquire())
                assertTrue(activation.await(5, TimeUnit.SECONDS))
                assertTrue(File(directory, "instance.port").exists())
            } finally {
                second.close()
                first.close()
            }
        }
    }

    @Test
    fun canReacquireAfterPrimaryCloses() {
        withTempDir { directory ->
            val first =
                DesktopInstance(
                    lockFile = File(directory, "instance.lock"),
                    portFile = File(directory, "instance.port"),
                    onActivate = {},
                )
            val second =
                DesktopInstance(
                    lockFile = File(directory, "instance.lock"),
                    portFile = File(directory, "instance.port"),
                    onActivate = {},
                )
            try {
                assertTrue(first.tryAcquire())
                first.close()
                assertFalse(File(directory, "instance.port").exists())
                assertTrue(second.tryAcquire())
            } finally {
                second.close()
                first.close()
            }
        }
    }

    private fun withTempDir(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("gainful-instance-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
