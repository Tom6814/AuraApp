pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "AuraApp"

include(":app")
include(":core:domain")
include(":core:provider-aura")
include(":core:provider-local")
include(":core:plugin-api")
include(":core:kernel")
