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
        exclusiveContent {
            forRepository {
                maven { url = uri("https://www.jitpack.io") }
            }
            filter {
                includeGroup("com.github.aptabase")
            }
        }
    }
}

rootProject.name = "Viagara Launcher"
include(":app")
