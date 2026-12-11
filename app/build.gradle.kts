
import java.io.File
import java.net.URL
import java.net.URLConnection
import java.security.MessageDigest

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
