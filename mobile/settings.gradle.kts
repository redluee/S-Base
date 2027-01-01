pluginManagement {
    includeBuild("build-logic")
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
rootProject.name = "sbase"
include(":app", ":core", ":testkit")
file("feature").listFiles()?.filter { it.resolve("build.gradle.kts").isFile }?.sorted()?.forEach {
    include(":feature:${it.name}")
}
