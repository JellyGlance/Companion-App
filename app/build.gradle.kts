import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "dev.nerdytech.jellyglance"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.nerdytech.jellyglance.companion"
        minSdk = 26
        targetSdk = 35
        // GitHub repo whose releases the in-app updater checks.
        // -PupdateTest=true lets a debug build exercise the full update flow (testing only).
        buildConfigField("boolean", "UPDATE_TEST", "${project.findProperty("updateTest") == "true"}")
        buildConfigField("String", "UPDATE_REPO", "\"${project.findProperty("updateRepo") ?: "JellyGlance/Companion-App"}\"")
        versionCode = 36
        versionName = "1.0.10"
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            resValue("string", "package_name", "dev.nerdytech.jellyglance.companion")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystoreProps.isNotEmpty()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            resValue("string", "package_name", "dev.nerdytech.jellyglance.companion.debug")
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Lists the app's languages in Android 13+ Settings > Apps > JellyGlance > Language.
    androidResources { generateLocaleConfig = true }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

// Lock resolved versions in app/gradle.lockfile, so the security scans (Trivy, OSV) see every
// Android dependency and Renovate updates them deliberately. Refresh with:
//   ./gradlew :app:dependencies --write-locks
dependencyLocking { lockAllConfigurations() }

// AGP's on-device test runner (UTP) brings old Netty, Guava, protobuf and commons-io with known
// CVEs. It only runs on the build machine and never ships in the APK, but keep it patched so
// the security scans stay meaningful. Remove once AGP ships these versions itself.
configurations.matching { it.name.startsWith("_internal-unified-test-platform") }.configureEach {
    resolutionStrategy.eachDependency {
        when {
            requested.group == "io.netty" && requested.version.orEmpty().startsWith("4.1.") -> useVersion("4.1.137.Final")
            requested.group == "com.google.guava" && requested.name == "guava" -> useVersion("33.7.2-jre")
            requested.group == "com.google.protobuf" && requested.name.startsWith("protobuf-java") -> useVersion("3.25.5")
            requested.group == "commons-io" && requested.name == "commons-io" -> useVersion("2.14.0")
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.biometric:biometric:1.4.0")
    // Live session updates from JellyGlance's Socket.IO server (same feed the web dashboard uses).
    implementation("io.socket:socket.io-client:2.1.1") {
        exclude(group = "org.json", module = "json")
    }
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("com.google.zxing:core:3.5.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260719")
}
