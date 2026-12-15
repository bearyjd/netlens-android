plugins {
    id("netlens.android.feature")
    id("netlens.android.screenshot")
    id("netlens.android.robolectric")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.monitor"
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.core.ktx)

    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.ktor.client.mock)
    // Shared SSRF-redirect probe; both modules used to hand-roll the same engine.
    testImplementation(project(":core:network-testing"))
}
