plugins {
    id("netlens.android.feature")
    id("netlens.android.screenshot")
    id("netlens.android.robolectric")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.lanthroughput"
}

dependencies {
    implementation(project(":core:iperf"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)

    testImplementation(project(":core:network-testing"))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
