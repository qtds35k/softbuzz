plugins {
    id("com.android.application")
}

android {
    namespace = "com.qtds35k.softbuzz"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.qtds35k.softbuzz"
        minSdk = 36
        targetSdk = 36
        versionCode = 6
        versionName = "2.4"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
}

// No dependencies on purpose: the whole app is the three files under src/main.
