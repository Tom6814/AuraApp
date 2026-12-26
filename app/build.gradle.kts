plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.aura"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.aura"
        minSdk = 26
        targetSdk = 35
        versionCode = 18
        versionName = "0.13.2-alpha.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("com.dylibso.chicory:runtime:1.3.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation(project(":core:domain"))
    implementation(project(":core:provider-aura"))
    implementation(project(":core:provider-local"))
    implementation(project(":core:plugin-api"))
    implementation(project(":core:kernel"))
    implementation("org.mozilla:rhino:1.7.15")
    implementation("wang.harlon.quickjs:wrapper-android:3.2.0")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.okhttp)

    debugImplementation(libs.androidx.compose.ui.tooling)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
