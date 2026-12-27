plugins { id("com.android.library") }
android {
    namespace = "app.nightsky.look"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 33 }
}
// look/local is git-ignored: the icon pack entries for the owner's own apps (tools/icons.mjs writes them).
if (file("local").isDirectory) {
    android.sourceSets {
        listOf("debug", "release").forEach {
            getByName(it).res.directories.add("local/res")
            getByName(it).assets.directories.add("local/assets")
        }
        // Puts /assets/icons_local.txt on the unit test class path, where the APK has it on a phone.
        getByName("test").resources.directories.add("local")
    }
}
kotlin { jvmToolchain(21) }
dependencies {
    api(project(":core"))
    // Draws an SVG file into a picture; needs no network.
    implementation("com.caverock:androidsvg-aar:1.4")
    testImplementation("junit:junit:4.13.2")
}
