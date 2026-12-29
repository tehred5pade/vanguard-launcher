import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localSigningProps = Properties().apply {
    val f = File(System.getProperty("user.home"), ".android/vanguard-signing.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

fun signingProp(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localSigningProps.getProperty(name)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.vanguard.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vanguard.launcher"
        minSdk = 29
        targetSdk = 35
        versionCode = 12
        versionName = "0.2.3"

        buildConfigField("String", "GITHUB_OWNER", "\"tehred5pade\"")
        buildConfigField("String", "GITHUB_REPO", "\"vanguard-launcher\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "true")
        }
        create("fdroid") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "false")
        }
    }

    // Required by F-Droid: strip AGP's encrypted Google dependency signing metadata block
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        create("release") {
            val ksPath = signingProp("VANGUARD_KEYSTORE_PATH")
            val ksPass = signingProp("VANGUARD_KEYSTORE_PASSWORD")
            val keyAliasVal = signingProp("VANGUARD_KEY_ALIAS")
            val keyPassVal = signingProp("VANGUARD_KEY_PASSWORD")
            if (ksPath != null && ksPass != null && keyAliasVal != null && keyPassVal != null && File(ksPath).isFile) {
                storeFile = File(ksPath)
                storePassword = ksPass
                keyAlias = keyAliasVal
                keyPassword = keyPassVal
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
            val releaseConfig = signingConfigs.findByName("release")
            if (releaseConfig?.storeFile != null) {
                signingConfig = releaseConfig
            }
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
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
