buildscript {
    extra.apply {
        set("minSdkVersion", 24)
        set("compileSdkVersion", 37)
        set("targetSdkVersion", 35)
        set("buildToolsVersion", "37.0.0")
        set("ndkVersion", "28.2.13676358")
        set("kotlinVersion", libs.versions.kotlin.get())
    }
    dependencies {
        classpath("com.facebook.react:react-native-gradle-plugin")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}

// Nested projects (:core:*) inherit these from their parent, and React Native's
// plugin can only overwrite properties a project declares itself.
subprojects {
    extra["newArchEnabled"] = "true"
    extra["react.newArchEnabled"] = "true"
}

apply(plugin = "com.facebook.react.rootproject")
