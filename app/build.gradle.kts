
import java.io.File
import java.net.URL
import java.net.URLConnection
import java.security.MessageDigest
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.syna.voicelab"
    compileSdk = 36
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.syna.voicelab"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"

        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            // MNN 3.6.1 prebuilt runtime and the custom JNI backend target ARM64.
            abiFilters += listOf("arm64-v8a")
        }

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/AL2.0",
                "/META-INF/LGPL2.1"
            )
        }
        jniLibs {
            // The verified MNN prebuilt archive ships libc++_shared.so; the
            // CMake build also references the NDK STL. Keep one copy per ABI.
            pickFirsts += setOf("**/libc++_shared.so")
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(files("libs/sherpa-onnx-2.0.4.aar"))

    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Official sherpa-onnx Android AAR download.
// Runtime dependency only; voice model weights are separate.

val sherpaAar = layout.projectDirectory
    .file("libs/sherpa-onnx-2.0.4.aar")
    .asFile

val downloadSherpaAar by tasks.registering {
    outputs.file(sherpaAar)

    doLast {
        val expectedSha256 =
            "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc"

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")

            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)

                while (true) {
                    val count = input.read(buffer)

                    if (count < 0) break

                    digest.update(buffer, 0, count)
                }
            }

            return digest.digest().joinToString("") { byte ->
                "%02x".format(byte.toInt() and 0xff)
            }
        }

        if (sherpaAar.isFile) {
            check(sha256(sherpaAar) == expectedSha256) {
                "Existing sherpa-onnx AAR failed SHA-256 verification. " +
                    "Delete app/libs/sherpa-onnx-2.0.4.aar and rebuild."
            }
        } else {
            sherpaAar.parentFile.mkdirs()

            val temporary = File(
                sherpaAar.parentFile,
                sherpaAar.name + ".part"
            )

            try {
                val connection: URLConnection = URL(
                    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar"
                ).openConnection()

                connection.connectTimeout = 20_000
                connection.readTimeout = 120_000

                connection.getInputStream().use { input ->
                    temporary.outputStream().buffered().use { output ->
                        input.copyTo(output)
                    }
                }

                check(sha256(temporary) == expectedSha256) {
                    "Downloaded sherpa-onnx AAR failed SHA-256 verification."
                }

                check(temporary.renameTo(sherpaAar)) {
                    "Could not move the verified sherpa-onnx AAR into app/libs."
                }
            } finally {
                temporary.delete()
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadSherpaAar)
}

// Official MNN 3.6.1 Android prebuilt runtime (ARM64 CPU).
// The archive contains only shared libraries; MNN headers and LICENSE are
// pinned in app/src/main/cpp/mnn. The downloaded libraries are not committed.
val mnnArchiveName = "mnn_3.6.1_android_armv7_armv8_cpu_opencl_vulkan.zip"
val mnnArchiveSha256 = "46dc7e86d45b8d4e957db81d2603e0b7f6c9ce9b84092ffdcee1b843cbfc9d71"
val mnnArchiveRoot = "mnn_3.6.1_android_armv7_armv8_cpu_opencl_vulkan/arm64-v8a"
val mnnLibSha256 = mapOf(
    "libMNN.so" to "c91fb9e65ef45477406583cf374978c61713318893f6af473aecdafed4c17f60",
    "libMNN_Express.so" to "9ca5408083d241b4aa63f69194d845615b3fc5ed83bd47fce90c820b22093b69",
    "libc++_shared.so" to "f9992c4ba6b7c5a716e3a202fceb1ce029d6a2b0605838ac6b3219f489dd7970",
)
val mnnJniDir = layout.projectDirectory.dir("src/main/jniLibs/arm64-v8a")
val mnnArchiveFile = layout.buildDirectory.file("downloads/$mnnArchiveName")

fun fileSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

val downloadMnnLibs by tasks.registering {
    description = "Download and verify pinned MNN 3.6.1 ARM64 libraries for DhVaani."
    outputs.files(mnnLibSha256.keys.map { File(mnnJniDir.asFile, it) })

    doLast {
        val destination = mnnJniDir.asFile.apply { mkdirs() }
        fun libsValid(): Boolean = mnnLibSha256.all { (name, expected) ->
            val file = File(destination, name)
            file.isFile && fileSha256(file) == expected
        }
        if (libsValid()) return@doLast

        val archive = mnnArchiveFile.get().asFile
        val override = System.getenv("SYNA_MNN_ARCHIVE")
        if (!archive.isFile || fileSha256(archive) != mnnArchiveSha256) {
            archive.parentFile.mkdirs()
            val part = File(archive.parentFile, archive.name + ".part")
            try {
                if (!override.isNullOrBlank()) {
                    val source = File(override)
                    check(source.isFile) { "SYNA_MNN_ARCHIVE does not point to a file: $override" }
                    source.copyTo(part, overwrite = true)
                } else {
                    val connection: URLConnection = URL(
                        "https://github.com/alibaba/MNN/releases/download/3.6.1/$mnnArchiveName"
                    ).openConnection()
                    connection.connectTimeout = 30_000
                    connection.readTimeout = 180_000
                    connection.getInputStream().use { input ->
                        part.outputStream().buffered().use { output -> input.copyTo(output) }
                    }
                }
                check(fileSha256(part) == mnnArchiveSha256) {
                    "Downloaded MNN 3.6.1 archive failed SHA-256 verification. Delete ${archive.absolutePath} and rebuild."
                }
                check(part.renameTo(archive)) { "Could not move the verified MNN archive into place." }
            } finally {
                part.delete()
            }
        }

        check(fileSha256(archive) == mnnArchiveSha256) {
            "MNN archive failed SHA-256 verification."
        }
        ZipFile(archive).use { zip ->
            mnnLibSha256.forEach { (name, expected) ->
                val entry = zip.getEntry("$mnnArchiveRoot/$name")
                    ?: error("MNN archive is missing $mnnArchiveRoot/$name")
                val target = File(destination, name)
                zip.getInputStream(entry).use { input ->
                    target.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                check(fileSha256(target) == expected) {
                    "Extracted MNN library $name failed SHA-256 verification."
                }
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadMnnLibs)
}

tasks.matching { it.name.startsWith("configureCMake") }.configureEach {
    dependsOn(downloadMnnLibs)
}
