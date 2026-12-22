plugins {
    id("netlens.android.feature")
    id("netlens.android.screenshot")
    id("netlens.android.robolectric")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.devices"
}

dependencies {
    implementation(project(":core:scan"))
    implementation(project(":core:data"))
    implementation(project(":core:network"))
    implementation(project(":core:oui"))
    implementation(libs.work.runtime)
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)
    testImplementation(libs.datastore.preferences)
    // Shared engine doubles. This module used to carry its own copies of FakeArpTableReader,
    // FakeOuiLookup and FakeSubnetScanner; they drifted weaker than :core:scan's originals.
    testImplementation(project(":core:scan-testing"))
    testImplementation(project(":core:data-testing"))
    testImplementation(project(":core:network-testing"))
    // Compose UI tests live in src/testDebug: the test activity is only in the debug manifest.
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
