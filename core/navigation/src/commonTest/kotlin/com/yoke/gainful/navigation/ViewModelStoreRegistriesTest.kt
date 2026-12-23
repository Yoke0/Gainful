package com.yoke.gainful.navigation

import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class ViewModelStoreRegistriesTest {
    @Test
    fun `session registry keeps the same store within one auth session`() {
        val registry = SessionViewModelStoreRegistry()

        val first = registry.storeFor("expired-1")
        val again = registry.storeFor("expired-1")

        assertSame(first, again)
    }

    @Test
    fun `session registry replaces the store when the session key changes`() {
        val registry = SessionViewModelStoreRegistry()

        val first = registry.storeFor("expired-1")
        val second = registry.storeFor("expired-2")

        assertNotSame(first, second)
        assertSame(second, registry.storeFor("expired-2"))
    }

    @Test
    fun `navigation registry keeps stores within the same authenticated session`() {
        val registry = ViewModelStoreRegistry()
        registry.beginSession(1L)
        val first = registry.getOrCreate("settings")

        registry.beginSession(1L)

        assertSame(first, registry.getOrCreate("settings"))
    }

    @Test
    fun `navigation registry clears stores when the authenticated session changes`() {
        val registry = ViewModelStoreRegistry()
        registry.beginSession(1L)
        val first = registry.getOrCreate("settings")

        registry.beginSession(2L)

        assertNotSame(first, registry.getOrCreate("settings"))
    }

    @Test
    fun `navigation registry clears stores when the session ends`() {
        val registry = ViewModelStoreRegistry()
        registry.beginSession(1L)
        val first = registry.getOrCreate("import")

        registry.beginSession(null)

        assertNotSame(first, registry.getOrCreate("import"))
    }

    @Test
    fun `navigation registry keeps stores when signing in from the logged-out app`() {
        val registry = ViewModelStoreRegistry()
        registry.beginSession(null)
        val settings = registry.getOrCreate("settings")

        registry.beginSession(1L)

        assertSame(settings, registry.getOrCreate("settings"))
    }

    @Test
    fun `navigation registry starts empty on the first authenticated session`() {
        val registry = ViewModelStoreRegistry()

        registry.beginSession(1L)

        assertSame(registry.getOrCreate("settings"), registry.getOrCreate("settings"))
    }
}
