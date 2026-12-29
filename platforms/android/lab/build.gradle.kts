plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

// Lab logic: measurements, statistics, device facts, report JSON. Screens stay in :app.
android {
    namespace = "io.github.bgaurav7.edgekernel.lab"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
}

dependencies {
    testImplementation(libs.junit)
    // The Android jar only stubs org.json in unit tests; this is the real one.
    testImplementation("org.json:json:20240303")
}
