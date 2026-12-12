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

rootProject.name = "YADU"

include(
    ":app",
    ":core",
    ":voice",
    ":wakeword",
    ":speech",
    ":intelligence",
    ":memory",
    ":automation",
    ":devicecontrol",
    ":whatsapp",
    ":calling",
    ":online",
    ":customization",
    ":ui"
)
