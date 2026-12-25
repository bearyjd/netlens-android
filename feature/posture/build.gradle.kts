plugins {
    id("netlens.android.feature")
    id("netlens.android.robolectric")
}

android {
    namespace = "com.ventouxlabs.netlens.feature.posture"
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(libs.compose.material.icons)

    testImplementation(libs.datastore.preferences)
    testImplementation(libs.junit5.api)
    testRuntimeOnly(libs.junit5.engine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(project(":core:data-testing"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
