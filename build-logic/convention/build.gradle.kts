plugins {
    `kotlin-dsl`
    alias(libs.plugins.spotless)
}

group = "io.github.ahmadrahahleh91.authx.buildlogic"

dependencies {
    implementation(libs.android.gradlePlugin)
    implementation(libs.kotlingradlePlugin)
    implementation(libs.kotlin.composegradlePlugin)
    implementation(libs.dokka.gradlePlugin)
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktfmt("0.64").kotlinlangStyle()
    }
    kotlinGradle {
        target("*.gradle.kts", "src/**/*.gradle.kts")
        ktfmt("0.64").kotlinlangStyle()
    }
}
