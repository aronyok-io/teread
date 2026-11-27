plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "org.teread.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.teread.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("verified-assets"))
    sourceSets["main"].assets.srcDir(rootProject.file("models").resolve("licenses"))
}
kotlin { jvmToolchain(17) }

val prepareModels by tasks.registering(Exec::class) {
    val script = rootProject.file("tools/models.py")
    val manifest = rootProject.file("app/src/main/assets/models.tsv")
    val destination = layout.buildDirectory.dir("verified-assets/tessdata")
    inputs.files(script, manifest)
    inputs.dir(rootProject.file("models"))
    outputs.dir(destination)
    commandLine("python3", script, manifest, destination.get().asFile)
}
tasks.named("preBuild") { dependsOn(prepareModels) }

dependencies {
    implementation(project(":core"))
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("com.google.zxing:core:3.5.3")
}
