// Vendored from https://github.com/mik3y/usb-serial-for-android (MIT, see LICENSE.txt),
// commit 18be5076eac9609e05fc6f8eb8364c4c97a34695.
plugins {
    id("com.android.library")
}

android {
    namespace = "com.hoho.android.usbserial"
    compileSdk = 35

    defaultConfig {
        minSdk = 21
        consumerProguardFiles("proguard-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.9.1")
}
