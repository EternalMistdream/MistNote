import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

val releaseStorePath = localProps.getProperty("RELEASE_STORE_FILE")
    ?: System.getenv("MISTNOTE_STORE_FILE")
val releaseKeystoreFile = releaseStorePath
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
val releaseStorePassword = localProps.getProperty("RELEASE_STORE_PASSWORD")
    ?: System.getenv("MISTNOTE_STORE_PASSWORD")
val releaseKeyAlias = localProps.getProperty("RELEASE_KEY_ALIAS")
    ?: System.getenv("MISTNOTE_KEY_ALIAS")
    ?: "mistnote"
val releaseKeyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD")
    ?: System.getenv("MISTNOTE_KEY_PASSWORD")
val hasReleaseSigning = releaseKeystoreFile?.exists() == true &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

val betaStorePath = localProps.getProperty("BETA_STORE_FILE")
    ?: System.getenv("MISTNOTE_BETA_STORE_FILE")
val betaKeystoreFile = betaStorePath
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
val betaStorePassword = localProps.getProperty("BETA_STORE_PASSWORD")
    ?: System.getenv("MISTNOTE_BETA_STORE_PASSWORD")
val betaKeyAlias = localProps.getProperty("BETA_KEY_ALIAS")
    ?: System.getenv("MISTNOTE_BETA_KEY_ALIAS")
    ?: "mistnote-beta"
val betaKeyPassword = localProps.getProperty("BETA_KEY_PASSWORD")
    ?: System.getenv("MISTNOTE_BETA_KEY_PASSWORD")
val hasBetaSigning = betaKeystoreFile?.exists() == true &&
    !betaStorePassword.isNullOrBlank() &&
    !betaKeyPassword.isNullOrBlank()

android {
    namespace = "com.mistdream.mistnote"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.mistdream.mistnote"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.1.1-beta.1"
        manifestPlaceholders["appName"] = "MistNote"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
        if (hasBetaSigning) {
            create("beta") {
                storeFile = betaKeystoreFile
                storePassword = betaStorePassword
                keyAlias = betaKeyAlias
                keyPassword = betaKeyPassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appName"] = "MistNote Debug"
            if (hasBetaSigning) {
                signingConfig = signingConfigs.getByName("beta")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            manifestPlaceholders["appName"] = "MistNote Beta"
            matchingFallbacks += listOf("release")
            if (hasBetaSigning) {
                signingConfig = signingConfigs.getByName("beta")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        if (variant.buildType == "release" || variant.buildType == "beta") {
            variant.outputs.forEach { output ->
                val vName = output.versionName.orNull ?: android.defaultConfig.versionName
                if (output is com.android.build.api.variant.impl.VariantOutputImpl && !vName.isNullOrBlank()) {
                    output.outputFileName.set("MistNote-v$vName.apk")
                }
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.print)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
