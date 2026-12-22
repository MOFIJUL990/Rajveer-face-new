import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.rajveercafe.customer"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.rajveercafe.customer"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0.0"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    val keystorePath = System.getenv("KEYSTORE_PATH") ?: System.getenv("RAJVEER_KEYSTORE_PATH")
    val storePasswordEnv = System.getenv("STORE_PASSWORD") ?: System.getenv("RAJVEER_KEYSTORE_PASSWORD")
    val keyAliasEnv = System.getenv("KEY_ALIAS") ?: System.getenv("RAJVEER_KEY_ALIAS")
    val keyPasswordEnv = System.getenv("KEY_PASSWORD") ?: System.getenv("RAJVEER_KEY_PASSWORD")
    if (!keystorePath.isNullOrBlank() && !storePasswordEnv.isNullOrBlank() &&
      !keyAliasEnv.isNullOrBlank() && !keyPasswordEnv.isNullOrBlank()
    ) {
      create("releaseCi") {
        storeFile = file(keystorePath)
        storePassword = storePasswordEnv
        keyAlias = keyAliasEnv
        keyPassword = keyPasswordEnv
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfigs.findByName("releaseCi")?.let { signingConfig = it }
    }
    debug {
      isMinifyEnabled = false
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }
}

googleServices {
  val requireGs = providers.gradleProperty("requireGoogleServices").orNull?.equals("true", ignoreCase = true) == true
  missingGoogleServicesStrategy = if (requireGs) {
    MissingGoogleServicesStrategy.ERROR
  } else {
    MissingGoogleServicesStrategy.WARN
  }
}

dependencies {
  implementation(project(":core:common"))
  implementation(project(":core:ui"))
  implementation(project(":core:firebase"))
  implementation(project(":core:database"))

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.kotlinx.coroutines.android)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
