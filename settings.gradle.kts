@file:Suppress("UnstableApiUsage")

rootProject.name = "Gainful"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":androidApp")
include(":desktopApp")
include(":web")
include(":web:app")
include(":shared")

include(":core:common")
include(":core:model")
include(":core:designsystem")
include(":core:data")
include(":core:database")
include(":core:network")
include(":core:domain")
include(":core:ui")
include(":core:timeago")
include(":core:navigation")
include(":core:datastore")
include(":core:ksafe")
include(":core:sync")
include(":core:file")
include(":core:widget")
include(":core:proto")

include(":feature:dashboard")
include(":feature:holdings")
include(":feature:watchlist")
include(":feature:transactions")
include(":feature:settings")
include(":feature:account")
include(":feature:legal")

include(":api:rest")
include(":api:push")
include(":server:app")
include(":server:sync")
