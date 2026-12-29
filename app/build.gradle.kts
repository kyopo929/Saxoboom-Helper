plugins { id("com.android.application") }

android {
    namespace = "com.kyopo929.saxoboom"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.kyopo929.saxoboom"
        minSdk = 29
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
    }
    buildFeatures { buildConfig = true }
    // The signing key is locked with the SAXO_KEY_PASSWORD secret, so every version installs over the last one
    val pass = System.getenv("SAXO_KEY_PASSWORD") ?: ""
    signingConfigs {
        if (pass.isNotEmpty()) create("saxo") {
            storeFile = rootProject.file("signing/saxoboom.p12")
            storePassword = pass
            keyAlias = "saxoboom"
            keyPassword = pass
        }
    }
    buildTypes { release { if (pass.isNotEmpty()) signingConfig = signingConfigs.getByName("saxo") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
