plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.fnreader.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.fnreader.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "1.4.1"
        testInstrumentationRunner = "app.fnreader.checks.DeviceChecks"
    }
    sourceSets.getByName("androidTest").java.srcDir("../qa/instrument")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") { isTransitive = false }
    implementation("org.jsoup:jsoup:1.19.1")
}
