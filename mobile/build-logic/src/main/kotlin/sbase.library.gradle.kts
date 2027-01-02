import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "nl.sbase." + project.name
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig { minSdk = 31 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
            "kotlinx.coroutines.FlowPreview",
        )
    }
}

val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
fun lib(name: String) = catalog.findLibrary(name).get()

dependencies {
    "testImplementation"(platform(lib("compose-bom")))
    for (name in listOf(
        "junit", "org-json", "mockwebserver", "coroutines-test", "robolectric", "compose-ui-test", "roborazzi",
        "roborazzi-compose",
    )) "testImplementation"(lib(name))
    "debugImplementation"(platform(lib("compose-bom")))
    "debugImplementation"(lib("compose-ui-test-manifest"))
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "1536m"
    systemProperty("robolectric.graphicsMode", "NATIVE")
    // `-Plook=light -Paccent=#ff6b5e` runs the screens in another look.
    for (name in listOf("look", "accent")) providers.gradleProperty(name).orNull?.let { systemProperty("sbase.$name", it) }
    System.getenv("SBASE_TEST_URL")?.let { environment("SBASE_TEST_URL", it) }
}
