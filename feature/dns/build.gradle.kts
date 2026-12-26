plugins {
    alias(libs.plugins.kotlin.serialization)
    id("netlens.android.feature")
    id("netlens.android.screenshot")
    id("netlens.android.robolectric")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.dns"
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(libs.dnsjava)
    implementation(libs.kwik)
    implementation(libs.agent15)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)
    testImplementation(project(":core:network-testing"))
    testImplementation(libs.ktor.client.mock)
    // Makes certificates for the local DNS-over-TLS and DNS-over-QUIC test servers.
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.datastore.preferences)
    // Compose UI tests live in src/testDebug: the test activity is only in the debug manifest.
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
