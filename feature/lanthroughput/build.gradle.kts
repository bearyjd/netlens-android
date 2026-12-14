plugins {
    id("netlens.android.feature")
    id("netlens.android.screenshot")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.lanthroughput"
}

dependencies {
    implementation(project(":core:iperf"))
    implementation(project(":core:data"))
    implementation(libs.core.ktx)
    implementation(libs.compose.material.icons)
}
