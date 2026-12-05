plugins {
    alias(libs.plugins.kotlin.serialization)
    id("netlens.android.feature")
    id("netlens.android.screenshot")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.traceroute"
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(project(":core:network-testing"))
    testImplementation(libs.datastore.preferences)
}
