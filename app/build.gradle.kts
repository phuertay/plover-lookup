plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.chaquo.python")
}

android {
    namespace = "com.phuertay.ploverlookup"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    val workflowRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()

    defaultConfig {
        applicationId = "com.phuertay.ploverlookup"
        minSdk = 26
        targetSdk = 35
        versionCode = workflowRun ?: 2
        versionName = if (workflowRun == null) "2.0" else "2.$workflowRun"
        ndk {
            // ponytail: phone is arm64; add x86_64 if an emulator build is needed
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        create("sideload") {
            storeFile = file("sideload.keystore")
            storePassword = "ploverlookup"
            keyAlias = "ploverlookup"
            keyPassword = "ploverlookup"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("sideload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.all {
            it.testLogging {
                events("passed", "failed", "skipped")
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

chaquopy {
    defaultConfig {
        // ponytail: 3.12 is on PATH here and on GitHub; dicts do not need 3.13
        version = "3.12"
        buildPython("python")
    }
}

dependencies {
    val compose_bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(compose_bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    implementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
