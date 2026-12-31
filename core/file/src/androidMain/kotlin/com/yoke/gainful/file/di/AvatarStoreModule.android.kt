package com.yoke.gainful.file.di

import com.yoke.gainful.file.AvatarStore
import com.yoke.gainful.file.FileAvatarStore
import com.yoke.gainful.file.avatarCacheRootPath
import okio.FileSystem
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual val avatarStoreModule =
    module {
        single<AvatarStore> { FileAvatarStore(avatarCacheRootPath(androidContext()), FileSystem.SYSTEM) }
    }
