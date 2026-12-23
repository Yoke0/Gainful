package com.yoke.gainful.server.config

import com.yoke.gainful.server.security.token.JwtTokenService
import com.yoke.gainful.server.security.token.TokenService
import com.yoke.gainful.server.service.AuthService
import com.yoke.gainful.server.service.AvatarService
import com.yoke.gainful.server.service.LoginAttemptService
import com.yoke.gainful.server.service.SessionService
import com.yoke.gainful.server.service.TransactionService
import com.yoke.gainful.server.service.UserService
import com.yoke.gainful.server.util.PasswordUtils
import org.koin.dsl.module

fun serverModule(config: AppConfig) =
    module {
        single { config.jwt }
        single { config.upload }
        single { config.password }

        single<TokenService> { JwtTokenService() }
        single { PasswordUtils(config.password.iterations) }

        single { LoginAttemptService(config.rateLimit.login) }
        single { AuthService(get(), get(), get(), get(), get(), get()) }
        single { UserService() }
        single { SessionService(get()) }
        single { TransactionService(config.transactions) }
        single { AvatarService(get()) }
    }
