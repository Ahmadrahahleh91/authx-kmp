plugins { id("authx.android.application.compose") }
android {
    namespace = "io.github.ahmadrahahleh91.authx.catalog"
    defaultConfig {
        applicationId = "io.github.ahmadrahahleh91.authx.catalog"
        manifestPlaceholders["appAuthRedirectScheme"] = "io.github.ahmadrahahleh91.authx.catalog"
    }
}
dependencies {
    implementation(project(":samples:catalog:shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
}
