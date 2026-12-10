plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
android {
    namespace = "com.example.myvpn"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.myvpn"; minSdk = 24; targetSdk = 35
        versionCode = run; versionName = "1.0.$run"
        buildConfigField("String", "REPO", "\"${System.getenv("GITHUB_REPOSITORY") ?: ""}\"")
    }
    buildFeatures { buildConfig = true }
    // Debug builds use Android's generated debug keystore. A release update must be
    // signed with the original private keystore, which is intentionally not bundled.
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(files("libs/libv2ray.aar"))
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.core:core:1.13.1")
    implementation("com.github.Dimezis:BlurView:version-2.0.6")
}
