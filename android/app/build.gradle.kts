import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
  if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { load(it) }
  }
}

val releaseStoreFilePath = (System.getenv("KEYSTORE_FILE") ?: keystoreProps.getProperty("storeFile") ?: "").trim()
val releaseStorePassword = (System.getenv("KEYSTORE_PASSWORD") ?: keystoreProps.getProperty("storePassword") ?: "").trim()
val releaseKeyAlias = (System.getenv("KEY_ALIAS") ?: keystoreProps.getProperty("keyAlias") ?: "").trim()
val releaseKeyPassword = (System.getenv("KEY_PASSWORD") ?: keystoreProps.getProperty("keyPassword") ?: "").trim()
val hasReleaseSigning = releaseStoreFilePath.isNotEmpty() &&
  file(releaseStoreFilePath).exists() &&
  releaseStorePassword.isNotEmpty() &&
  releaseKeyAlias.isNotEmpty() &&
  releaseKeyPassword.isNotEmpty()

android {
  namespace = "com.neltech.polesurvey"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.neltech.polesurvey"
    minSdk = 24
    targetSdk = 36
    versionCode = 20
    versionName = "3.3.1"
  }

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = file(releaseStoreFilePath)
        storePassword = releaseStorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (hasReleaseSigning) {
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
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // OpenStreetMap native map + offline tile cache
  implementation("org.osmdroid:osmdroid-android:6.1.20")

  // Google Play Services Location for 1-tap in-app GPS enable dialog
  implementation("com.google.android.gms:play-services-location:21.3.0")

  // QR Code PNG generator/decoder (ZXing core) + Google Play Services Code Scanner
  implementation("com.google.zxing:core:3.5.3")
  implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
}
