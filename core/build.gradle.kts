plugins { id("com.android.library") }
android {
    namespace = "app.nightsky.core"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 33 }
}
kotlin { jvmToolchain(21) }
dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
}
