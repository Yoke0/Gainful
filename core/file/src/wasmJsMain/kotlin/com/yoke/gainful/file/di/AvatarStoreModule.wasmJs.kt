package com.yoke.gainful.file.di

import com.yoke.gainful.file.AvatarStore
import com.yoke.gainful.file.sharedWebAvatarStore
import org.koin.dsl.module

actual val avatarStoreModule =
    module {
        single<AvatarStore> { sharedWebAvatarStore }
    }
