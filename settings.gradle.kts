pluginManagement {
    includeBuild("build-logic/convention")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "authx-kmp"
include(":authx-core")
project(":authx-core").projectDir = file("auth-core")
include(":authx-appauth")
project(":authx-appauth").projectDir = file("auth-appauth")
include(":authx-compose")
project(":authx-compose").projectDir = file("auth-compose")
include(":authx-material3")
project(":authx-material3").projectDir = file("auth-material3")
include(":authx-testing")
project(":authx-testing").projectDir = file("auth-testing")
include(":authx-compose-testing")
project(":authx-compose-testing").projectDir = file("auth-compose-testing")
include(":samples:catalog", ":samples:catalog:shared")
