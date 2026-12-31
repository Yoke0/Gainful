package com.yoke.gainful.ksafe.di

import com.yoke.gainful.ksafe.SecureTokenStorage
import com.yoke.gainful.ksafe.TokenStorage
import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.KSafeConfig
import org.koin.dsl.module

actual val ksafeModule =
    module {
        single {
            configureJvmKeyVault()
            KSafe(config = KSafeConfig(appNamespace = DESKTOP_APP_NAMESPACE))
        }
        single<TokenStorage> { SecureTokenStorage(get()) }
    }
