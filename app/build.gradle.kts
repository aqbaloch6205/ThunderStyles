plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.thunder.styles"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.thunder.styles"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            // debug-signed so CI always gives an installable APK; re-sign with the ROM platform key for /system_ext/priv-app
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
}
