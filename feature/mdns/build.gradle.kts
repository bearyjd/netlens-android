plugins {
    alias(libs.plugins.kotlin.serialization)
    id("netlens.android.feature")
    id("netlens.android.robolectric")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.mdns"
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":core:network-testing"))
    // Compose UI tests live in src/testDebug: the test activity is only in the debug manifest.
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
