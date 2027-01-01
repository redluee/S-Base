plugins {
    id("sbase.library")
    alias(libs.plugins.ksp)
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    api(libs.compose.foundation)
    api(libs.compose.material3)
    api(libs.core.ktx)
    api(libs.activity.compose)
    api(libs.lifecycle.runtime.compose)
    api(libs.lifecycle.viewmodel.compose)
    api(libs.navigation.compose)
    api(libs.coroutines)
    api(libs.serialization.json)
    api(libs.okhttp)
    api(libs.coil)
    api(libs.lucide)
    api(libs.reorderable)
    implementation(libs.coil.okhttp)
    implementation(libs.work.runtime)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    testImplementation(project(":testkit"))
}
