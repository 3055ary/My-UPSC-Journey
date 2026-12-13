plugins {
alias(libs.plugins.android.application)
alias(libs.plugins.kotlin.compose)
alias(libs.plugins.google.devtools.ksp)
alias(libs.plugins.secrets)
alias(libs.plugins.kotlin.serialization)
}

android {
namespace = "com.example"
compileSdk { version = release(36) { minorApiLevel = 1 } }

defaultConfig {
applicationId = "com.aistudio.myupscjourney.vxqrmt"
minSdk = 24
targetSdk = 36

versionCode = (
  System.getenv("VERSION_CODE")
    ?: providers.gradleProperty("APP_VERSION_CODE").orNull
    ?: providers.gradleProperty("VERSION_CODE").orNull
    ?: "1"
  ).toIntOrNull() ?: 1

versionName =
  System.getenv("VERSION_NAME")
    ?: providers.gradleProperty("APP_VERSION_NAME").orNull
    ?: providers.gradleProperty("VERSION_NAME").orNull
    ?: "1.0.0"

testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

ndk {
  abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a"))
}

}

signingConfigs {
create("release") {
val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
storeFile = file(keystorePath)
storePassword = System.getenv("STORE_PASSWORD")
keyAlias = "upload"
keyPassword = System.getenv("KEY_PASSWORD")
}
create("debugConfig") {
storeFile = file("${rootDir}/debug.keystore")
storePassword = "android"
keyAlias = "androiddebugkey"
keyPassword = "android"
}
}

buildTypes {
release {
isCrunchPngs = false
isMinifyEnabled = false
isShrinkResources = false
proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
signingConfig = signingConfigs.getByName("release")
}
debug {
isMinifyEnabled = false
isShrinkResources = false
signingConfig = signingConfigs.getByName("debugConfig")
}
}

packaging {
resources {
excludes += listOf(
"META-INF/DEPENDENCIES",
"META-INF/LICENSE",
"META-INF/LICENSE.txt",
"META-INF/license.txt",
"META-INF/NOTICE",
"META-INF/NOTICE.txt",
"META-INF/notice.txt",
"META-INF/ASL2.0",
"META-INF/*.kotlin_module"
)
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

testOptions {
unitTests {
isIncludeAndroidResources = true
}
}

dependenciesInfo {
includeInApk = false
includeInBundle = true
}
}

secrets {
propertiesFileName = ".env"
defaultPropertiesFileName = ".env.example"
}

dependencies {
implementation(platform(libs.androidx.compose.bom))
implementation(libs.androidx.activity.compose)
implementation(libs.androidx.compose.material.icons.core)
implementation(libs.androidx.compose.material.icons.extended)
implementation(libs.androidx.compose.material3)
implementation(libs.androidx.compose.ui)
implementation(libs.androidx.compose.ui.graphics)
implementation(libs.androidx.compose.ui.tooling.preview)
implementation(libs.androidx.core.ktx)
implementation(libs.androidx.datastore.preferences)
implementation(libs.androidx.lifecycle.runtime.compose)
implementation(libs.androidx.lifecycle.runtime.ktx)
implementation(libs.androidx.lifecycle.viewmodel.compose)
implementation(libs.androidx.navigation.compose)
implementation(libs.androidx.room.ktx)
implementation(libs.androidx.room.runtime)
implementation(libs.androidx.work.runtime.ktx)
implementation(libs.coil.compose)
implementation(libs.kotlinx.coroutines.android)
implementation(libs.kotlinx.coroutines.core)
implementation(libs.kotlinx.serialization.json)
implementation(libs.pdfbox.android)
testImplementation(libs.androidx.compose.ui.test.junit4)
testImplementation(libs.androidx.core)
testImplementation(libs.androidx.junit)
testImplementation(libs.androidx.room.testing)
testImplementation(libs.junit)
testImplementation(libs.kotlinx.coroutines.test)
testImplementation(libs.robolectric)
androidTestImplementation(platform(libs.androidx.compose.bom))
androidTestImplementation(libs.androidx.compose.ui.test.junit4)
androidTestImplementation(libs.androidx.espresso.core)
androidTestImplementation(libs.androidx.junit)
androidTestImplementation(libs.androidx.runner)
debugImplementation(libs.androidx.compose.ui.test.manifest)
debugImplementation(libs.androidx.compose.ui.tooling)
"ksp"(libs.androidx.room.compiler)
}
