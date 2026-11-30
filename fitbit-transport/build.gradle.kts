import java.security.MessageDigest
import java.util.HexFormat
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.fitbitdrinkingapp.transport"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        minSdk = 34
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

val fitbitAirArchive = configurations.create("fitbitAirArchive") {
    isCanBeConsumed = false
    isTransitive = false
}

dependencies {
    add(fitbitAirArchive.name, "dev.airpulse:fitbit_air:0.4.0@tar.gz")
    implementation(libs.androidx.core.ktx)
    implementation(libs.rxjava)
    implementation(libs.rxandroid)
    implementation(libs.okhttp)
    implementation(libs.timber)
}

androidComponents.onVariants { variant ->
    val variantName = variant.name.replaceFirstChar { it.uppercaseChar() }
    val unpack = tasks.register<UnpackFitbitAir>("unpack${variantName}FitbitAir") {
        archiveFiles.from(fitbitAirArchive)
    }
    variant.sources.kotlin?.addGeneratedSourceDirectory(unpack, UnpackFitbitAir::kotlinSources)
    variant.sources.jniLibs?.addGeneratedSourceDirectory(unpack, UnpackFitbitAir::nativeLibraries)
    variant.sources.assets?.addGeneratedSourceDirectory(unpack, UnpackFitbitAir::licenseAssets)
}

@CacheableTask
abstract class UnpackFitbitAir : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val archiveFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val kotlinSources: DirectoryProperty

    @get:OutputDirectory
    abstract val nativeLibraries: DirectoryProperty

    @get:OutputDirectory
    abstract val licenseAssets: DirectoryProperty

    @get:Inject
    abstract val archives: ArchiveOperations

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun unpack() {
        val archive = archiveFiles.singleFile
        val hash = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
        )
        check(hash == "234110a781e310b64776c359e99c09695091bd6d4a3d2ae72b691bfbfdd9b87d") {
            "The Fitbit Air transport archive did not match the pinned release."
        }
        val contents = archives.tarTree(archives.gzip(archive))
        files.sync {
            from(contents) {
                include("android/src/main/kotlin/**/*.kt")
                eachFile { path = path.removePrefix("android/src/main/kotlin/") }
                includeEmptyDirs = false
            }
            into(kotlinSources)
        }
        files.sync {
            from(contents) {
                include("android/src/main/jniLibs/**/libgg.so", "android/src/main/jniLibs/**/libxp.so")
                eachFile { path = path.removePrefix("android/src/main/jniLibs/") }
                includeEmptyDirs = false
            }
            into(nativeLibraries)
        }
        files.sync {
            from(contents) {
                include("LICENSE", "LICENSE-APACHE-2.0", "THIRD_PARTY_NOTICES.md", "third_party/**")
                into("licenses/fitbit-air")
            }
            into(licenseAssets)
        }
    }
}
