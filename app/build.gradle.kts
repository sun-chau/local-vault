import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.localvault.app"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.localvault.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "1.6.2.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePropsFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties().apply {
        if (keystorePropsFile.exists()) {
            FileInputStream(keystorePropsFile).use { load(it) }
        }
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

// Permanent Windows safeguard: clear DOS ReadOnly flag inherited from Downloads before Gradle cleans task outputs.
if (System.getProperty("os.name").lowercase().contains("win")) {
    val buildDirFile = layout.buildDirectory.asFile.get()
    val clearReadOnlyTask = tasks.register("clearWindowsReadOnlyBuildDirs") {
        outputs.upToDateWhen { false }
        doLast {
            val targets = listOf(
                File(buildDirFile, "generated"),
                File(buildDirFile, "intermediates"),
                File(buildDirFile, "kotlin"),
                File(buildDirFile, "outputs"),
                File(buildDirFile, "test-results"),
            )
            targets.filter { it.exists() }.forEach { root ->
                Files.walk(root.toPath()).use { stream ->
                    stream.forEach { path ->
                        runCatching {
                            Files.setAttribute(path, "dos:readonly", false)
                        }
                    }
                }
            }
        }
    }
    tasks.configureEach {
        if (name == "dexBuilderDebug" ||
            name == "dexBuilderRelease" ||
            name == "compileDebugKotlin" ||
            name == "compileReleaseKotlin" ||
            name == "testDebugUnitTest" ||
            name == "testReleaseUnitTest" ||
            name == "generateDebugBuildConfig" ||
            name == "generateReleaseBuildConfig" ||
            name == "packageDebug" ||
            name == "packageRelease"
        ) {
            dependsOn(clearReadOnlyTask)
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)

    implementation(libs.androidx.biometric)
    implementation(libs.androidx.security.crypto)

    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
