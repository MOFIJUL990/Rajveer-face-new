plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.rajveercafe.core.firebase"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  api(project(":core:common"))
  api(platform(libs.firebase.bom))
  api(libs.firebase.auth)
  api(libs.firebase.firestore)
  api(libs.firebase.functions)
  api(libs.firebase.storage)
  api(libs.firebase.messaging)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.androidx.core.ktx)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.android)
  testImplementation(libs.junit)
}
