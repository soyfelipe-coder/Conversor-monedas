import java.util.Properties

plugins {
    id("com.android.application")
}

// Firma del release: los datos van en keystore.properties (no se versiona).
// Sin ese archivo, el release se firma con la clave de debug.
val firma = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { archivo ->
    Properties().apply { archivo.inputStream().use { load(it) } }
}

android {
    namespace = "ar.conversor.monedas"
    compileSdk = 36

    defaultConfig {
        applicationId = "ar.conversor.monedas"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (firma != null) {
            create("release") {
                storeFile = rootProject.file(firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (firma != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Sin metadatos de dependencias en el APK: no hay dependencias y pesa menos.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources {
            excludes += listOf("META-INF/*.version", "META-INF/*.kotlin_module", "kotlin/**", "DebugProbesKt.bin")
        }
    }
}

dependencies {
    // Solo para las pruebas: la app usa únicamente el framework de Android.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
    testImplementation("org.robolectric:robolectric:4.18.1") {
        // Las pruebas no dibujan ni usan SQLite: no hace falta el runtime nativo (pesa mucho).
        exclude(group = "org.robolectric", module = "nativeruntime-dist-compat")
    }
}
