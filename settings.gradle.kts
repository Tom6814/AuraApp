pluginManagement {
    includeBuild("node_modules/@react-native/gradle-plugin")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("com.facebook.react.settings")
}

extensions.configure<com.facebook.react.ReactSettingsExtension> {
    autolinkLibrariesFromCommand(workingDirectory = rootDir, lockFiles = files("package-lock.json", "react-native.config.js"))
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "AuraApp"

includeBuild("node_modules/@react-native/gradle-plugin")

include(":app")
include(":core:domain")
include(":core:provider-aura")
include(":core:provider-local")
include(":core:plugin-api")
include(":core:kernel")
