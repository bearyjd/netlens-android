import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject

plugins {
    id("netlens.android.library")
}

// ESnet iperf, fetched at build time from the pinned release and verified by SHA-256. No third-party
// source is checked in. The NDK is pinned so builds are comparable; ABIs are limited to the 64-bit
// ones the feasibility spike verified.
val iperfVersion = "3.22.1"
val iperfSha256 = "de018b5252e2a7068c89fac8b35a295d83334f2b7814aa9532a2a8107b04a4a9"
val iperfUrl = "https://downloads.es.net/pub/iperf/iperf-$iperfVersion.tar.gz"
val iperfWorkDir = layout.buildDirectory.dir("iperf-source")

abstract class FetchIperfSource @Inject constructor(
    private val fs: FileSystemOperations,
    private val archives: ArchiveOperations,
) : DefaultTask() {
    @get:Input abstract val version: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val url: Property<String>
    @get:OutputDirectory abstract val workDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        fun digest(file: File): String =
            MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

        val work = workDir.get().asFile
        val archive = work.resolve("iperf-${version.get()}.tar.gz")
        val extracted = work.resolve("iperf-${version.get()}")
        work.mkdirs()
        if (!archive.exists() || digest(archive) != sha256.get()) {
            URI(url.get()).toURL().openStream().use { input -> archive.outputStream().use { input.copyTo(it) } }
        }
        val actual = digest(archive)
        check(actual == sha256.get()) { "iperf ${version.get()} archive digest mismatch: expected ${sha256.get()}, got $actual" }
        fs.delete { delete(extracted) }
        fs.copy {
            from(archives.tarTree(archives.gzip(archive)))
            into(work)
        }
        check(extracted.resolve("src/iperf_api.c").exists()) { "iperf archive layout changed" }
    }
}

val fetchIperfSource by tasks.registering(FetchIperfSource::class) {
    version.set(iperfVersion)
    sha256.set(iperfSha256)
    url.set(iperfUrl)
    workDir.set(iperfWorkDir)
}

android {
    namespace = "com.ventouxlabs.netlens.core.iperf"
    ndkVersion = "27.1.12297006"

    defaultConfig {
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                    "-DIPERF_VERSION=$iperfVersion",
                    "-DIPERF_SRC_DIR=${iperfWorkDir.get().dir("iperf-$iperfVersion").asFile.absolutePath}",
                )
            }
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }
}

tasks.configureEach {
    if (name.startsWith("configureCMake") || name.startsWith("buildCMake") || name.startsWith("generateJsonModel")) {
        dependsOn(fetchIperfSource)
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.3")
}
