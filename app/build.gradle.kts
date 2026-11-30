plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.quran.chroma"; compileSdk = 35
defaultConfig { applicationId = "com.quran.chroma"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlinOptions { jvmTarget = "17" } }
dependencies { implementation("androidx.webkit:webkit:1.12.1"); implementation("androidx.media3:media3-exoplayer:1.5.1"); implementation("androidx.media3:media3-ui:1.5.1"); implementation("androidx.media3:media3-transformer:1.5.1"); implementation("androidx.media3:media3-effect:1.5.1") }

android.defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("junit:junit:4.13.2")
}
