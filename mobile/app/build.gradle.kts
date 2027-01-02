import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Signing: a properties file (SBASE_KEYSTORE_PROPERTIES, default mobile/keystore.properties). Without it the debug key.
val signingFile = file(System.getenv("SBASE_KEYSTORE_PROPERTIES") ?: rootProject.file("keystore.properties").path)
val signingProps = Properties().apply { if (signingFile.isFile) signingFile.inputStream().use { load(it) } }
val storePath: String? = signingProps.getProperty("storeFile")

android {
    namespace = "nl.sbase.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "nl.sbase.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 3
        versionName = "1.2.0"
    }
    signingConfigs {
        if (storePath != null) create("release") {
            storeFile = signingFile.parentFile.resolve(storePath)
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (storePath != null) "release" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    androidResources { localeFilters += "nl" }
    packaging { resources.excludes += setOf("META-INF/*.version", "META-INF/LICENSE*", "DebugProbesKt.bin") }
    testOptions { unitTests.isIncludeAndroidResources = true }
    lint {
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    rootProject.subprojects.filter { it.path.startsWith(":feature:") }.forEach { implementation(it) }
    implementation(libs.core.splashscreen)
    implementation(libs.profileinstaller)
    implementation(libs.work.runtime)
    implementation(libs.glance)
    implementation(libs.biometric)
    implementation(libs.coil.okhttp)
    testImplementation(project(":testkit"))
    testImplementation(libs.org.json)
}

// Pictures of the screens, as the plugin of Roborazzi arranges it for the other modules.
tasks.withType<Test>().configureEach {
    // `-Plook=light -Paccent=#ff6b5e` runs the screens in another look.
    for (name in listOf("look", "accent")) providers.gradleProperty(name).orNull?.let { systemProperty("sbase.$name", it) }
    systemProperty("roborazzi.test.record", providers.gradleProperty("roborazzi.test.record").getOrElse("false"))
}
