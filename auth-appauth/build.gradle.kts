import org.jetbrains.kotlin.gradle.dsl.JvmTarget
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.dokka)
}
kotlin {
    explicitApi()
    jvmToolchain(17)
    android {
        namespace = "io.github.ahmadrahahleh91.authx.appauth"
        compileSdk = 36
        minSdk = 23
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(project(":authx-core"))
        }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.kotlinx.coroutines.test) }
        androidMain.dependencies { implementation(libs.appauth.android); api(libs.androidx.activity.compose) }
        
    }
}
mavenPublishing {
    pom {
        name.set("AuthX: ${project.name}")
        description.set("Native AppAuth integration for Android and an iOS host bridge.")
    }
}
