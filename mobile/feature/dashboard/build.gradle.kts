plugins { id("sbase.feature") }

dependencies {
    implementation(project(":feature:todo"))
    implementation(project(":feature:workout"))
}
