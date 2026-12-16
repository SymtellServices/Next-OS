plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
 namespace = "com.symtell.nex"
 compileSdk = 35
 defaultConfig { applicationId = "com.symtell.nex"; minSdk = 26; targetSdk = 35; versionCode = 19; versionName = "0.5.6-g" }
 signingConfigs { create("release") { storeFile = file(System.getenv("NEX_KEYSTORE_PATH") ?: "unused.jks"); storePassword = System.getenv("NEX_STORE_PASSWORD"); keyAlias = System.getenv("NEX_KEY_ALIAS"); keyPassword = System.getenv("NEX_KEY_PASSWORD") } }
 buildTypes {
  getByName("debug") { applicationIdSuffix = ".immersiontest" }
  getByName("release") { signingConfig = signingConfigs.getByName("release") } }
 buildFeatures { compose = true }
 testOptions { unitTests.isIncludeAndroidResources = true }
 sourceSets["test"].java.srcDir("../tests")
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
// The H test installation is the update target. Production remains on G.
androidComponents.onVariants(androidComponents.selector().withBuildType("debug")) { variant ->
 variant.outputs.forEach { output ->
  output.versionCode.set(22)
  output.versionName.set("0.5.6-rc1-test")
 }
}
dependencies {
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.robolectric:robolectric:4.14.1")
 implementation("dev.rikka.shizuku:api:13.1.5")
 implementation("dev.rikka.shizuku:provider:13.1.5")
 implementation("androidx.activity:activity-compose:1.10.1")
 implementation(platform("androidx.compose:compose-bom:2025.02.00"))
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.foundation:foundation")
}
