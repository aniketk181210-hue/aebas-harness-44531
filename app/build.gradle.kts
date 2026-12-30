plugins { id("com.android.application") }
android {
    namespace = "com.aebas.harness"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aebas.harness"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += "arm64-v8a" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    implementation("com.google.android.gms:play-services-location:21.0.1")
}
