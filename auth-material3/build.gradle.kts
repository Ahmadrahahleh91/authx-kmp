import org.jetbrains.kotlin.gradle.dsl.JvmTarget
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.dokka)
}
kotlin {
    explicitApi()
    jvmToolchain(17)
    android {
        namespace = "io.github.ahmadrahahleh91.authx.material3"
        compileSdk = 36
        minSdk = 23
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(project(":authx-compose"))
            api(libs.compose.ui.mpp)
            implementation(libs.compose.material3.mpp)
            implementation(libs.compose.foundation.mpp)
        }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.kotlinx.coroutines.test) }
        
        jvmTest.dependencies { implementation(libs.junit.jupiter); implementation(libs.kotlin.test.junit5) }
    }
}
mavenPublishing {
    pom {
        name.set("AuthX: ${project.name}")
        description.set("Material 3 sign-in, error and session controls for AuthX.")
    }
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
