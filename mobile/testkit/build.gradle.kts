plugins { id("sbase.library") }

dependencies {
    api(project(":core"))
    api(libs.junit)
    api(libs.mockwebserver)
    api(libs.robolectric)
    api(libs.compose.ui.test)
    api(libs.roborazzi)
    api(libs.roborazzi.compose)
    api(libs.room.runtime)
    api(libs.coroutines.test)
}
