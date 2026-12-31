package com.yoke.gainful.ksafe.di

import com.yoke.gainful.ksafe.SecureTokenStorage
import com.yoke.gainful.ksafe.TokenStorage
import eu.anifantakis.lib.ksafe.KSafe
import org.koin.dsl.module

actual val ksafeModule =
    module {
        single { KSafe() }
        single<TokenStorage> { SecureTokenStorage(get()) }
    }
