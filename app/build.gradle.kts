import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.serialization)
    id("netlens.android.application")
    id("netlens.android.compose")
    id("netlens.android.screenshot")
    id("netlens.android.robolectric")
    id("netlens.hilt")
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.ventouxlabs.netlens"
    // The app module strips the merged native libraries, including core:iperf's. Use the same NDK as
    // core:iperf, so a build host with only that one (F-Droid) strips them exactly as CI does.
    ndkVersion = property("netlens.ndkVersion").toString()

    defaultConfig {
        applicationId = "com.ventouxlabs.netlens"
        versionCode = property("netlens.versionCode").toString().toInt()
        versionName = property("netlens.versionName").toString()
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("foss") { dimension = "distribution" }
        create("gplay") { dimension = "distribution" }
    }

    signingConfigs {
        create("release") {
            // Per-field fallback: prefer local.properties when a key is present and
            // non-blank, otherwise fall through to the corresponding RELEASE_* env
            // var. Avoids the trap where local.properties exists with only sdk.dir
            // and silently shadows valid env vars, producing an unsigned APK.
            val localProps = rootProject.file("local.properties")
                .takeIf { it.exists() }
                ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

            fun pick(propKey: String, envKey: String): String? =
                localProps?.getProperty(propKey)?.takeIf { it.isNotBlank() }
                    ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

            pick("release.storeFile", "RELEASE_STORE_FILE")?.let { storeFile = file(it) }
            storePassword = pick("release.storePassword", "RELEASE_STORE_PASSWORD")
            keyAlias = pick("release.keyAlias", "RELEASE_KEY_ALIAS")
            keyPassword = pick("release.keyPassword", "RELEASE_KEY_PASSWORD")
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.kotlin_module",
                "META-INF/LICENSE.md",
                "META-INF/LICENSE-notice.md",
                // dnsjava ships JDK name-service SPI descriptors that have no effect
                // on Android (InetAddress uses Bionic, not java.net.spi). Stripping
                // them removes dead bytes and silences R8 missing-service warnings.
                "META-INF/services/java.net.spi.InetAddressResolverProvider",
                "META-INF/services/sun.net.spi.nameservice.NameServiceDescriptor",
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    dependenciesInfo {
        // F-Droid's `check apk` rejects any binary carrying Google's "Dependency
        // metadata" signing block (a Play-encrypted dependency list AGP adds by
        // default), so it must be off for the APK or reproducible-build publishing
        // fails. Kept on for the bundle: only Play consumes the AAB, and the block
        // feeds Play Console's SDK insights.
        includeInApk = false
        includeInBundle = true
    }

    buildTypes {
        debug {
            // Debug installs alongside a release build instead of replacing it. Without this
            // both share `com.ventouxlabs.netlens`, and a debug-signed APK cannot replace a
            // release-signed one (INSTALL_FAILED_UPDATE_INCOMPATIBLE) — so testing a debug
            // build on a phone carrying a real install meant uninstalling first, which wipes
            // the Room database. That cost a populated device inventory on 2026-08-05.
            //
            // Safe against the places the package name is used: WidgetRefresh resolves
            // receivers via ComponentName(context, …) and NewDeviceNotifier via
            // context.packageName, both of which follow the suffix automatically. The
            // baseline profile generator hardcodes the unsuffixed id but targets the
            // non-minified *release* variant, so it is unaffected.
            //
            // Known consequence: both apps claim the `netlens://` scheme, so a deep link
            // opened while both are installed shows a chooser. Dev-only, and worth it.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isDebuggable = false
            isJniDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // findByName, not getByName: F-Droid's reproducible-build tooling strips the
            // entire signingConfigs block before building from source, so "release" may
            // not exist at all (not just be unconfigured) on that build path.
            val releaseSigning = signingConfigs.findByName("release")
            if (releaseSigning?.storeFile != null) {
                signingConfig = releaseSigning
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()

    // Mirrors AndroidLibraryConventionPlugin — :app configures its own Test tasks, so it does
    // not inherit that block. Without it Gradle prints only the failing test's name, which is
    // what made a rare :feature:devices flake undiagnosable from CI output alone.
    testLogging {
        events(org.gradle.api.tasks.testing.logging.TestLogEvent.FAILED)
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showExceptions = true
        showCauses = true
        showStackTraces = true
    }

    // Mirrors AndroidLibraryConventionPlugin — see its comment for why: bound each fork's
    // heap, but do not raise maxParallelForks above Gradle's own default of 1 per task, or
    // total concurrent-fork counts across ~20+ modules multiply instead of shrinking.
    minHeapSize = "256m"
    maxHeapSize = "1536m"
}

baselineProfile {
    // Land the generated profile in src/main/generated/baselineProfiles/ so BOTH
    // flavors consume it. Generation runs against foss only (the :baselineprofile
    // module pins the flavor via missingDimensionStrategy) — the flavors differ
    // only in billing code, so the foss-derived profile covers gplay's hot paths.
    mergeIntoMain = true
}

dependencies {
    // Feature modules
    implementation(project(":feature:ipinfo"))
    implementation(project(":feature:lanscan"))
    implementation(project(":feature:devices"))
    implementation(project(":feature:portscan"))
    implementation(project(":feature:dns"))
    implementation(project(":feature:ping"))
    implementation(project(":feature:traceroute"))
    implementation(project(":feature:wol"))
    implementation(project(":feature:tls"))
    implementation(project(":feature:whois"))
    implementation(project(":feature:httptester"))
    implementation(project(":feature:mdns"))
    implementation(project(":feature:netlog"))
    implementation(project(":feature:monitor"))
    implementation(project(":feature:history"))
    implementation(project(":feature:widgetsettings"))
    implementation(project(":feature:posture"))
    implementation(project(":feature:ipcalc"))
    implementation(project(":feature:speedtest"))
    implementation(project(":feature:lanthroughput"))
    implementation(project(":feature:wifi"))
    implementation(project(":feature:dnsleak"))
    implementation(project(":feature:wifiaudit"))
    implementation(project(":feature:celltower"))
    implementation(project(":feature:vpnstatus"))
    implementation(project(":feature:diagnosis"))

    // Baseline Profile: consume the generated profile and honor it at runtime.
    baselineProfile(project(":baselineprofile"))
    implementation(libs.profileinstaller)

    // Widget
    implementation(project(":widget"))

    // Core modules
    implementation(project(":core:network"))
    implementation(libs.work.runtime)
    implementation(project(":core:data"))
    implementation(project(":core:oui"))
    implementation(project(":core:billing"))
    implementation(project(":core:ui"))

    // Billing (gplay only)
    "gplayImplementation"(libs.billing)
    "gplayImplementation"(libs.security.crypto)

    // Test
    testImplementation(libs.junit5.api)
    testRuntimeOnly(libs.junit5.engine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.datastore.preferences)
    testImplementation(libs.room.runtime)
    testImplementation(libs.org.json)
    testImplementation(project(":core:data-testing"))
    testImplementation(project(":core:network-testing"))
    // Compose UI tests live in src/testDebug: the test activity is only in the debug manifest.
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)

    // AndroidX / Compose
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.compose.material.icons)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.hilt.navigation.compose)
}

// API 37 can store @string references as literal package names in manifest shortcut intents.
// Write the installed application ID into the XML before AAPT compiles it.
abstract class GenerateLauncherShortcuts : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val template: RegularFileProperty
    @get:Input abstract val packageName: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val target = outputDir.file("xml/shortcuts.xml").get().asFile
        target.parentFile.mkdirs()
        target.writeText(template.get().asFile.readText().replace("__APPLICATION_ID__", packageName.get()))
    }
}

androidComponents.onVariants { variant ->
    val taskName = "generate" + variant.name.replaceFirstChar { it.uppercase() } + "LauncherShortcuts"
    val shortcuts = tasks.register<GenerateLauncherShortcuts>(taskName) {
        template.set(layout.projectDirectory.file("src/main/shortcuts/shortcuts.xml"))
        packageName.set(variant.applicationId)
    }
    variant.sources.res?.addGeneratedSourceDirectory(shortcuts, GenerateLauncherShortcuts::outputDir)
}
