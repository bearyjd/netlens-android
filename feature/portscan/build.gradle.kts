plugins {
    alias(libs.plugins.kotlin.serialization)
    id("netlens.android.feature")
    id("netlens.android.screenshot")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.portscan"
}

dependencies {
    implementation(project(":core:scan"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)

    testImplementation(project(":core:scan-testing"))
    testImplementation(project(":core:network-testing"))
}
