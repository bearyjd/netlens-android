import com.android.build.api.variant.LibraryAndroidComponentsExtension
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject

plugins {
    id("netlens.android.library")
    id("netlens.android.robolectric")
}

// ESnet iperf, fetched at build time from the pinned release and verified by SHA-256, or taken from a
// local tree with -Piperf.srcDir (see below). No third-party source is checked in. The NDK is pinned so
// builds are comparable; ABIs are limited to the 64-bit ones the feasibility spike verified.
val iperfVersion = "3.22.1"
val iperfSha256 = "de018b5252e2a7068c89fac8b35a295d83334f2b7814aa9532a2a8107b04a4a9"
val iperfUrl = "https://downloads.es.net/pub/iperf/iperf-$iperfVersion.tar.gz"
val iperfWorkDir = layout.buildDirectory.dir("iperf-source")
// -Piperf.srcDir=<source tree> takes the source from a local checkout (an F-Droid srclib) instead of
// downloading it. Whoever supplies the tree pins its revision; the SHA-256 above covers only the download.
val iperfSrcDir = providers.gradleProperty("iperf.srcDir").map { rootProject.file(it) }
// Left behind by ./configure in a local tree. Quoted includes in src/ would pick these host-generated
// headers over NetLens's own, so they are never copied.
val iperfGeneratedHeaders = listOf("src/iperf_config.h", "src/version.h")

abstract class FetchIperfSource @Inject constructor(
    private val fs: FileSystemOperations,
    private val archives: ArchiveOperations,
) : DefaultTask() {
    @get:Input abstract val version: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sourceExcludes: ListProperty<String>
    @get:Internal abstract val localSourceDir: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val localSources: ConfigurableFileCollection
    @get:OutputDirectory abstract val workDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        fun digest(file: File): String =
            MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

        val work = workDir.get().asFile
        val archive = work.resolve("iperf-${version.get()}.tar.gz")
        val extracted = work.resolve("iperf-${version.get()}")
        work.mkdirs()
        fs.delete { delete(extracted) }
        if (localSourceDir.isPresent) {
            val source = localSourceDir.get().asFile
            val configure = source.resolve("configure.ac")
            check(configure.isFile && configure.readText().contains("[${version.get()}]")) {
                "iperf.srcDir must hold the iperf ${version.get()} source: $source"
            }
            fs.copy {
                from(source) { exclude(sourceExcludes.get()) }
                into(extracted)
            }
        } else {
            if (!archive.exists() || digest(archive) != sha256.get()) {
                URI(url.get()).toURL().openStream().use { input -> archive.outputStream().use { input.copyTo(it) } }
            }
            val actual = digest(archive)
            check(actual == sha256.get()) { "iperf ${version.get()} archive digest mismatch: expected ${sha256.get()}, got $actual" }
            fs.copy {
                from(archives.tarTree(archives.gzip(archive)))
                into(work)
            }
        }
        check(extracted.resolve("src/iperf_api.c").exists()) { "iperf source layout changed" }
    }
}

val fetchIperfSource by tasks.registering(FetchIperfSource::class) {
    version.set(iperfVersion)
    sha256.set(iperfSha256)
    url.set(iperfUrl)
    sourceExcludes.set(listOf(".git", ".git/**") + iperfGeneratedHeaders)
    workDir.set(iperfWorkDir)
    if (iperfSrcDir.isPresent) {
        localSourceDir.fileProvider(iperfSrcDir)
        localSources.from(iperfSrcDir.map { fileTree(it) { exclude(listOf(".git/**") + iperfGeneratedHeaders) } })
    }
}

// iperf's BSD-style licenses require its notices to ship with the binary. This writes one asset from the
// same source tree that gets compiled: the upstream LICENSE verbatim, plus two notices the upstream LICENSE
// does not carry: the license header of dscp.c and the NetBSD notice inside iperf_util.c. It fails the build
// if an expected notice is missing, so an upstream change cannot silently drop one.
// docs/iperf-license-audit.md records the per-file audit; redo it when iperfVersion changes.
abstract class GenerateIperfNotices : DefaultTask() {
    @get:InputDirectory abstract val sourceDir: DirectoryProperty
    @get:Input abstract val version: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val root = sourceDir.get().asFile
        val license = root.resolve("LICENSE").readText()
        val dscp = root.resolve("src/dscp.c").readText().substringBefore("#include").trim()
        // The NetBSD getline() fallback is preprocessed out while iperf_config.h defines HAVE_GETLINE. Its
        // notice ships anyway, so a regenerated config cannot compile the code in without it.
        val netbsd = Regex("""/\*-\s*\* Copyright \(c\) [^\n]*The NetBSD Foundation.*?\*/""", RegexOption.DOT_MATCHES_ALL)
            .find(root.resolve("src/iperf_util.c").readText())?.value.orEmpty()
        val licenseMarkers = listOf(
            "Lawrence Berkeley National Laboratory", "Dave Gamble", "Russ Cox", "Lucent Technologies",
            "Eric Jackson", "The Regents of the University of California", "University of Illinois",
        )
        licenseMarkers.forEach { check(license.contains(it)) { "iperf LICENSE no longer mentions '$it'; audit the notices" } }
        check(dscp.contains("Markus Friedl") && dscp.contains("Damien Miller")) { "dscp.c header changed; audit the notices" }
        check(netbsd.contains("Christos Zoulas") && netbsd.contains("Redistributions in binary form")) {
            "iperf_util.c NetBSD notice changed; audit the notices"
        }

        val out = outputDir.get().asFile.also { it.mkdirs() }
        out.resolve("open_source_notices_iperf.txt").writeText(
            buildString {
                appendLine("iperf ${version.get()} (ESnet), https://github.com/esnet/iperf")
                appendLine("Used by LAN Throughput. NetLens adds a socket hook to net.c and net.h and a JNI bridge.")
                appendLine()
                appendLine("==== LICENSE (verbatim from the iperf ${version.get()} source) ====")
                appendLine()
                appendLine(license.trim())
                appendLine()
                appendLine("==== src/dscp.c (verbatim header; not covered by the LICENSE file above) ====")
                appendLine()
                appendLine(dscp)
                appendLine()
                appendLine("==== src/iperf_util.c (verbatim NetBSD notice; not covered by the LICENSE file above) ====")
                appendLine()
                appendLine(netbsd)
            },
        )
    }
}

val generateIperfNotices by tasks.registering(GenerateIperfNotices::class) {
    sourceDir.set(fetchIperfSource.flatMap { it.workDir.dir("iperf-$iperfVersion") })
    version.set(iperfVersion)
    outputDir.set(layout.buildDirectory.dir("generated/iperf-notices"))
}

extensions.getByType<LibraryAndroidComponentsExtension>().onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(generateIperfNotices, GenerateIperfNotices::outputDir)
}

android {
    namespace = "com.ventouxlabs.netlens.core.iperf"
    ndkVersion = property("netlens.ndkVersion").toString()

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    // Instrumented tests are JUnit 4: AndroidJUnitRunner does not run JUnit 5.
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.runner)
}
