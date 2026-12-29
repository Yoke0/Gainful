package com.yoke.gainful.server.infra.util

object EmailMasking {
    fun mask(email: String): String {
        val at = email.lastIndexOf('@')
        if (at <= 0) return "••••"
        val local = email.substring(0, at)
        val domain = email.substring(at)
        return local.take(3) + "••••" + domain
    }
}
