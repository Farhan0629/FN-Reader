plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// The app still reads individual, independently compressed blocks from assets.
val dictionaryAssets = layout.buildDirectory.dir("generated/dictionaryAssets")
val unpackLexicon by tasks.registering(Sync::class) {
    from(zipTree("lexicon.zip"))
    into(dictionaryAssets)
}
tasks.named("preBuild") { dependsOn(unpackLexicon) }
android {
    namespace = "app.fnreader.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.fnreader.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 9
        versionName = "1.8"
        testInstrumentationRunner = "app.fnreader.checks.DeviceChecks"
    }
    sourceSets.getByName("androidTest").java.srcDir("../qa/instrument")
    sourceSets.getByName("main").assets.srcDir(dictionaryAssets)
    testOptions.unitTests.isIncludeAndroidResources = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") { isTransitive = false }
    implementation("org.jsoup:jsoup:1.19.1")
}
