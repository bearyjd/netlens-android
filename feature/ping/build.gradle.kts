plugins {
    id("netlens.android.feature")
    id("netlens.android.screenshot")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.ping"
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)
    testImplementation(libs.datastore.preferences)
    testImplementation(project(":core:network-testing"))
}
