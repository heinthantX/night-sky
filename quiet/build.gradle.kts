plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "app.nightsky.quiet"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 33 }
    buildFeatures { compose = true }
}
kotlin { jvmToolchain(21) }
dependencies {
    api(project(":core"))
    implementation(project(":look"))
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
